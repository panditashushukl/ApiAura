import { Component, ElementRef, HostListener, computed, effect, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ThemeService } from '../../core/services/theme.service';
import { AuthModalService } from '../../core/services/auth-modal.service';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';
import { LayoutService } from '../../core/services/layout.service';
import { UserOrganizationInfo } from '../../core/models/auth.models';
import { LogoComponent } from '../logo/logo';

@Component({
  selector: 'app-topbar',
  imports: [CommonModule, FormsModule, RouterLink, LogoComponent],
  templateUrl: './topbar.html',
  styleUrl: './topbar.css',
})
export class TopbarComponent {
  private readonly elementRef = inject(ElementRef);
  private readonly router = inject(Router, { optional: true });
  private readonly themeService = inject(ThemeService);
  private readonly authModalService = inject(AuthModalService);
  readonly authService = inject(AuthService);
  readonly workspaceService = inject(WorkspaceService);
  readonly layoutService = inject(LayoutService);

  readonly isDark = this.themeService.isDark;
  readonly currentUser = this.authService.currentUser;
  readonly firstName = this.authService.firstName;
  readonly projects = this.workspaceService.projects;
  readonly activeProjectId = this.workspaceService.activeProjectId;
  readonly activeProjectName = computed(() => {
    const id = this.activeProjectId();
    return this.projects().find((p) => p.id === id)?.name || null;
  });
  readonly projectMenuOpen = signal(false);

  constructor() {
    effect(() => {
      if (this.authService.isAuthenticated()) {
        this.workspaceService.getMyProjects().subscribe({ error: () => {} });
      } else {
        this.workspaceService.projects.set([]);
        this.workspaceService.activeProjectId.set(null);
      }
    });
  }

  toggleProjectMenu(): void {
    this.projectMenuOpen.update((v) => !v);
    if (this.projectMenuOpen()) {
      this.orgMenuOpen.set(false);
      this.userMenuOpen.set(false);
    }
  }

  selectProject(projectId: string): void {
    this.workspaceService.activeProjectId.set(projectId);
    this.projectMenuOpen.set(false);
  }

  readonly currentOrgName = computed(() => {
    const user = this.currentUser();
    return user?.organizationName || null;
  });

  readonly userOrganizations = computed<UserOrganizationInfo[]>(() => {
    const fromAuth = this.authService.userOrganizations();
    if (fromAuth && fromAuth.length > 0) {
      return fromAuth;
    }
    const fromUser = this.currentUser()?.organizations;
    if (fromUser && fromUser.length > 0) {
      return fromUser;
    }
    const current = this.currentUser();
    if (current?.organizationName && current?.organizationId) {
      return [
        {
          id: current.organizationId,
          name: current.organizationName,
          slug: current.organizationSlug || '',
        },
      ];
    }
    return [];
  });

  readonly hasMultipleOrgs = computed(() => this.userOrganizations().length > 1);

  readonly userMenuOpen = signal(false);
  readonly orgMenuOpen = signal(false);
  readonly commandPaletteOpen = signal(false);
  readonly commandQuery = signal('');

  readonly quickCommands = computed(() => {
    const q = this.commandQuery().trim().toLowerCase();
    const items = [
      { label: 'API Workbench', desc: 'Send HTTP requests & test endpoints', route: '/workspace' },
      { label: 'Workflows', desc: 'Custom API execution pipelines', route: '/workflows' },
      { label: 'Projects', desc: 'Manage projects, members & imports', route: '/projects' },
      { label: 'Environments', desc: 'Manage environment variables', route: '/environments' },
      { label: 'Folders & APIs', desc: 'Organize API collections', route: '/collections' },
      { label: 'Test Cases', desc: 'Automated test assertions & runner', route: '/test-cases' },
      { label: 'Profile', desc: 'Account settings & security', route: '/profile' },
    ];
    if (this.authService.isAdmin()) {
      items.push({ label: 'Admin Dashboard', desc: 'Users, roles & RBAC governance', route: '/admin' });
      items.push({ label: 'Change Logs', desc: 'Track changes across components (Admin)', route: '/activity-logs' });
    }
    if (this.authService.isSuperAdmin()) {
      items.push({ label: 'AI Usage & Health', desc: 'Groq & Gemini quotas, routing & fallbacks', route: '/ai/usage' });
    }
    return q ? items.filter((i) => i.label.toLowerCase().includes(q) || i.desc.toLowerCase().includes(q)) : items;
  });

  @HostListener('window:keydown', ['$event'])
  onGlobalKeyDown(event: KeyboardEvent): void {
    if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
      event.preventDefault();
      if (this.authService.isAuthenticated()) {
        this.commandQuery.set('');
        this.commandPaletteOpen.update((v) => !v);
      }
    } else if (event.key === 'Escape' && this.commandPaletteOpen()) {
      this.commandPaletteOpen.set(false);
    }
  }

  goHome(): void {
    this.router?.navigate(['/']);
  }

  navigateCommand(route: string): void {
    this.commandPaletteOpen.set(false);
    this.router?.navigateByUrl(route);
  }

  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    if (!this.elementRef.nativeElement.contains(event.target)) {
      this.userMenuOpen.set(false);
      this.orgMenuOpen.set(false);
      this.projectMenuOpen.set(false);
    }
  }

  toggleTheme(): void {
    this.themeService.toggleTheme();
  }

  openLogin(): void {
    this.authModalService.openLogin();
  }

  openRegister(): void {
    this.authModalService.openRegister();
  }

  toggleUserMenu(): void {
    this.userMenuOpen.update((open) => !open);
  }

  toggleOrgMenu(): void {
    this.orgMenuOpen.update((open) => !open);
  }

  closeOrgMenu(): void {
    this.orgMenuOpen.set(false);
  }

  switchOrganization(org: UserOrganizationInfo): void {
    this.authService.switchOrganization(org).subscribe();
    this.orgMenuOpen.set(false);
  }

  logout(): void {
    this.userMenuOpen.set(false);
    this.orgMenuOpen.set(false);
    this.authService.logout();
  }
}
