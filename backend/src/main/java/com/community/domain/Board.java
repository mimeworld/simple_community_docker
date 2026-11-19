package com.community.domain;

/**
 * 게시판 종류: FREE(자유게시판), QUESTION(질문게시판), NOTICE(공지사항).
 * 글의 board 컬럼에 문자열로 저장되며, 요청 파라미터(?board=NOTICE)로도 그대로 쓰인다.
 * NOTICE 에는 관리자만 글을 쓸 수 있다(PostService 에서 검사).
 */
public enum Board {
    FREE, QUESTION, NOTICE
}
