import { TestBed } from '@angular/core/testing';
import { Observable, Subject, firstValueFrom, of, throwError } from 'rxjs';
import { ApiCacheService, CACHE_POLICIES } from './api-cache.service';

describe('ApiCacheService', () => {
  let cache: ApiCacheService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    cache = TestBed.inject(ApiCacheService);
    cache.setContext('user-1', 'org-1');
  });

  it('caches fresh responses and avoids duplicate backend calls', async () => {
    let networkCalls = 0;
    const factory = (): Observable<string> => {
      networkCalls++;
      return of('fresh-data');
    };

    const first = await firstValueFrom(cache.fetch('workspace:projects', factory, CACHE_POLICIES.LIST));
    const second = await firstValueFrom(cache.fetch('workspace:projects', factory, CACHE_POLICIES.LIST));

    expect(first).toBe('fresh-data');
    expect(second).toBe('fresh-data');
    expect(networkCalls).toBe(1);
    expect(cache.stats().misses).toBe(1);
    expect(cache.stats().hits).toBe(1);
  });

  it('deduplicates simultaneous in-flight identical requests', () => {
    const subject$ = new Subject<string>();
    let networkCalls = 0;
    const factory = () => {
      networkCalls++;
      return subject$.asObservable();
    };

    const results: string[] = [];
    cache.fetch('admin:users', factory).subscribe((v) => results.push(v));
    cache.fetch('admin:users', factory).subscribe((v) => results.push(v));

    expect(networkCalls).toBe(1);
    expect(cache.stats().deduplicated).toBe(1);

    subject$.next('shared-users');
    subject$.complete();

    expect(results).toEqual(['shared-users', 'shared-users']);
  });

  it('serves stale data immediately while revalidating in background', () => {
    vi.useFakeTimers();
    try {
      let version = 1;
      const factory = () => of(`v${++version}`);

      cache.set('k', 'v1', { ttlMs: 1000, staleWhileRevalidateMs: 5000 });
      vi.advanceTimersByTime(1500); // now stale, still within SWR

      const emissions: string[] = [];
      cache.fetch('k', factory, { ttlMs: 1000, staleWhileRevalidateMs: 5000 }).subscribe((v) => emissions.push(v));

      expect(emissions).toEqual(['v1', 'v2']);
      expect(cache.stats().staleHits).toBe(1);
      expect(cache.peek('k')).toBe('v2');
    } finally {
      vi.useRealTimers();
    }
  });

  it('keeps stale data cleanly when background SWR refresh fails', () => {
    vi.useFakeTimers();
    try {
      cache.set('k', 'stable', { ttlMs: 500, staleWhileRevalidateMs: 5000 });
      vi.advanceTimersByTime(800);

      const emissions: string[] = [];
      let errored = false;
      cache
        .fetch('k', () => throwError(() => new Error('network down')), { ttlMs: 500, staleWhileRevalidateMs: 5000 })
        .subscribe({
          next: (v) => emissions.push(v),
          error: () => (errored = true),
        });

      expect(emissions).toEqual(['stable']);
      expect(errored).toBe(false);
    } finally {
      vi.useRealTimers();
    }
  });

  it('invalidates entries by prefix on mutations and clears everything on user switch', () => {
    cache.set('workspace:apis:folder-1', [1, 2]);
    cache.set('workspace:apis:folder-2', [3]);
    cache.set('admin:roles', ['ADMIN']);

    cache.invalidateByPrefix('workspace:apis:');
    expect(cache.peek('workspace:apis:folder-1')).toBeUndefined();
    expect(cache.peek('workspace:apis:folder-2')).toBeUndefined();
    expect(cache.peek('admin:roles')).toEqual(['ADMIN']);

    // Switching authenticated user purges previous user's cache completely
    cache.setContext('user-2', 'org-9');
    expect(cache.peek('admin:roles')).toBeUndefined();
  });
});
