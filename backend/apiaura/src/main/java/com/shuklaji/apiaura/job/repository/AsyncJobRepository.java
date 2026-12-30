package com.shuklaji.apiaura.job.repository;

import com.shuklaji.apiaura.job.entity.AsyncJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AsyncJobRepository extends JpaRepository<AsyncJob, UUID> {

    Optional<AsyncJob> findByIdAndUserId(UUID id, UUID userId);

    Optional<AsyncJob> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);

    Page<AsyncJob> findAllByUserIdOrderByCreatedAtDescIdDesc(UUID userId, Pageable pageable);
}
