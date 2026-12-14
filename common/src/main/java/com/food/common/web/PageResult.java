package com.food.common.web;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** Simple JSON-friendly page: content plus paging numbers. */
public record PageResult<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    public static <E, T> PageResult<T> from(Page<E> page, Function<E, T> mapper) {
        return new PageResult<>(page.getContent().stream().map(mapper).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
