package com.community.service;

import com.community.auth.SessionUser;
import com.community.common.ApiException;
import com.community.domain.Event;
import com.community.dto.EventRequest;
import com.community.dto.EventResponse;
import com.community.repository.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

@Service
public class EventService {

    private final EventRepository eventRepository;

    public EventService(EventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    // 일정 조회 로직
    @Transactional(readOnly = true) //읽기 전용 트랜잭션으로 실행한다.
    public List<EventResponse> list(LocalDate from, LocalDate to, SessionUser user) { // 조회 시작일(from), 종료일(to), 그리고 현재 로그인한 사용자 정보(user)를 매개변수로 받는다.
        if (from.isAfter(to) || ChronoUnit.DAYS.between(from, to) > 400) {
            throw ApiException.badRequest("조회 기간이 올바르지 않습니다."); // 시작일와 종료일 사이가 400일이 넘어가면 DB의 부하를 막기위해 조회가 안되도록 설정했다.
        }
        return eventRepository.findInRange(from, to).stream().map(e -> EventResponse.of(e, user)).toList(); //조회된 각 엔티티(e)와 현재 요청자(user) 정보를 조합하여 리스트로 반환한다.
    }

    // 일정 생성 로직
    @Transactional
    public EventResponse create(EventRequest req, SessionUser user) { //클라이언트가 보낸 일정 생성 요청 데이터(req)와 현재 인증된 세션 사용자 정보(user)를 매개변수로 받는다.
        Event saved = eventRepository.save(new Event(req.title().trim(), clean(req.description()), 
                user.userId(), user.nickname(), uniqueDates(req))); //제목, 설명, 사용자 ID, 닉네임, 날짜 목록을 일정 엔티티에 넘긴다.
                //내용 앞뒤 공백을 제거하고, 작성자 id/닉네임은 로그인 세션 값으로 저장한다.
        return EventResponse.of(saved, user); //저장된 일정 엔티티(saved)와 현재 요청자(user) 정보를 조합하여 최종 응답 DTO를 반환한다.
    }

    //일정 수정 로직
    @Transactional
    public EventResponse update(Long id, EventRequest req, SessionUser user) {
        Event e = find(id); // id로 일정을 찾는다.
        if (!e.getAuthorId().equals(user.userId())) {
            throw ApiException.forbidden("본인이 작성한 일정만 수정할 수 있습니다."); // 작성자 본인만 수정이 가능하다.
        }
        e.update(req.title().trim(), clean(req.description()), uniqueDates(req));
        eventRepository.flush(); // 리포지토리에 저장된 내용을 DB에 즉시 전송하여 실행한다.
        return EventResponse.of(e, user); //일정 엔티티(e)와 현재 요청자(user) 정보를 조합하여 최종 응답 DTO를 반환한다.
    }

    // 일정 삭제 로직
    @Transactional
    public void delete(Long id, SessionUser user) {
        Event e = find(id); // id로 일정을 찾는다.
        if (!e.getAuthorId().equals(user.userId()) && !user.isAdmin()) {
            throw ApiException.forbidden("본인이 작성한 일정만 삭제할 수 있습니다."); // 작성자 본인 또는 관리자만 삭제가 가능하다.
        }
        eventRepository.delete(e); //해당 일정을 삭제한다.
    }

    // 일정 조회 메서드
    private Event find(Long id) {
        return eventRepository.findById(id).orElseThrow(() -> ApiException.notFound("존재하지 않는 일정입니다."));
    }
    // 날짜 중복 제거 및 정렬 메서드
    private Set<LocalDate> uniqueDates(EventRequest req) {
        return new TreeSet<>(req.dates());
    }
    // 공백 제거 메서드
    private String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim(); //공백이면 null을 반환
    }
}
