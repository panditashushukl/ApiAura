package com.shuklaji.apiaura.permission.repository;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.permission.entity.Permission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PermissionRepository extends JpaRepository<Permission, UUID> {

    Optional<Permission> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByCodeIgnoreCase(String code);

    List<Permission> findByResource(String resource);

    List<Permission> findByResourceIgnoreCaseOrderByActionAsc(String resource);

    List<Permission> findAllByOrderByResourceAscActionAsc();

    List<Permission> findByAction(String action);

    List<Permission> findByResourceAndAction(String resource, String action);

    List<Permission> findByCodeIn(Collection<String> codes);

    @Query("""
            SELECT DISTINCT rp.permission
            FROM MemberRole mr
            JOIN mr.role r
            JOIN r.rolePermissions rp
            WHERE mr.member.id = :memberId
            """)
    List<Permission> findAllByMemberId(@Param("memberId") UUID memberId);

    @Query("""
            SELECT DISTINCT rp.permission
            FROM MemberRole mr
            JOIN mr.member m
            JOIN mr.role r
            JOIN r.rolePermissions rp
            WHERE m.user.id = :userId
              AND m.organization.id = :organizationId
              AND m.status = :memberStatus
            """)
    List<Permission> findAllByUserIdAndOrganizationIdAndMemberStatus(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId,
            @Param("memberStatus") OrganizationMemberStatus memberStatus
    );
}
