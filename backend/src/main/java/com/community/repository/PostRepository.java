package com.community.repository;

import com.community.domain.Board;
import com.community.domain.Post;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// 게시글 DB 접근 인터페이스 (Spring Data JPA 사용)
public interface PostRepository extends JpaRepository<Post, Long> {

    Page<Post> findByBoard(Board board, Pageable pageable); //  게시판별로 페이징 조회

    @Modifying(clearAutomatically = true)
    @Query("update Post p set p.viewCount = p.viewCount + 1 where p.id = :id")
    void increaseViewCount(@Param("id") Long id); // 조회수 증가 쿼리로, 동시에 여러 명이 봐도 값이 충돌하지 않고 이후 실행 후 영속성 컨텍스트를 비워 조회에서 증가된 값을 읽게 한다.
}
