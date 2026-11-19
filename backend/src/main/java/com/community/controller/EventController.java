package com.community.controller;

import com.community.auth.SessionInterceptor;
import com.community.auth.SessionUser;
import com.community.dto.EventRequest;
import com.community.dto.EventResponse;
import com.community.service.EventService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

//일정(캘린더) API 컨트롤러.

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping //기간 내 모든 회원의 일정 조회 API
    public List<EventResponse> list(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                    @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        return eventService.list(from, to, user);
    }

    @PostMapping // 일정 등록 API
    @ResponseStatus(HttpStatus.CREATED)
    public EventResponse create(@Valid @RequestBody EventRequest req,
                                @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        return eventService.create(req, user);
    }

    @PutMapping("/{id}") // 일정 수정 API
    public EventResponse update(@PathVariable Long id, @Valid @RequestBody EventRequest req,
                                @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        return eventService.update(id, req, user);
    }

    @DeleteMapping("/{id}") // 일정 삭제 API
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id,
                       @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        eventService.delete(id, user);
    }
}
