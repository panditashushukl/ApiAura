package com.shuklaji.apiaura.project.service;

import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.common.enums.ProjectMemberRole;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ForbiddenException;
import com.shuklaji.apiaura.common.security.UserPrincipal;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.repository.OrganizationRepository;
import com.shuklaji.apiaura.project.dto.request.AddProjectMemberRequest;
import com.shuklaji.apiaura.project.dto.request.UpdateProjectMemberRoleRequest;
import com.shuklaji.apiaura.project.dto.response.ProjectMemberResponse;
import com.shuklaji.apiaura.project.dto.response.ProjectResponse;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.entity.ProjectMember;
import com.shuklaji.apiaura.project.repository.ProjectMemberRepository;
import com.shuklaji.apiaura.project.repository.ProjectRepository;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjectServiceImplTest {

    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private ProjectMemberRepository projectMemberRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private AuditEventPublisher auditPublisher;

    private ProjectAccessHelper accessHelper;
    private ProjectServiceImpl projectService;

    @BeforeEach
    void setUp() {
        accessHelper = new ProjectAccessHelper(projectMemberRepository, projectRepository);
        projectService = new ProjectServiceImpl(
                projectRepository,
                projectMemberRepository,
                accessHelper,
                userRepository,
                organizationRepository,
                auditPublisher
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void orgAdminCanListAndAddMembersToProjectInSameOrganization() {
        UUID orgId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();

        authenticateAs(adminId, orgId, "ADMIN");

        Organization org = new Organization();
        org.setId(orgId);
        Project project = new Project();
        project.setId(projectId);
        project.setName("Billing API");
        project.setOrganization(org);

        User target = new User();
        target.setId(targetUserId);
        target.setName("Alice Dev");
        target.setEmail("alice@apiaura.test");

        when(projectRepository.findAllByOrganizationId(orgId)).thenReturn(List.of(project));
        when(projectRepository.findAllByMembersUserId(adminId)).thenReturn(List.of());
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, adminId)).thenReturn(Optional.empty());
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(userRepository.findById(targetUserId)).thenReturn(Optional.of(target));
        when(projectMemberRepository.existsByProjectIdAndUserId(projectId, targetUserId)).thenReturn(false);
        when(projectMemberRepository.save(any(ProjectMember.class))).thenAnswer(inv -> {
            ProjectMember m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            return m;
        });

        List<ProjectResponse> visible = projectService.getMyProjects(adminId);
        assertThat(visible).hasSize(1);
        assertThat(visible.get(0).getId()).isEqualTo(projectId);

        AddProjectMemberRequest req = new AddProjectMemberRequest();
        req.setUserId(targetUserId);
        req.setRole(ProjectMemberRole.EDITOR);

        ProjectMemberResponse added = projectService.addMember(projectId, adminId, req);
        assertThat(added.getUserId()).isEqualTo(targetUserId);
        assertThat(added.getRole()).isEqualTo(ProjectMemberRole.EDITOR);
    }

    @Test
    void nonOwnerMemberCannotAssignOwnerRole() {
        UUID projectId = UUID.randomUUID();
        UUID editorId = UUID.randomUUID();
        authenticateAs(editorId, UUID.randomUUID(), "GUEST");

        Project project = new Project();
        project.setId(projectId);

        ProjectMember editor = new ProjectMember();
        editor.setProject(project);
        editor.setRole(ProjectMemberRole.EDITOR);

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, editorId)).thenReturn(Optional.of(editor));

        AddProjectMemberRequest req = new AddProjectMemberRequest();
        req.setUserId(UUID.randomUUID());
        req.setRole(ProjectMemberRole.OWNER);

        assertThatThrownBy(() -> projectService.addMember(projectId, editorId, req))
                .isInstanceOf(ForbiddenException.class)
                .hasMessageContaining("OWNER");
    }

    @Test
    void updateMemberRolePreventsDemotingLastOwnerAndAllowsChangingRole() {
        UUID orgId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        UUID ownerUserId = UUID.randomUUID();
        UUID memberUserId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();

        authenticateAs(adminId, orgId, "SUPER_ADMIN");

        Organization org = new Organization();
        org.setId(orgId);
        Project project = new Project();
        project.setId(projectId);
        project.setOrganization(org);

        User ownerUser = new User();
        ownerUser.setId(ownerUserId);
        ownerUser.setName("Owner");
        ownerUser.setEmail("owner@apiaura.test");
        ProjectMember ownerMember = new ProjectMember();
        ownerMember.setId(UUID.randomUUID());
        ownerMember.setProject(project);
        ownerMember.setUser(ownerUser);
        ownerMember.setRole(ProjectMemberRole.OWNER);

        User regularUser = new User();
        regularUser.setId(memberUserId);
        regularUser.setName("Bob");
        regularUser.setEmail("bob@apiaura.test");
        ProjectMember regularMember = new ProjectMember();
        regularMember.setId(UUID.randomUUID());
        regularMember.setProject(project);
        regularMember.setUser(regularUser);
        regularMember.setRole(ProjectMemberRole.VIEWER);

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, adminId)).thenReturn(Optional.empty());
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));
        when(projectMemberRepository.findByProjectIdAndUserId(projectId, ownerUserId)).thenReturn(Optional.of(ownerMember));
        when(projectMemberRepository.countByProjectIdAndRole(projectId, ProjectMemberRole.OWNER)).thenReturn(1L);

        UpdateProjectMemberRoleRequest demote = new UpdateProjectMemberRoleRequest();
        demote.setRole(ProjectMemberRole.EDITOR);
        assertThatThrownBy(() -> projectService.updateMemberRole(projectId, adminId, ownerUserId, demote))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("at least one owner");

        when(projectMemberRepository.findByProjectIdAndUserId(projectId, memberUserId)).thenReturn(Optional.of(regularMember));
        when(projectMemberRepository.save(any(ProjectMember.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateProjectMemberRoleRequest promote = new UpdateProjectMemberRoleRequest();
        promote.setRole(ProjectMemberRole.EDITOR);
        ProjectMemberResponse updated = projectService.updateMemberRole(projectId, adminId, memberUserId, promote);
        assertThat(updated.getRole()).isEqualTo(ProjectMemberRole.EDITOR);
        verify(projectMemberRepository).save(regularMember);
    }

    private void authenticateAs(UUID userId, UUID orgId, String roleCode) {
        UserPrincipal principal = new UserPrincipal(
                userId,
                "actor@apiaura.test",
                "Actor",
                null,
                UserStatus.ACTIVE,
                orgId,
                Set.of(roleCode),
                Set.of(),
                List.of(new SimpleGrantedAuthority("ROLE_" + roleCode))
        );
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                principal.getAuthorities()
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
