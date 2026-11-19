package com.community.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * 일정 엔티티 (DB 테이블 events).
 *
 * <p>역할: 일정 제목, 설명(선택), 작성자(id·닉네임), 생성 시각을 저장한다.
 * 하나의 일정이 여러 날짜를 가질 수 있어서 날짜는 별도 테이블(event_dates)에 한 줄씩 저장한다(@ElementCollection).
 *
 * <p>동작: update() 는 제목·설명을 바꾸고 날짜 목록을 비운 뒤 새 날짜들로 다시 채운다.
 * @BatchSize 는 여러 일정의 날짜를 한꺼번에 불러와 쿼리 수를 줄이기 위한 설정이다.
 */
@Entity
@Table(name = "events")
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(length = 2000)
    private String description;

    @Column(nullable = false)
    private Long authorId;

    @Column(nullable = false, length = 30)
    private String authorName;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    /** 여러 날짜 선택 가능 (event_dates 테이블) */
    @ElementCollection
    @CollectionTable(name = "event_dates", joinColumns = @JoinColumn(name = "event_id"))
    @Column(name = "event_date", nullable = false)
    @BatchSize(size = 50)
    private Set<LocalDate> dates = new HashSet<>();

    protected Event() {
    }

    public Event(String title, String description, Long authorId, String authorName, Collection<LocalDate> dates) {
        this.title = title;
        this.description = description;
        this.authorId = authorId;
        this.authorName = authorName;
        this.dates.addAll(dates);
    }

    public void update(String title, String description, Collection<LocalDate> dates) {
        this.title = title;
        this.description = description;
        this.dates.clear();
        this.dates.addAll(dates);
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Long getAuthorId() { return authorId; }
    public String getAuthorName() { return authorName; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public Set<LocalDate> getDates() { return dates; }
}
