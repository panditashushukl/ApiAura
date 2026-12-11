package com.shuklaji.apiaura.organization.entity;

import com.shuklaji.apiaura.common.entity.BaseEntity;
import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.user.entity.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
@Entity
@Table(
        name = "organization_members",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_organization_member", columnNames = {"organization_id", "user_id"})
        },
        indexes = {
                @Index(name = "idx_organization_members_org_id", columnList = "organization_id"),
                @Index(name = "idx_organization_members_user_id", columnList = "user_id")
        }
)
public class OrganizationMember extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrganizationMemberStatus status = OrganizationMemberStatus.ACTIVE;

    @Column(name = "is_default", nullable = false)
    private boolean defaultOrganization = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invited_by")
    private User invitedBy;

    @Column(name = "joined_at")
    private Instant joinedAt;

    @OneToMany(mappedBy = "member", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private Set<MemberRole> memberRoles = new HashSet<>();
}
