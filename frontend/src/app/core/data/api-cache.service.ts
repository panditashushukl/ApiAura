import { Injectable, signal } from '@angular/core';
import { Observable, Subject, finalize, of, shareReplay, tap } from 'rxjs';

export interface CachePolicy {
  /** Duration in ms during which cached value is considered completely fresh (no network call). */
  ttlMs: number;
  /**
   * Optional stale-while-revalidate window in ms after `ttlMs`.
   * During this window, cached data is emitted immediately and refreshed silently in the background.
   */
  staleWhileRevalidateMs?: number;
}

interface CacheEntry<T> {
  data: T;
  createdAt: number;
  freshUntil: number;
  expiresAt: number;
  version: number;
}

export interface ApiCacheStats {
  hits: number;
  staleHits: number;
  misses: number;
  deduplicated: number;
  invalidations: number;
  entries: number;
}

export const CACHE_POLICIES = {
  /** Rarely changing catalog data (e.g., RBAC permissions). */
  CATALOG: { ttlMs: 5 * 60_000, staleWhileRevalidateMs: 5 * 60_000 } satisfies CachePolicy,
  /** Moderately changing lists (projects, organizations, roles, environments, folders). */
  LIST: { ttlMs: 60_000, staleWhileRevalidateMs: 120_000 } satisfies CachePolicy,
  /** Frequently changing operational data (users, endpoints, test cases, workflows, sessions). */
  OPERATIONAL: { ttlMs: 30_000, staleWhileRevalidateMs: 60_000 } satisfies CachePolicy,
  /** Fast-moving telemetry / summaries (AI usage summary, provider health). */
  TELEMETRY: { ttlMs: 15_000, staleWhileRevalidateMs: 30_000 } satisfies CachePolicy,
} as const;

/**
 * Centralized, user-context-scoped HTTP response cache with:
 * - Configurable TTL and stale-while-revalidate (SWR) background refreshes
 * - In-flight request deduplication for simultaneous identical callers
 * - Targeted prefix invalidation on mutations
 * - Complete purge on logout / organization switch to prevent cross-user leakage
 */
@Injectable({
  providedIn: 'root',
})
export class ApiCacheService {
  private scopePrefix = 'anon:none';
  private readonly store = new Map<string, CacheEntry<unknown>>();
  private readonly inFlight = new Map<string, Observable<unknown>>();
  private versionCounter = 0;

  readonly stats = signal<ApiCacheStats>({
    hits: 0,
    staleHits: 0,
    misses: 0,
    deduplicated: 0,
    invalidations: 0,
    entries: 0,
  });

  /**
   * Binds cache keys to the active user & organization context.
   * Switching contexts automatically clears cached entries belonging to prior users/tenants.
   */
  setContext(userId: string | null | undefined, orgId: string | null | undefined): void {
    const nextScope = `${userId || 'anon'}:${orgId || 'none'}`;
    if (nextScope !== this.scopePrefix) {
      this.scopePrefix = nextScope;
      this.clearAll();
    }
  }

  /**
   * Fetches a resource using TTL caching, SWR background refresh, and in-flight deduplication.
   */
  fetch<T>(
    key: string,
    factory: () => Observable<T>,
    policy: CachePolicy = CACHE_POLICIES.OPERATIONAL,
    options?: { forceRefresh?: boolean },
  ): Observable<T> {
    const scopedKey = this.buildScopedKey(key);
    const now = Date.now();
    const forceRefresh = options?.forceRefresh === true;

    if (!forceRefresh) {
      const existing = this.store.get(scopedKey) as CacheEntry<T> | undefined;
      if (existing && now < existing.freshUntil) {
        this.bumpStat('hits');
        return of(existing.data);
      }

      if (existing && now < existing.expiresAt) {
        this.bumpStat('staleHits');
        return new Observable<T>((subscriber) => {
          subscriber.next(existing.data);
          const refreshSub = this.executeNetwork<T>(scopedKey, factory, policy).subscribe({
            next: (fresh) => {
              subscriber.next(fresh);
              subscriber.complete();
            },
            error: () => {
              // Keep serving stale data cleanly without UI flicker when background refresh fails
              subscriber.complete();
            },
          });
          return () => refreshSub.unsubscribe();
        });
      }
    }

    const active = this.inFlight.get(scopedKey) as Observable<T> | undefined;
    if (active && !forceRefresh) {
      this.bumpStat('deduplicated');
      return active;
    }

    this.bumpStat('misses');
    return this.executeNetwork<T>(scopedKey, factory, policy);
  }

