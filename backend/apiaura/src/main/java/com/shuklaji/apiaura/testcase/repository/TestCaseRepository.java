package com.shuklaji.apiaura.testcase.repository;

import com.shuklaji.apiaura.testcase.entity.TestCase;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TestCaseRepository extends JpaRepository<TestCase, UUID> {

    List<TestCase> findAllByApiId(UUID apiId);

    List<TestCase> findAllByApiIdAndEnabledTrue(UUID apiId);
}
