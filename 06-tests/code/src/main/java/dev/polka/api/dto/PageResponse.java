package dev.polka.api.dto;

import java.util.List;

import org.springframework.data.domain.Page;

/** Одна страница списка + сведения о том, сколько всего элементов и страниц. */
public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalItems,
        int totalPages) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
