package com.shrunity.Itfirm.DTO.response;

import org.springframework.data.domain.Page;

import java.util.List;

/** One page of a list. Pages are numbered from 0. */
public record PageResponse<T>(List<T> content, int page, int totalPages, long totalElements) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getTotalPages(), page.getTotalElements());
    }
}
