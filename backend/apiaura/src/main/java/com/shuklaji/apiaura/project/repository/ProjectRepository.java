package com.shuklaji.apiaura.project.repository;

import com.shuklaji.apiaura.project.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    List<Project> findAllByMembersUserId(UUID userId);

    Optional<Project> findByIdAndMembersUserId(UUID id, UUID userId);

    List<Project> findAllByOrganizationId(UUID organizationId);
}
