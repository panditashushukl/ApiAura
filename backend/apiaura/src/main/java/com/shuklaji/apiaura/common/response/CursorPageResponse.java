package com.shuklaji.apiaura.common.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * Keyset/cursor-based pagination envelope engineered for O(log N) deep traversal across million-record tables.
 */
@Getter
@Builder
@AllArgsConstructor
public class CursorPageResponse<T> {

    private List<T> content;

    private String nextCursor;

    private boolean hasNext;

    private int size;

    private String sortField;

    private String sortDirection;

    /** Optional total count when explicitly requested and affordable. */
    private Long totalElements;
}
