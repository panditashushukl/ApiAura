package com.shuklaji.apiaura.organization.repository;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, UUID> {

    List<OrganizationMember> findByOrganizationId(UUID organizationId);

    List<OrganizationMember> findByOrganizationIdAndStatus(UUID organizationId, OrganizationMemberStatus status);

    List<OrganizationMember> findByUserId(UUID userId);

    List<OrganizationMember> findByUserIdAndStatus(UUID userId, OrganizationMemberStatus status);

    Optional<OrganizationMember> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    Optional<OrganizationMember> findByOrganizationIdAndUserIdAndStatus(
            UUID organizationId,
            UUID userId,
            OrganizationMemberStatus status
    );

    Optional<OrganizationMember> findByUserIdAndDefaultOrganizationTrue(UUID userId);

    boolean existsByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    boolean existsByOrganizationIdAndUserIdAndStatus(
            UUID organizationId,
            UUID userId,
            OrganizationMemberStatus status
    );

    long countByOrganizationId(UUID organizationId);

    long countByOrganizationIdAndStatus(UUID organizationId, OrganizationMemberStatus status);

    void deleteByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    @Query("""
            SELECT DISTINCT m
            FROM OrganizationMember m
            JOIN FETCH m.organization
            JOIN FETCH m.user
            WHERE m.user.id = :userId
            """)
    List<OrganizationMember> findAllByUserIdWithOrganizationAndUser(@Param("userId") UUID userId);

    @Query("""
            SELECT DISTINCT m
            FROM OrganizationMember m
            LEFT JOIN FETCH m.memberRoles mr
            LEFT JOIN FETCH mr.role
            WHERE m.organization.id = :organizationId
              AND m.user.id = :userId
            """)
    Optional<OrganizationMember> findByOrganizationIdAndUserIdWithRoles(
            @Param("organizationId") UUID organizationId,
            @Param("userId") UUID userId
    );

    @Query("""
            SELECT DISTINCT m
            FROM OrganizationMember m
            JOIN FETCH m.user
            JOIN FETCH m.organization
            LEFT JOIN FETCH m.memberRoles mr
            LEFT JOIN FETCH mr.role
            WHERE m.organization.id = :organizationId
              AND m.user.id = :userId
            """)
    Optional<OrganizationMember> findByOrganizationIdAndUserIdWithDetails(
            @Param("organizationId") UUID organizationId,
            @Param("userId") UUID userId
    );

    @Query("""
            SELECT DISTINCT m
            FROM OrganizationMember m
            JOIN FETCH m.user
            JOIN FETCH m.organization
            LEFT JOIN FETCH m.memberRoles mr
            LEFT JOIN FETCH mr.role
            WHERE m.organization.id = :organizationId
            ORDER BY m.createdAt ASC
            """)
    List<OrganizationMember> findAllByOrganizationIdWithUserAndRoles(
            @Param("organizationId") UUID organizationId
    );
}
