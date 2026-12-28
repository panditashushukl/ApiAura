import { CommonModule } from '@angular/common';
import { Component, computed, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ProjectDto,
  ProjectMemberDto,
  ProjectMemberRole,
} from '../../core/models/workspace.models';

export interface ProjectCandidateUser {
  userId: string;
  name: string;
  email: string;
  source?: string;
}

@Component({
  selector: 'app-project-details-pane',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './project-details-pane.component.html',
})
export class ProjectDetailsPaneComponent {
  readonly project = input.required<ProjectDto>();
  readonly isActive = input<boolean>(false);
  readonly currentAccessLabel = input<string | null>(null);
  readonly members = input<ProjectMemberDto[]>([]);
  readonly candidateUsers = input<ProjectCandidateUser[]>([]);
  readonly isAdminUser = input<boolean>(false);
  readonly canEdit = input<boolean>(false);
  readonly canAddMembers = input<boolean>(false);
  readonly canManageMembers = input<boolean>(false);
  readonly currentUserId = input<string | null>(null);
  readonly isLoadingMembers = input<boolean>(false);
  readonly isLoadingCandidates = input<boolean>(false);
  readonly isMutatingMember = input<boolean>(false);
  readonly environmentCount = input<number>(0);
  readonly folderCount = input<number>(0);
  readonly workflowCount = input<number>(0);

  readonly back = output<void>();
  readonly setActive = output<ProjectDto>();
  readonly openWorkbench = output<ProjectDto>();
  readonly editProject = output<ProjectDto>();
  readonly openImportExport = output<ProjectDto>();
  readonly deleteProject = output<string>();
  readonly addMember = output<{ userId?: string; email?: string; role: ProjectMemberRole }>();
  readonly changeMemberRole = output<{ userId: string; role: ProjectMemberRole }>();
  readonly removeMember = output<string>();

  readonly copiedId = signal<boolean>(false);
  readonly addMode = signal<'search' | 'email'>('search');
  readonly candidateSearch = signal<string>('');
  readonly dropdownOpen = signal<boolean>(false);
  readonly selectedCandidate = signal<ProjectCandidateUser | null>(null);
  readonly emailInput = signal<string>('');
  readonly selectedRole = signal<ProjectMemberRole>('MEMBER');
  readonly memberFilter = signal<string>('');

  readonly assignableRoles = computed<ProjectMemberRole[]>(() =>
    this.canManageMembers()
      ? ['VIEWER', 'MEMBER', 'EDITOR', 'OWNER']
      : ['VIEWER', 'MEMBER', 'EDITOR'],
  );

  readonly effectiveAddMode = computed<'search' | 'email'>(() =>
    this.isAdminUser() ? this.addMode() : 'email',
  );

  readonly ownerCount = computed(
    () => this.members().filter((m) => m.role === 'OWNER').length,
  );

  readonly availableCandidates = computed(() => {
    const existingIds = new Set(this.members().map((m) => m.userId));
    const q = this.candidateSearch().trim().toLowerCase();
    return this.candidateUsers()
      .filter((u) => !existingIds.has(u.userId))
      .filter((u) => {
        if (!q) return true;
        return (
          u.name.toLowerCase().includes(q) ||
          u.email.toLowerCase().includes(q)
        );
      });
  });

  readonly filteredMembers = computed(() => {
    const q = this.memberFilter().trim().toLowerCase();
    if (!q) return this.members();
    return this.members().filter(
      (m) =>
        m.userName.toLowerCase().includes(q) ||
        m.userEmail.toLowerCase().includes(q) ||
        m.role.toLowerCase().includes(q),
    );
  });

  readonly canSubmitAdd = computed(() => {
    if (this.isMutatingMember()) return false;
    if (this.effectiveAddMode() === 'search') {
      return !!this.selectedCandidate();
    }
    return this.emailInput().trim().length > 0;
  });

  copyProjectId(): void {
    const id = this.project().id;
    if (typeof navigator !== 'undefined' && navigator.clipboard) {
      navigator.clipboard.writeText(id).catch(() => {});
    }
    this.copiedId.set(true);
    setTimeout(() => this.copiedId.set(false), 1800);
  }

  selectCandidate(candidate: ProjectCandidateUser): void {
    this.selectedCandidate.set(candidate);
    this.candidateSearch.set('');
    this.dropdownOpen.set(false);
  }

  clearCandidate(): void {
    this.selectedCandidate.set(null);
    this.candidateSearch.set('');
  }

  submitAddMember(): void {
    if (!this.canSubmitAdd()) return;
    if (this.effectiveAddMode() === 'search') {
      const candidate = this.selectedCandidate();
      if (!candidate) return;
      this.addMember.emit({ userId: candidate.userId, role: this.selectedRole() });
      this.selectedCandidate.set(null);
      this.candidateSearch.set('');
      this.dropdownOpen.set(false);
    } else {
      const email = this.emailInput().trim();
      if (!email) return;
      this.addMember.emit({ email, role: this.selectedRole() });
      this.emailInput.set('');
    }
  }

  onMemberRoleChange(member: ProjectMemberDto, event: Event): void {
    const nextRole = (event.target as HTMLSelectElement).value as ProjectMemberRole;
    if (nextRole && nextRole !== member.role) {
      this.changeMemberRole.emit({ userId: member.userId, role: nextRole });
    }
  }

  isLastOwner(member: ProjectMemberDto): boolean {
    return member.role === 'OWNER' && this.ownerCount() <= 1;
  }

  canRemoveMember(member: ProjectMemberDto): boolean {
    if (!this.canManageMembers()) return false;
    if (this.isLastOwner(member)) return false;
    if (member.role === 'OWNER' && member.userId === this.currentUserId()) return false;
    return true;
  }

  roleBadgeClass(role: string): string {
    switch (role.toUpperCase()) {
      case 'OWNER':
        return 'bg-gold-500/15 text-gold-600 dark:text-gold-400 border-gold-500/30';
      case 'SUPER_ADMIN':
      case 'ADMIN':
      case 'EDITOR':
        return 'bg-bhagwa-500/10 text-bhagwa border-bhagwa-500/25';
      case 'MEMBER':
        return 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/25';
      default:
        return 'bg-subtle text-secondary border-app';
    }
  }
}
