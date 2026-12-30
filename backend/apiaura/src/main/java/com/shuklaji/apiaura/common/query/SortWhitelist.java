package com.shuklaji.apiaura.common.query;

import com.shuklaji.apiaura.common.exception.BadRequestException;
import org.springframework.data.domain.Sort;

import java.util.Locale;
import java.util.Map;

/**
 * Strictly validates and maps externally requested sort parameters against an explicit column whitelist
 * to prevent dynamic JPQL/SQL injection and unindexed full-table sorts.
 */
public final class SortWhitelist {

    private SortWhitelist() {
    }

    public static Sort resolve(
            String requestedField,
            String requestedDirection,
            Map<String, String> allowedFields,
            String defaultField,
            Sort.Direction defaultDirection
    ) {
        String key = (requestedField == null || requestedField.isBlank())
                ? defaultField
                : requestedField.trim();
        String entityProperty = allowedFields.get(key);
        if (entityProperty == null) {
            throw new BadRequestException(
                    "Unsupported sort field '" + key + "'. Allowed fields: " + String.join(", ", allowedFields.keySet())
            );
        }
        Sort.Direction direction = parseDirection(requestedDirection, defaultDirection);
        if ("id".equals(entityProperty)) {
            return Sort.by(direction, entityProperty);
        }
        return Sort.by(new Sort.Order(direction, entityProperty), new Sort.Order(direction, "id"));
    }

    public static Sort.Direction parseDirection(String rawDirection, Sort.Direction fallback) {
        if (rawDirection == null || rawDirection.isBlank()) {
            return fallback;
        }
        String normalized = rawDirection.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "ASC" -> Sort.Direction.ASC;
            case "DESC" -> Sort.Direction.DESC;
            default -> throw new BadRequestException("Sort direction must be 'asc' or 'desc'");
        };
    }

    public static int clampPageSize(int requested, int defaultSize, int maxSize) {
        if (requested <= 0) {
            return defaultSize;
        }
        return Math.min(requested, maxSize);
    }
}
