import { Component, computed, input, model, output, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import {
  AdminOrganization,
  AdminRole,
  AdminUser,
  OrganizationMember,
  OrganizationMemberStatus,
  OrganizationStatus,
} from '../../../core/models/admin.models';
import { getEntityStatusBadgeClass, getSafeHttpUrl } from '../shared/admin-resource-helper';

@Component({
  selector: 'app-org-details',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './org-details.component.html',
})
export class OrgDetailsComponent {
  readonly org = input.required<AdminOrganization>();
  readonly adminUser = input<AdminUser | null>(null);
  readonly canManageMembers = input<boolean>(false);
  readonly canManageGovernance = input<boolean>(false);
  readonly members = input<OrganizationMember[]>([]);
  readonly candidateUsers = input<AdminUser[]>([]);
  readonly assignableRoles = input<AdminRole[]>([]);
  readonly isSuperAdmin = input<boolean>(false);

  readonly assignSearch = model<string>('');
  readonly selectedUser = model<AdminUser | null>(null);
  readonly selectedRoleId = model<string>('');
  readonly selectedMemberStatus = model<OrganizationMemberStatus>('ACTIVE');
  readonly selectedDefaultOrg = model<boolean>(false);
  readonly memberSearch = model<string>('');
  readonly memberStatusFilter = model<string>('ALL');

  readonly isLoading = input<boolean>(false);
  readonly isDetailLoading = input<boolean>(false);
  readonly copiedId = input<boolean>(false);

  readonly editOrg = output<AdminOrganization>();
  readonly changeOrgStatus = output<{ org: AdminOrganization; status: OrganizationStatus }>();
  readonly deleteOrg = output<AdminOrganization>();

  readonly assignUser = output<void>();
  readonly removeMember = output<OrganizationMember>();
  readonly updateMemberStatus = output<{
    member: OrganizationMember;
    status: OrganizationMemberStatus;
  }>();
  readonly toggleDefaultMemberOrg = output<OrganizationMember>();
  readonly updateMemberRoles = output<{ member: OrganizationMember; roleIds: string[] }>();

  readonly copyId = output<string>();
  readonly close = output<void>();

  readonly dropdownOpen = signal<boolean>(false);

  readonly orgStatusOptions: OrganizationStatus[] = [
    'ACTIVE',
    'INACTIVE',
    'SUSPENDED',
    'ARCHIVED',
  ];
  readonly memberStatusOptions: OrganizationMemberStatus[] = [
    'ACTIVE',
    'PENDING',
    'INACTIVE',
    'SUSPENDED',
  ];

  readonly safeLogoUrl = computed(() => getSafeHttpUrl(this.org().logoUrl));
  readonly safeWebsiteUrl = computed(() => getSafeHttpUrl(this.org().websiteUrl));

  readonly formattedAddress = computed(() => {
    const o = this.org();
    const lines = [
      o.addressLine1,
      o.addressLine2,
      [o.city, o.state, o.postalCode].filter(Boolean).join(', '),
      o.country,
    ].filter((part) => Boolean(part && part.trim().length > 0));
    return lines.join('\n');
  });

  readonly filteredMembers = computed(() => {
    const query = this.memberSearch().toLowerCase().trim();
    const status = this.memberStatusFilter().toUpperCase();

    return this.members().filter((member) => {
      const matchesStatus = status === 'ALL' || (member.status || '').toUpperCase() === status;
      const matchesQuery =
        !query ||
        (member.userName || '').toLowerCase().includes(query) ||
        (member.userEmail || '').toLowerCase().includes(query) ||
        (member.roles || []).some((r) => r.toLowerCase().includes(query));
      return matchesStatus && matchesQuery;
    });
  });

  getStatusBadgeClass(status?: string): string {
    return getEntityStatusBadgeClass(status);
  }

  getVisibleRoles(member: OrganizationMember): string[] {
    const roles = member.roles || [];
    if (this.isSuperAdmin()) {
      return roles;
    }
    return roles.filter((r) => r.toUpperCase() !== 'SUPER_ADMIN');
  }

  isMemberSuperAdmin(member: OrganizationMember): boolean {
    return (member.roles || []).some((r) => r.toUpperCase() === 'SUPER_ADMIN');
  }

  isMemberOwner(member: OrganizationMember): boolean {
    const ownerId = this.org().ownerId;
    return Boolean(ownerId && member.userId === ownerId);
  }

  canManageMember(member: OrganizationMember): boolean {
    if (this.isSuperAdmin()) {
      return true;
    }
    return !this.isMemberSuperAdmin(member);
  }

  getAvailableRolesToAdd(member: OrganizationMember): AdminRole[] {
    const currentCodes = new Set((member.roles || []).map((r) => r.toUpperCase()));
    return this.assignableRoles().filter((r) => !currentCodes.has((r.code || '').toUpperCase()));
  }

  canRemoveRoleCode(roleCode: string): boolean {
    if (!this.isSuperAdmin() && roleCode.toUpperCase() === 'SUPER_ADMIN') {
      return false;
    }
    return this.assignableRoles().some(
      (r) => (r.code || '').toUpperCase() === roleCode.toUpperCase(),
    );
  }

  onAddRoleToMember(member: OrganizationMember, event: Event): void {
    const selectEl = event.target as HTMLSelectElement;
    const roleId = selectEl.value;
    selectEl.value = '';
    if (!roleId) {
      return;
    }

    const currentRoleIds = this.resolveCurrentRoleIds(member);
    if (!currentRoleIds.includes(roleId)) {
      this.updateMemberRoles.emit({
        member,
        roleIds: [...currentRoleIds, roleId],
      });
    }
  }

  onRemoveRoleFromMember(member: OrganizationMember, roleCodeToRemove: string): void {
    const upperTarget = roleCodeToRemove.toUpperCase();
    const remainingIds = (member.roles || [])
      .filter((code) => code.toUpperCase() !== upperTarget)
      .map((code) => this.findRoleIdByCode(code))
      .filter((id): id is string => Boolean(id));

    this.updateMemberRoles.emit({
      member,
      roleIds: remainingIds,
    });
  }

  private resolveCurrentRoleIds(member: OrganizationMember): string[] {
    return (member.roles || [])
      .map((code) => this.findRoleIdByCode(code))
      .filter((id): id is string => Boolean(id));
  }

  private findRoleIdByCode(code: string): string | undefined {
    const upper = code.toUpperCase();
    return this.assignableRoles().find((r) => (r.code || '').toUpperCase() === upper)?.id;
  }

  onOrgStatusChange(event: Event): void {
    const status = (event.target as HTMLSelectElement).value as OrganizationStatus;
    if (status && status !== this.org().status) {
      this.changeOrgStatus.emit({ org: this.org(), status });
    }
  }

  onMemberStatusChange(member: OrganizationMember, event: Event): void {
    const status = (event.target as HTMLSelectElement).value as OrganizationMemberStatus;
    if (status && status !== member.status) {
      this.updateMemberStatus.emit({ member, status });
    }
  }

  selectCandidate(u: AdminUser): void {
    this.selectedUser.set(u);
    this.dropdownOpen.set(false);
    this.assignSearch.set('');
  }

  clearCandidate(): void {
    this.selectedUser.set(null);
    this.dropdownOpen.set(false);
  }

  onRoleSelect(event: Event): void {
    const val = (event.target as HTMLSelectElement).value;
    this.selectedRoleId.set(val);
  }

  onInitialStatusSelect(event: Event): void {
    const val = (event.target as HTMLSelectElement).value as OrganizationMemberStatus;
    if (val) {
      this.selectedMemberStatus.set(val);
    }
  }

  onDefaultOrgToggle(event: Event): void {
    const checked = (event.target as HTMLInputElement).checked;
    this.selectedDefaultOrg.set(checked);
  }

  onSearchInput(event: Event): void {
    const val = (event.target as HTMLInputElement).value;
    this.assignSearch.set(val);
    this.dropdownOpen.set(true);
  }

  onMemberSearchInput(event: Event): void {
    const val = (event.target as HTMLInputElement).value;
    this.memberSearch.set(val);
  }

  onMemberStatusFilterChange(event: Event): void {
    const val = (event.target as HTMLSelectElement).value;
    this.memberStatusFilter.set(val);
  }
}
