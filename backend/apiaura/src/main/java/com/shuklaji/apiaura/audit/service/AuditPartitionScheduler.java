package com.shuklaji.apiaura.audit.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Ensures monthly PostgreSQL partitions exist for {@code activity_audit_logs}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuditPartitionScheduler {

    private static final DateTimeFormatter PARTITION_SUFFIX_FMT = DateTimeFormatter.ofPattern("yyyy_MM");
    private final JdbcTemplate jdbcTemplate;

    @PostConstruct
    public void initPartitions() {
        ensureUpcomingPartitions();
    }

    @Scheduled(cron = "0 0 1 1 * *")
    public void ensureUpcomingPartitions() {
        YearMonth current = YearMonth.now(ZoneOffset.UTC);
        for (int offset = 0; offset <= 2; offset++) {
            createPartitionIfMissing(current.plusMonths(offset));
        }
    }

    private void createPartitionIfMissing(YearMonth month) {
        String suffix = month.format(PARTITION_SUFFIX_FMT);
        String tableName = "activity_audit_logs_" + suffix;
        String startIso = month.atDay(1) + "T00:00:00Z";
        String endIso = month.plusMonths(1).atDay(1) + "T00:00:00Z";

        String sql = String.format(
                "CREATE TABLE IF NOT EXISTS %s PARTITION OF activity_audit_logs FOR VALUES FROM ('%s') TO ('%s')",
                tableName,
                startIso,
                endIso
        );
        try {
            jdbcTemplate.execute(sql);
        } catch (Exception ex) {
            log.debug("Could not ensure audit partition {}: {}", tableName, ex.getMessage());
        }
    }
}
