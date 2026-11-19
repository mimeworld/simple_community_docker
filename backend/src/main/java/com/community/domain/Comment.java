package com.community.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * 댓글 엔티티 (DB 테이블 comments).
 *
 * <p>역할: 어느 게시글의 댓글인지(postId), 내용, 작성자(id·닉네임), 작성 시각을 저장한다.
 * Post 와 객체 연관관계 없이 postId 값만 들고 있는 단순한 구조이다.
 *
 * <p>동작: id 는 DB 자동 증가, createdAt 은 생성 시 자동 기록되며 수정 기능은 없다(작성/삭제만 가능).
 */
@Entity
@Table(name = "comments")
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long postId;

    @Column(nullable = false, length = 1000)
    private String content;

    @Column(nullable = false)
    private Long authorId;

    @Column(nullable = false, length = 30)
    private String authorName;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    protected Comment() {
    }

    public Comment(Long postId, String content, Long authorId, String authorName) {
        this.postId = postId;
        this.content = content;
        this.authorId = authorId;
        this.authorName = authorName;
    }

    public Long getId() { return id; }
    public Long getPostId() { return postId; }
    public String getContent() { return content; }
    public Long getAuthorId() { return authorId; }
    public String getAuthorName() { return authorName; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
