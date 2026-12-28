import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { vi } from 'vitest';
import { AdminService } from '../../core/services/admin.service';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';
import { ProjectDto, ProjectMemberDto } from '../../core/models/workspace.models';
import { ProjectsPageComponent } from './projects-page.component';
import { signal } from '@angular/core';

describe('ProjectsPageComponent', () => {
  const mockProject: ProjectDto = {
    id: 'p-1',
    name: 'Orders API',
    description: 'Order processing endpoints',
    baseUrl: 'http://localhost:8080',
    organizationId: 'org-1',
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-10T10:00:00Z',
  };

  const mockMembers: ProjectMemberDto[] = [
    {
      id: 'pm-1',
      projectId: 'p-1',
      userId: 'u-owner',
      userName: 'Owner User',
      userEmail: 'owner@apiaura.io',
      role: 'OWNER',
      createdAt: '2026-12-01T10:00:00Z',
    },
  ];

  let workspaceSpy: {
    activeProjectId: ReturnType<typeof signal<string | null>>;
    getMyProjects: ReturnType<typeof vi.fn>;
    getProjectMembers: ReturnType<typeof vi.fn>;
    addProjectMember: ReturnType<typeof vi.fn>;
    updateProjectMemberRole: ReturnType<typeof vi.fn>;
    removeProjectMember: ReturnType<typeof vi.fn>;
    getEnvironments: ReturnType<typeof vi.fn>;
    getFolders: ReturnType<typeof vi.fn>;
    getWorkflowsByProject: ReturnType<typeof vi.fn>;
    deleteProject: ReturnType<typeof vi.fn>;
    updateProject: ReturnType<typeof vi.fn>;
    createProject: ReturnType<typeof vi.fn>;
    exportCollection: ReturnType<typeof vi.fn>;
    importCollection: ReturnType<typeof vi.fn>;
  };

  let adminSpy: {
    getOrganizationMembers: ReturnType<typeof vi.fn>;
    getUsers: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    workspaceSpy = {
      activeProjectId: signal<string | null>('p-1'),
      getMyProjects: vi.fn().mockReturnValue(of([mockProject])),
      getProjectMembers: vi.fn().mockReturnValue(of(mockMembers)),
      addProjectMember: vi.fn().mockReturnValue(
        of({
          id: 'pm-2',
          projectId: 'p-1',
          userId: 'u-alice',
          userName: 'Alice Dev',
          userEmail: 'alice@apiaura.io',
          role: 'EDITOR',
          createdAt: '2026-12-12T10:00:00Z',
        }),
      ),
      updateProjectMemberRole: vi.fn().mockReturnValue(
        of({
          id: 'pm-2',
          projectId: 'p-1',
          userId: 'u-alice',
          userName: 'Alice Dev',
          userEmail: 'alice@apiaura.io',
          role: 'MEMBER',
          createdAt: '2026-12-12T10:00:00Z',
        }),
      ),
      removeProjectMember: vi.fn().mockReturnValue(of(undefined)),
      getEnvironments: vi.fn().mockReturnValue(of([{ id: 'env-1' }])),
      getFolders: vi.fn().mockReturnValue(of([{ id: 'f-1' }, { id: 'f-2' }])),
      getWorkflowsByProject: vi.fn().mockReturnValue(of([{ id: 'wf-1' }])),
      deleteProject: vi.fn().mockReturnValue(of(undefined)),
      updateProject: vi.fn().mockReturnValue(of(mockProject)),
      createProject: vi.fn().mockReturnValue(of(mockProject)),
      exportCollection: vi.fn().mockReturnValue(of({})),
      importCollection: vi.fn().mockReturnValue(of({ foldersCreated: 1, apisCreated: 2 })),
    };

    adminSpy = {
      getOrganizationMembers: vi.fn().mockReturnValue(
        of([
          {
            id: 'om-1',
            organizationId: 'org-1',
            organizationName: 'Acme',
            userId: 'u-owner',
            userName: 'Owner User',
            userEmail: 'owner@apiaura.io',
            status: 'ACTIVE',
            defaultOrganization: true,
          },
          {
            id: 'om-2',
            organizationId: 'org-1',
            organizationName: 'Acme',
            userId: 'u-alice',
            userName: 'Alice Dev',
            userEmail: 'alice@apiaura.io',
            status: 'ACTIVE',
            defaultOrganization: true,
          },
        ]),
      ),
      getUsers: vi.fn().mockReturnValue(
        of([
          { id: 'u-alice', name: 'Alice Dev', email: 'alice@apiaura.io' },
          { id: 'u-bob', name: 'Bob QA', email: 'bob@apiaura.io' },
        ]),
      ),
    };

    const authStub = {
      currentUser: signal({ id: 'u-admin', name: 'Admin User', email: 'admin@apiaura.io', roles: ['ADMIN'] }),
      isAdmin: () => true,
      isSuperAdmin: () => false,
    };

    await TestBed.configureTestingModule({
      imports: [ProjectsPageComponent],
      providers: [
        provideRouter([]),
        { provide: WorkspaceService, useValue: workspaceSpy },
        { provide: AdminService, useValue: adminSpy },
        { provide: AuthService, useValue: authStub },
      ],
    }).compileComponents();
  });

  it('opens the project details pane with summary counts and loads candidate users for admin', () => {
    const fixture = TestBed.createComponent(ProjectsPageComponent);
    fixture.detectChanges();

    const comp = fixture.componentInstance;
    comp.openDetails(mockProject);
    fixture.detectChanges();

    expect(comp.selectedProject()?.id).toBe('p-1');
    expect(comp.members().length).toBe(1);
    expect(comp.detailEnvCount()).toBe(1);
    expect(comp.detailFolderCount()).toBe(2);
    expect(comp.detailWorkflowCount()).toBe(1);
    expect(adminSpy.getOrganizationMembers).toHaveBeenCalledWith('org-1');
    expect(adminSpy.getUsers).toHaveBeenCalled();
    expect(comp.candidateUsers().map((u) => u.userId)).toEqual(['u-owner', 'u-alice', 'u-bob']);

    const el: HTMLElement = fixture.nativeElement;
    expect(el.textContent).toContain('Project Details');
    expect(el.textContent).toContain('Orders API');
    expect(el.textContent).toContain('Project Members');
  });

  it('allows admin to add a member, change their role, and remove them inside the details pane', () => {
    const fixture = TestBed.createComponent(ProjectsPageComponent);
    fixture.detectChanges();

    const comp = fixture.componentInstance;
    comp.openDetails(mockProject);
    fixture.detectChanges();

    comp.handleAddMember({ userId: 'u-alice', role: 'EDITOR' });
    expect(workspaceSpy.addProjectMember).toHaveBeenCalledWith('p-1', {
      userId: 'u-alice',
      role: 'EDITOR',
    });
    expect(comp.members().length).toBe(2);

    comp.handleChangeMemberRole({ userId: 'u-alice', role: 'MEMBER' });
    expect(workspaceSpy.updateProjectMemberRole).toHaveBeenCalledWith('p-1', 'u-alice', 'MEMBER');
    expect(comp.members().find((m) => m.userId === 'u-alice')?.role).toBe('MEMBER');

    comp.removeMember('u-alice');
    expect(workspaceSpy.removeProjectMember).toHaveBeenCalledWith('p-1', 'u-alice');
    expect(comp.members().length).toBe(1);
  });
});
