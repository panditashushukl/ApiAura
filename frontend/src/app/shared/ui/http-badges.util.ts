import { HttpMethod } from '../../core/models/workspace.models';

/**
 * Single source of truth for HTTP method and status badge styling across all Postman-like screens.
 * Strictly uses Bhagwa Sovereign semantic feedback tokens (zero default orange/blue/indigo).
 */
export function methodBadgeClass(method: HttpMethod): string {
  switch (method) {
    case 'GET':
      return 'text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20';
    case 'POST':
      return 'text-bhagwa-700 dark:text-bhagwa-400 bg-bhagwa-500/10 border-bhagwa-500/25';
    case 'PUT':
    case 'PATCH':
      return 'text-amber-600 dark:text-amber-400 bg-amber-500/10 border-amber-500/25';
    case 'DELETE':
      return 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20';
    default:
      return 'text-secondary bg-subtle border-app';
  }
}

export function statusBadgeClass(statusCode?: number | null): string {
  if (!statusCode) {
    return 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20';
  }
  if (statusCode >= 200 && statusCode < 300) {
    return 'text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20';
  }
  if (statusCode >= 300 && statusCode < 400) {
    return 'text-bhagwa-700 dark:text-bhagwa-400 bg-bhagwa-500/10 border-bhagwa-500/25';
  }
  if (statusCode >= 400 && statusCode < 500) {
    return 'text-amber-600 dark:text-amber-400 bg-amber-500/10 border-amber-500/25';
  }
  return 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20';
}
