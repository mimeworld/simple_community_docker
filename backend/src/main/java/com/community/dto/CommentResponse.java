package com.community.dto;

import com.community.auth.SessionUser;
import com.community.domain.Comment;

import java.time.LocalDateTime;

/**
 * 댓글 응답 형식.
 * Comment 엔티티를 화면에 내려줄 값으로 변환한다. canDelete 는 "내가 쓴 댓글이거나 관리자인가"로,
 * 프론트가 삭제 버튼을 보여줄지 판단하는 데 쓴다.
 */
public record CommentResponse(Long id, Long postId, String content, Long authorId, String authorName,
                              LocalDateTime createdAt, boolean canDelete) {
    public static CommentResponse of(Comment c, SessionUser user) {
        return new CommentResponse(c.getId(), c.getPostId(), c.getContent(), c.getAuthorId(), c.getAuthorName(),
                c.getCreatedAt(), c.getAuthorId().equals(user.userId()) || user.isAdmin());
    }
}
