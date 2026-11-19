package com.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * 일정 등록/수정 요청 본문 {"title", "description", "dates": ["yyyy-MM-dd", ...]}.
 * 제목은 필수(100자 이내), 설명은 선택(2000자 이내), 날짜는 1개 이상 366개 이하여야 한다.
 * 위반하면 400 과 아래 메시지가 응답된다.
 */
public record EventRequest(
        @NotBlank(message = "일정 제목을 입력하세요.") @Size(max = 100, message = "제목은 100자 이내로 입력하세요.") String title,
        @Size(max = 2000, message = "설명은 2000자 이내로 입력하세요.") String description,
        @NotEmpty(message = "날짜를 1개 이상 선택하세요.") @Size(max = 366, message = "날짜는 최대 366개까지 선택할 수 있습니다.") List<LocalDate> dates) {
}
