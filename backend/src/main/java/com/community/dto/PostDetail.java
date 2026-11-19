package com.community.dto;

import com.community.auth.SessionUser;
import com.community.domain.Board;
import com.community.domain.Post;

import java.time.LocalDateTime;

/**
 * 게시글 상세 응답 형식 (상세 보기, 수정 화면, 작성/수정 결과에서 사용).
 * 본문 전체와 조회수, 작성/수정 시각을 내려준다.
 * mine: 내가 쓴 글(수정 가능) / canDelete: 내 글이거나 관리자(삭제 가능) — 프론트의 버튼 표시 기준이다.
 */
public record PostDetail(Long id, Board board, String title, String content, Long authorId, String authorName,
                         int viewCount, LocalDateTime createdAt, LocalDateTime updatedAt,
                         boolean mine, boolean canDelete) {
    public static PostDetail of(Post p, SessionUser user) {
        boolean mine = p.getAuthorId().equals(user.userId());
        return new PostDetail(p.getId(), p.getBoard(), p.getTitle(), p.getContent(), p.getAuthorId(),
                p.getAuthorName(), p.getViewCount(), p.getCreatedAt(), p.getUpdatedAt(),
                mine, mine || user.isAdmin());
    }
}
