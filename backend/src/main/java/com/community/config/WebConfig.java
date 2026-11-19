package com.community.config;

import com.community.auth.SessionInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

//Spring MVC 설정
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final SessionInterceptor sessionInterceptor;

    public WebConfig(SessionInterceptor sessionInterceptor) {
        this.sessionInterceptor = sessionInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(sessionInterceptor).addPathPatterns("/api/**"); // SessionInterceptor를 "/api/**" 경로에만 적용하도록 등록
        //api 로 시작하는 모든 요청은 컨트롤러에 도달하기 전에 로그인 검사를 거친다. 로그인/회원가입은 인증 서비스에서 진행함으로 SessionInterceptor의 대상이 아니다.
    }
}
