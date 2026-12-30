import { Routes } from '@angular/router';
import { adminGuard } from './core/guards/admin.guard';
import { authGuard } from './core/guards/auth.guard';
import { superAdminGuard } from './core/guards/super-admin.guard';

export const routes: Routes = [
  {
    path: '',
    loadComponent: () =>
      import('./pages/landing/landing-page.component').then((m) => m.LandingPageComponent),
  },
  {
    path: 'workspace',
    loadComponent: () =>
      import('./pages/workspace/workspace.component').then((m) => m.WorkspaceComponent),
  },
  {
    path: 'projects',
    loadComponent: () =>
      import('./pages/projects/projects-page.component').then((m) => m.ProjectsPageComponent),
    canActivate: [authGuard],
  },
  {
    path: 'environments',
    loadComponent: () =>
      import('./pages/environments/environments-page.component').then(
        (m) => m.EnvironmentsPageComponent,
      ),
    canActivate: [authGuard],
  },
  {
    path: 'collections',
    loadComponent: () =>
      import('./pages/collections/collections-page.component').then(
        (m) => m.CollectionsPageComponent,
      ),
    canActivate: [authGuard],
  },
  {
    path: 'test-cases',
    loadComponent: () =>
      import('./pages/test-cases/test-cases-page.component').then(
        (m) => m.TestCasesPageComponent,
      ),
    canActivate: [authGuard],
  },
  {
    path: 'workflows',
    loadComponent: () =>
      import('./pages/workflows/workflows-page.component').then(
        (m) => m.WorkflowsPageComponent,
      ),
    canActivate: [authGuard],
  },
  {
    path: 'ai',
    loadComponent: () =>
      import('./pages/ai-assistant/ai-assistant-page.component').then(
        (m) => m.AiAssistantPageComponent,
      ),
    canActivate: [authGuard],
  },
  {
    path: 'ai/usage',
    loadComponent: () =>
      import('./pages/ai-usage/ai-usage-dashboard-page.component').then(
        (m) => m.AiUsageDashboardPageComponent,
      ),
    canActivate: [superAdminGuard],
  },
  {
    path: 'activity-logs',
    loadComponent: () =>
      import('./pages/activity-logs/activity-logs-page.component').then(
        (m) => m.ActivityLogsPageComponent,
      ),
    canActivate: [adminGuard],
  },
  {
    path: 'admin',
    loadComponent: () => import('./pages/admin/admin').then((m) => m.AdminComponent),
    canActivate: [adminGuard],
  },
  {
    path: 'profile',
    loadComponent: () =>
      import('./pages/profile/profile.component').then((m) => m.ProfileComponent),
    canActivate: [authGuard],
  },
  {
    path: 'reset-password',
    loadComponent: () =>
      import('./pages/reset-password/reset-password.component').then(
        (m) => m.ResetPasswordComponent,
      ),
  },
];
