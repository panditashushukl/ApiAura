package com.shuklaji.apiaura.organization.repository;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.organization.entity.Organization;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    Optional<Organization> findBySlug(String slug);

    Optional<Organization> findBySlugIgnoreCase(String slug);

    boolean existsBySlug(String slug);

    boolean existsBySlugIgnoreCase(String slug);

    List<Organization> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<Organization> findByPhone(String phone);

    List<Organization> findByIndustryIgnoreCase(String industry);

    List<Organization> findByCountryIgnoreCase(String country);

    List<Organization> findByOwnerId(UUID ownerId);

    List<Organization> findByStatus(OrganizationStatus status);

    long countByOwnerId(UUID ownerId);

    @Query("""
            SELECT m.organization
            FROM OrganizationMember m
            WHERE m.user.id = :userId
            """)
    List<Organization> findAllByMemberUserId(@Param("userId") UUID userId);

    @Query("""
            SELECT m.organization
            FROM OrganizationMember m
            WHERE m.user.id = :userId
              AND m.status = :status
            """)
    List<Organization> findAllByMemberUserIdAndMembershipStatus(
            @Param("userId") UUID userId,
            @Param("status") OrganizationMemberStatus status
    );

    @Query("""
            SELECT DISTINCT o
            FROM Organization o
            LEFT JOIN o.members m
            WHERE o.owner.id = :userId
               OR (m.user.id = :userId AND m.status = :memberStatus)
            ORDER BY o.name ASC
            """)
    List<Organization> findAllAccessibleByUserId(
            @Param("userId") UUID userId,
            @Param("memberStatus") OrganizationMemberStatus memberStatus
    );

    @Query("""
            SELECT o
            FROM Organization o
            WHERE (:status IS NULL OR o.status = :status)
              AND (
                  :search IS NULL
                  OR LOWER(o.name) LIKE LOWER(CONCAT('%', :search, '%'))
                  OR LOWER(o.slug) LIKE LOWER(CONCAT('%', :search, '%'))
              )
            ORDER BY o.createdAt DESC
            """)
    Page<Organization> searchAll(
            @Param("search") String search,
            @Param("status") OrganizationStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT DISTINCT o
            FROM Organization o
            LEFT JOIN o.members m
            WHERE (o.owner.id = :userId OR (m.user.id = :userId AND m.status = :memberStatus))
              AND (:status IS NULL OR o.status = :status)
              AND (
                  :search IS NULL
                  OR LOWER(o.name) LIKE LOWER(CONCAT('%', :search, '%'))
                  OR LOWER(o.slug) LIKE LOWER(CONCAT('%', :search, '%'))
              )
            """)
    Page<Organization> searchAccessibleByUserId(
            @Param("userId") UUID userId,
            @Param("memberStatus") OrganizationMemberStatus memberStatus,
            @Param("search") String search,
            @Param("status") OrganizationStatus status,
            Pageable pageable
    );
}
