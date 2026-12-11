package com.shuklaji.apiaura.role.repository;

import com.shuklaji.apiaura.role.entity.MemberRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MemberRoleRepository extends JpaRepository<MemberRole, UUID> {

    List<MemberRole> findByMemberId(UUID memberId);

    List<MemberRole> findByRoleId(UUID roleId);

    Optional<MemberRole> findByMemberIdAndRoleId(UUID memberId, UUID roleId);

    boolean existsByMemberIdAndRoleId(UUID memberId, UUID roleId);

    void deleteByMemberIdAndRoleId(UUID memberId, UUID roleId);

    void deleteByMemberId(UUID memberId);

    long countByRoleId(UUID roleId);

    @Query("""
            SELECT mr
            FROM MemberRole mr
            JOIN FETCH mr.role
            WHERE mr.member.id = :memberId
            """)
    List<MemberRole> findByMemberIdWithRole(@Param("memberId") UUID memberId);

    @Query("""
            SELECT mr
            FROM MemberRole mr
            JOIN FETCH mr.role
            WHERE mr.member.user.id = :userId
              AND mr.member.organization.id = :organizationId
            """)
    List<MemberRole> findByUserIdAndOrganizationIdWithRole(
            @Param("userId") UUID userId,
            @Param("organizationId") UUID organizationId
    );
}