  /** Synchronously reads a non-expired cached value without triggering network activity. */
  peek<T>(key: string): T | undefined {
    const scopedKey = this.buildScopedKey(key);
    const entry = this.store.get(scopedKey) as CacheEntry<T> | undefined;
    if (!entry || Date.now() >= entry.expiresAt) {
      return undefined;
    }
    return entry.data;
  }

  /** Seeds or updates an entry directly (useful for optimistic updates). */
  set<T>(key: string, data: T, policy: CachePolicy = CACHE_POLICIES.OPERATIONAL): void {
    const scopedKey = this.buildScopedKey(key);
    const now = Date.now();
    const swr = policy.staleWhileRevalidateMs ?? 0;
    this.store.set(scopedKey, {
      data,
      createdAt: now,
      freshUntil: now + policy.ttlMs,
      expiresAt: now + policy.ttlMs + swr,
      version: ++this.versionCounter,
    });
    this.syncEntryCount();
  }

  invalidate(key: string): void {
    const scopedKey = this.buildScopedKey(key);
    const deleted = this.store.delete(scopedKey);
    this.inFlight.delete(scopedKey);
    if (deleted) {
      this.bumpStat('invalidations');
    }
    this.syncEntryCount();
  }

  invalidateByPrefix(prefix: string): void {
    const scopedPrefix = this.buildScopedKey(prefix);
    let removed = 0;
    for (const key of Array.from(this.store.keys())) {
      if (key.startsWith(scopedPrefix)) {
        this.store.delete(key);
        removed++;
      }
    }
    for (const key of Array.from(this.inFlight.keys())) {
      if (key.startsWith(scopedPrefix)) {
        this.inFlight.delete(key);
      }
    }
    if (removed > 0) {
      this.stats.update((s) => ({
        ...s,
        invalidations: s.invalidations + removed,
        entries: this.store.size,
      }));
    }
  }

  clearAll(): void {
    this.store.clear();
    this.inFlight.clear();
    this.syncEntryCount();
  }

  private executeNetwork<T>(
    scopedKey: string,
    factory: () => Observable<T>,
    policy: CachePolicy,
  ): Observable<T> {
    const startVersion = this.versionCounter;
    const subject$ = new Subject<T>();

    const request$ = factory().pipe(
      tap((data) => {
        // Avoid overwriting newer optimistic/invalidated cache writes from an older in-flight call
        const existing = this.store.get(scopedKey);
        if (!existing || existing.version <= startVersion || Date.now() >= existing.freshUntil) {
          const now = Date.now();
          const swr = policy.staleWhileRevalidateMs ?? 0;
          this.store.set(scopedKey, {
            data,
            createdAt: now,
            freshUntil: now + policy.ttlMs,
            expiresAt: now + policy.ttlMs + swr,
            version: ++this.versionCounter,
          });
          this.syncEntryCount();
        }
      }),
      finalize(() => {
        if (this.inFlight.get(scopedKey) === shared$) {
          this.inFlight.delete(scopedKey);
        }
        subject$.complete();
      }),
      shareReplay({ bufferSize: 1, refCount: true }),
    );

    const shared$ = request$;
    this.inFlight.set(scopedKey, shared$);
    return shared$;
  }

  private buildScopedKey(key: string): string {
    return `${this.scopePrefix}|${key}`;
  }

  private bumpStat(field: keyof Omit<ApiCacheStats, 'entries'>): void {
    this.stats.update((s) => ({
      ...s,
      [field]: s[field] + 1,
      entries: this.store.size,
    }));
  }

  private syncEntryCount(): void {
    this.stats.update((s) => ({ ...s, entries: this.store.size }));
  }
}
