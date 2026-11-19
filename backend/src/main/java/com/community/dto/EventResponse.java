package com.community.dto;

import com.community.auth.SessionUser;
import com.community.domain.Event;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 일정 응답 형식.
 * 날짜는 오름차순으로 정렬해 내려준다. mine 은 내가 만든 일정(수정 가능),
 * canDelete 는 내 일정이거나 관리자(삭제 가능)임을 뜻하며 프론트의 버튼 표시에 쓰인다.
 */
public record EventResponse(Long id, String title, String description, List<LocalDate> dates,
                            Long authorId, String authorName, LocalDateTime createdAt,
                            boolean mine, boolean canDelete) {
    public static EventResponse of(Event e, SessionUser user) {
        boolean mine = e.getAuthorId().equals(user.userId());
        return new EventResponse(e.getId(), e.getTitle(), e.getDescription(),
                e.getDates().stream().sorted().toList(),
                e.getAuthorId(), e.getAuthorName(), e.getCreatedAt(), mine, mine || user.isAdmin());
    }
}
