package com.community.dto;

import com.community.domain.Board;
import com.community.domain.Post;

import java.time.LocalDateTime;

/**
 * 게시글 목록 한 줄 응답 형식.
 * 목록에서는 본문을 빼고 제목, 작성자, 조회수, 댓글 수, 작성 시각만 내려준다(PostService 가 댓글 수를 계산해 넣는다).
 */
public record PostSummary(Long id, Board board, String title, String authorName,
                          int viewCount, long commentCount, LocalDateTime createdAt) {
    public static PostSummary of(Post p, long commentCount) {
        return new PostSummary(p.getId(), p.getBoard(), p.getTitle(), p.getAuthorName(),
                p.getViewCount(), commentCount, p.getCreatedAt());
    }
}
