package com.talentOS.talentos.common.response;

import java.util.List;

import org.springframework.data.domain.Page;

/**
 * Stable JSON shape for paginated lists. We never serialize Spring Data's {@link Page} directly:
 * its JSON structure is an internal detail that can change between versions.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
