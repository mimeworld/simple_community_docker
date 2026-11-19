package com.community.repository;

import com.community.domain.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

// 일정 DB 접근 인터페이스 (Spring Data JPA 사용)
public interface EventRepository extends JpaRepository<Event, Long> {

    @Query("select distinct e from Event e join e.dates d where d between :from and :to order by e.id") // 날짜별로 행이 나누어지기 때문에 distinct 로 중복을 없애고 id 순으로 정렬한다.
    List<Event> findInRange(@Param("from") LocalDate from, @Param("to") LocalDate to); // 일정의 날짜들(event_dates) 중 하나라도 시작일과 종료일 사이에 존재한다면 그 일정을 가져온다.
}
