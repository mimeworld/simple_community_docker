package com.community.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

//로그인 확인 인터셉터로, 컨트롤러가 실행되기 전에 먼저 로그인 여부를 확인한다.
// SessionInterceptor 가 Redis에서 받아온 JSON을 SessionUser 타입으로 역직렬화해 request에 넣고 컨트롤러/서비스는 이를 받아 작성자 확인(userId)과 관리자 확인(isAdmin)에 사용한다.

    /*
    Redis 세션 확인 동작 순서:
    1. 요청 쿠키에서 SESSION_ID 값을 꺼낸다.
    2. Redis 에서 "session:{SESSION_ID}" 키를 조회한다.
    3. 값이 있으면 SessionUser 로 변환해 request 속성(sessionUser)에 담고 컨트롤러로 통과시킨다.
    4. 값이 없다면 401 에러를 띄운다.
    */

@Component
public class SessionInterceptor implements HandlerInterceptor {

    public static final String ATTR = "sessionUser";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final String cookieName;
    private final String prefix;

    public SessionInterceptor(StringRedisTemplate redis,
                              ObjectMapper objectMapper,
                              @Value("${app.session.cookie-name}") String cookieName,
                              @Value("${app.session.prefix}") String prefix) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.cookieName = cookieName;
        this.prefix = prefix;
    }

    // 접근 통제 메서드
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        SessionUser user = findUser(request);
        if (user == null) { // 쿠키가 없거나, 세션이 만료되어 유효한 사용자 정보를 찾지 못한 경우
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json;charset=UTF-8");
            response.getOutputStream().write("{\"message\":\"로그인이 필요합니다.\"}".getBytes(StandardCharsets.UTF_8));
            return false;
        }
        request.setAttribute(ATTR, user);
        return true;
    }

    //세션 조회 및 확인 메서드
    private SessionUser findUser(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies(); // 브라우저가 HTTP 요청 헤더에 담아 보낸 모든 쿠키 배열을 가져온다.
        if (cookies == null) {
            return null; // 쿠키가 없다면 Null을 반환한다.
        }
        for (Cookie c : cookies) {
            if (cookieName.equals(c.getName())) {
                String json = redis.opsForValue().get(prefix + c.getValue()); //Redis에서 쿠키의 키값에 해당하는 세션이 존재하는지 조회한다.
                if (json == null) {
                    return null; // Redis 내에 조회된 값이 없다면(세션이 없다면) Null을 반환한다.
                }
                try {
                    return objectMapper.readValue(json, SessionUser.class); // Redis에서 꺼낸 JSON 문자열을 SessionUser 인스턴스로 역직렬화하여 반환힌다.
                } catch (Exception e) {
                    return null; // 역직렬화 중 에러 발생시 Null 반환
                }
            }
        }
        return null;
    }
}
