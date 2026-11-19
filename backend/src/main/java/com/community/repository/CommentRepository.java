package com.community.repository;

import com.community.domain.Comment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

//댓글 DB 접근 인터페이스 (Spring Data JPA 사용)
public interface CommentRepository extends JpaRepository<Comment, Long> {

    List<Comment> findByPostIdOrderByIdAsc(Long postId); // 한 게시글의 댓글을 ID 순으로 조회한다.

    // 게시글별 댓글 수 조회
    @Query("select c.postId, count(c) from Comment c where c.postId in :postIds group by c.postId")
    List<Object[]> countByPostIds(@Param("postIds") Collection<Long> postIds); // 여러 게시글의 댓글 수를 한 번에 센다.
}
