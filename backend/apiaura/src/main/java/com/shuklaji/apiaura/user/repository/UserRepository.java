package com.shuklaji.apiaura.user.repository;

import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmail(String email);

    boolean existsByEmailIgnoreCase(String email);

    Optional<User> findByEmailAndStatus(String email, UserStatus status);

    List<User> findByStatus(UserStatus status);

    long countByStatus(UserStatus status);

    @Query("""
            SELECT DISTINCT m.user
            FROM OrganizationMember m
            WHERE m.organization.id = :organizationId
            """)
    List<User> findAllByOrganizationId(@Param("organizationId") UUID organizationId);

    @Query("""
            SELECT u
            FROM User u
            WHERE (:status IS NULL OR u.status = :status)
              AND (
                  :search IS NULL
                  OR LOWER(u.name) LIKE LOWER(CONCAT('%', :search, '%'))
                  OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%'))
              )
            ORDER BY u.createdAt DESC
            """)
    Page<User> searchAll(
            @Param("search") String search,
            @Param("status") UserStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT DISTINCT m.user
            FROM OrganizationMember m
            WHERE m.organization.id = :organizationId
              AND (:status IS NULL OR m.user.status = :status)
              AND (
                  :search IS NULL
                  OR LOWER(m.user.name) LIKE LOWER(CONCAT('%', :search, '%'))
                  OR LOWER(m.user.email) LIKE LOWER(CONCAT('%', :search, '%'))
              )
            """)
    Page<User> searchByOrganizationId(
            @Param("organizationId") UUID organizationId,
            @Param("search") String search,
            @Param("status") UserStatus status,
            Pageable pageable
    );
}
