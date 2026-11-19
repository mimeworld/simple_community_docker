package com.community.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * 게시글 엔티티 (DB 테이블 posts).
 *
 * <p>역할: 게시판 종류(board), 제목, 내용, 작성자(id·닉네임), 조회수, 작성/수정 시각을 저장한다.
 * 작성자 정보는 users 테이블과 조인하지 않고 id 와 닉네임을 글에 직접 복사해 둔다
 * (닉네임이 바뀌면 인증 서비스가 author_name 을 함께 갱신한다).
 *
 * <p>동작: id 는 DB 자동 증가, createdAt/updatedAt 은 Hibernate 가 자동으로 채운다.
 * 수정은 update() 로 제목·내용만 바꾼다. 테이블 생성은 하지 않으며(ddl-auto: none) mysql/init.sql 이 만든다.
 */
@Entity
@Table(name = "posts")
public class Post {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Board board;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false)
    private Long authorId;

    @Column(nullable = false, length = 30)
    private String authorName;

    @Column(nullable = false)
    private int viewCount;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;

    protected Post() {
    }

    public Post(Board board, String title, String content, Long authorId, String authorName) {
        this.board = board;
        this.title = title;
        this.content = content;
        this.authorId = authorId;
        this.authorName = authorName;
    }

    public void update(String title, String content) {
        this.title = title;
        this.content = content;
    }

    public Long getId() { return id; }
    public Board getBoard() { return board; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public Long getAuthorId() { return authorId; }
    public String getAuthorName() { return authorName; }
    public int getViewCount() { return viewCount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
