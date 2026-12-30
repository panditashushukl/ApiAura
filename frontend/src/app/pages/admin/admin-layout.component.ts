import { Component, computed, input, model, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { BreadcrumbItem, PageHeaderComponent } from '../../shared/ui/page-header.component';
import { AdminSlice } from './shared/admin-resource-helper';

@Component({
  selector: 'app-admin-layout',
  standalone: true,
  imports: [CommonModule, PageHeaderComponent],
  templateUrl: './admin-layout.component.html',
  styles: [
    `
      :host {
        display: flex;
        flex-direction: column;
        height: 100%;
        flex: 1 1 auto;
        min-height: 0;
        width: 100%;
      }
    `,
  ],
})
export class AdminLayoutComponent {
  readonly activeSlice = model<AdminSlice>('users');
  readonly searchQuery = model<string>('');
  readonly userStatusFilter = model<string>('ALL');
  readonly roleTypeFilter = model<string>('ALL');
  readonly permissionResourceFilter = model<string>('ALL');
  readonly orgStatusFilter = model<string>('ALL');

  readonly usersCount = input<number>(0);
  readonly rolesCount = input<number>(0);
  readonly permissionsCount = input<number>(0);
  readonly orgsCount = input<number>(0);

  readonly uniqueResources = input<string[]>([]);
  readonly feedbackMessage = input<string | null>(null);
  readonly errorMessage = input<string | null>(null);
  readonly isLoading = input<boolean>(false);
  readonly showDetailsView = input<boolean>(false);

  readonly refresh = output<void>();
  readonly createAction = output<void>();
  readonly dismissAlert = output<'feedback' | 'error'>();

  readonly breadcrumbs: BreadcrumbItem[] = [
    { label: 'Platform', route: '/workspace' },
    { label: 'Governance' },
    { label: 'Admin Console' },
  ];

  readonly searchPlaceholder = computed(() => {
    switch (this.activeSlice()) {
      case 'users':
        return 'Filter users by name or email...';
      case 'roles':
        return 'Filter roles by name or code...';
      case 'permissions':
        return 'Filter permissions by code or resource...';
      case 'organizations':
        return 'Filter organisations by name, slug, legal name, industry, or email...';
    }
  });

  readonly createButtonLabel = computed(() => {
    switch (this.activeSlice()) {
      case 'users':
        return 'Add User';
      case 'roles':
        return 'Add Role';
      case 'organizations':
        return 'Add Organisation';
      default:
        return '';
    }
  });

  onSearchChange(event: Event): void {
    const val = (event.target as HTMLInputElement).value;
    this.searchQuery.set(val);
  }

  onUserStatusChange(event: Event): void {
    const val = (event.target as HTMLSelectElement).value;
    this.userStatusFilter.set(val);
  }

  onRoleTypeChange(event: Event): void {
    const val = (event.target as HTMLSelectElement).value;
    this.roleTypeFilter.set(val);
  }

  onPermissionResourceChange(event: Event): void {
    const val = (event.target as HTMLSelectElement).value;
    this.permissionResourceFilter.set(val);
  }

  onOrgStatusChange(event: Event): void {
    const val = (event.target as HTMLSelectElement).value;
    this.orgStatusFilter.set(val);
  }
}

