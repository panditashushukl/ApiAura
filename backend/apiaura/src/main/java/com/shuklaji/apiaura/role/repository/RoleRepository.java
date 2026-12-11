package com.shuklaji.apiaura.role.repository;

import com.shuklaji.apiaura.role.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByCode(String code);

    Optional<Role> findByCodeAndOrganizationIsNull(String code);

    Optional<Role> findByCodeAndOrganizationId(String code, UUID organizationId);

    boolean existsByCode(String code);

    boolean existsByCodeAndOrganizationIsNull(String code);

    boolean existsByCodeAndOrganizationId(String code, UUID organizationId);

    Optional<Role> findByName(String name);

    boolean existsByName(String name);

    boolean existsByNameAndOrganizationId(String name, UUID organizationId);

    List<Role> findBySystemRoleTrue();

    List<Role> findByOrganizationId(UUID organizationId);

    List<Role> findByOrganizationIdOrSystemRoleTrue(UUID organizationId);

    @Query("""
            SELECT DISTINCT r
            FROM Role r
            LEFT JOIN FETCH r.rolePermissions rp
            LEFT JOIN FETCH rp.permission
            LEFT JOIN FETCH r.organization
            WHERE r.id = :roleId
            """)
    Optional<Role> findByIdWithPermissions(@Param("roleId") UUID roleId);

    @Query("""
            SELECT r
            FROM Role r
            LEFT JOIN FETCH r.organization
            WHERE r.id = :roleId
            """)
    Optional<Role> findByIdWithOrganization(@Param("roleId") UUID roleId);

    @Query("""
            SELECT r
            FROM Role r
            LEFT JOIN FETCH r.organization
            ORDER BY r.systemRole DESC, r.name ASC
            """)
    List<Role> findAllWithOrganization();

    @Query("""
            SELECT r
            FROM Role r
            LEFT JOIN FETCH r.organization
            WHERE r.systemRole = true
            ORDER BY r.name ASC
            """)
    List<Role> findBySystemRoleTrueWithOrganization();

    @Query("""
            SELECT r
            FROM Role r
            LEFT JOIN FETCH r.organization
            WHERE r.organization.id = :organizationId
            ORDER BY r.name ASC
            """)
    List<Role> findByOrganizationIdWithOrganization(@Param("organizationId") UUID organizationId);

    @Query("""
            SELECT r
            FROM Role r
            LEFT JOIN FETCH r.organization
            WHERE r.organization.id = :organizationId
               OR r.systemRole = true
            ORDER BY r.systemRole DESC, r.name ASC
            """)
    List<Role> findByOrganizationIdOrSystemRoleTrueWithOrganization(@Param("organizationId") UUID organizationId);
    @Query("""
            SELECT r
            FROM Role r
            LEFT JOIN FETCH r.organization
            WHERE r.id IN :roleIds
            """)
    List<Role> findByIdInWithOrganization(@Param("roleIds") Collection<UUID> roleIds);
}
