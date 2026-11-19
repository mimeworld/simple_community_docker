package com.community;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 커뮤니티 백엔드(Spring Boot)의 시작점.
 *
 * <p>역할: 게시글/댓글/일정 REST API(/api/**)를 제공한다. 회원가입·로그인은 여기서 하지 않고
 * 별도의 FastAPI 인증 서비스(auth/app.py)가 담당한다.
 *
 * <p>동작: main()이 Spring 컨테이너를 띄우면 @SpringBootApplication 이 이 패키지(com.community) 아래의
 * 컨트롤러/서비스/리포지토리/설정 클래스를 자동으로 찾아 등록한다. 포트와 DB·Redis 접속 정보는 application.yml 에서 읽는다.
 */
@SpringBootApplication
public class CommunityApplication {
    public static void main(String[] args) {
        SpringApplication.run(CommunityApplication.class, args);
    }
}
