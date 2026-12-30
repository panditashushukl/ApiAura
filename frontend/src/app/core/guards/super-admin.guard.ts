import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

/**
 * Restricts platform-wide routes (e.g., global AI telemetry & provider health)
 * strictly to SUPER_ADMIN accounts to prevent cross-tenant exposure.
 */
export const superAdminGuard: CanActivateFn = () => {
  const authService = inject(AuthService);
  const router = inject(Router);

  if (authService.isAuthenticated() && authService.isSuperAdmin()) {
    return true;
  }

  return router.createUrlTree(['/']);
};
