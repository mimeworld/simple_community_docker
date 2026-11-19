package com.community.dto;

import com.community.domain.Board;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 글 작성/수정 요청 본문 {"board", "title", "content"}.
 * board 는 작성 시에만 사용(수정 시 무시). 제목은 필수(200자 이내), 내용은 필수(20000자 이내)이며
 * 위반하면 400 과 아래 메시지가 응답된다.
 */
public record PostRequest(
        Board board,
        @NotBlank(message = "제목을 입력하세요.") @Size(max = 200, message = "제목은 200자 이내로 입력하세요.") String title,
        @NotBlank(message = "내용을 입력하세요.") @Size(max = 20000, message = "내용이 너무 깁니다.") String content) {
}
