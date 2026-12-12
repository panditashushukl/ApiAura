import {
  AfterViewInit,
  Component,
  ViewChild,
  input,
  output,
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { MatTableDataSource, MatTableModule } from '@angular/material/table';
import { MatPaginator, MatPaginatorModule } from '@angular/material/paginator';
import { MatSort, MatSortModule } from '@angular/material/sort';
import {
  AdminOrganization,
  AdminUser,
  OrganizationStatus,
} from '../../../core/models/admin.models';
import {
  getEntityStatusBadgeClass,
  getOrgAdmin,
  getSafeHttpUrl,
} from '../shared/admin-resource-helper';

@Component({
  selector: 'app-org-list',
  standalone: true,
  imports: [CommonModule, MatTableModule, MatPaginatorModule, MatSortModule],
  templateUrl: './org-list.component.html',
  styles: [
    `
      :host {
        display: flex;
        flex-direction: column;
        flex: 1 1 auto;
        min-height: 0;
        width: 100%;
      }
    `,
  ],
})
export class OrgListComponent implements AfterViewInit {
  readonly dataSource = input.required<MatTableDataSource<AdminOrganization>>();
  readonly allUsers = input<AdminUser[]>([]);
  readonly currentUserId = input<string | null>(null);
  readonly isSuperAdmin = input<boolean>(false);
  readonly displayedColumns = input<string[]>([
    'name',
    'slug',
    'profile',
    'status',
    'admin',
    'actions',
  ]);

  readonly viewDetails = output<AdminOrganization>();
  readonly editOrg = output<AdminOrganization>();
  readonly toggleStatus = output<AdminOrganization>();
  readonly deleteOrg = output<AdminOrganization>();

  @ViewChild(MatPaginator) paginator!: MatPaginator;
  @ViewChild(MatSort) sort!: MatSort;

  ngAfterViewInit(): void {
    if (this.dataSource()) {
      this.dataSource().paginator = this.paginator;
      this.dataSource().sort = this.sort;
    }
  }

  getAdmin(org: AdminOrganization): AdminUser | null {
    return getOrgAdmin(org, this.allUsers());
  }

  getStatusBadgeClass(status?: OrganizationStatus): string {
    return getEntityStatusBadgeClass(status || 'ACTIVE');
  }

  getSafeLogo(org: AdminOrganization): string | null {
    return getSafeHttpUrl(org.logoUrl);
  }

  formatLocation(org: AdminOrganization): string {
    return [org.city, org.country].filter(Boolean).join(', ');
  }

  canManageGovernance(org: AdminOrganization): boolean {
    if (this.isSuperAdmin()) {
      return true;
    }
    const uid = this.currentUserId();
    return Boolean(uid && org.ownerId && org.ownerId === uid);
  }
}
