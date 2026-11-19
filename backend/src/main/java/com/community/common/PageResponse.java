package com.community.common;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

// 목록 페이징 응답 형식.
// 내용(content), 현재 페이지(page, 0부터 시작), 페이지 크기(size), 전체 건수(totalElements), 전체 페이지 수(totalPages)
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(page.getContent().stream().map(mapper).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
                // 엔티티 목록을 mapper로 응답용 DTO로 반환해 게시글 목록에서 사용한다.
    }
}
