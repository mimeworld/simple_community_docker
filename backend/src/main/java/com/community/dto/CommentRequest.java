package com.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 댓글 작성 요청 본문 {"content": "..."}.
 * 비어 있거나 공백뿐이면 안 되고 1000자 이내여야 한다. 위반하면 400 과 아래 메시지가 응답된다.
 */
public record CommentRequest(
        @NotBlank(message = "댓글 내용을 입력하세요.") @Size(max = 1000, message = "댓글은 1000자 이내로 입력하세요.") String content) {
}
