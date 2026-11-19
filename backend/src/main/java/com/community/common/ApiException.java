package com.community.common;

import org.springframework.http.HttpStatus;

// 커스텀 예외(Exception) 클래스
public class ApiException extends RuntimeException {
    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    // HTTP 상태 조회
    public HttpStatus getStatus() {
        return status;
    }

    // 존재하지 않음
    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, message);
    }

    // 접근 권한 없음
    public static ApiException forbidden(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, message);
    }

    //잘못된 요청
    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }
}
