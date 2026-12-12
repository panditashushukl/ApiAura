package com.shuklaji.apiaura.environment.repository;

import com.shuklaji.apiaura.environment.entity.Environment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EnvironmentRepository extends JpaRepository<Environment, UUID> {

    List<Environment> findAllByProjectId(UUID projectId);

    Optional<Environment> findByProjectIdAndIsDefaultTrue(UUID projectId);

    Optional<Environment> findByProjectIdAndName(UUID projectId, String name);

    boolean existsByProjectIdAndName(UUID projectId, String name);
}
