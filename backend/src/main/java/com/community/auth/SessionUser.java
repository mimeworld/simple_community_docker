package com.community.auth;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

//로그인한 사용자 정보를 담는 객체 (record).
// SessionInterceptor 가 Redis에서 받아온 JSON을 SessionUser 타입으로 역직렬화해 request에 넣고 컨트롤러/서비스는 이를 받아 작성자 확인(userId)과 관리자 확인(isAdmin)에 사용한다.
@JsonIgnoreProperties(ignoreUnknown = true)
public record SessionUser( // FastAPI 인증 서비스가 로그인 시 Redis에 JSON으로 저장해 둔 세션 내용을 자바 객체로 옮겨 담는다.
        @JsonProperty("user_id") Long userId,
        String username,
        String nickname,
        String role) {

    @JsonIgnore
    public boolean isAdmin() {
        return "ADMIN".equals(role); // 관리자 여부를 확인한다.
    }
}
