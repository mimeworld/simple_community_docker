package com.community.controller;

import com.community.auth.SessionInterceptor;
import com.community.auth.SessionUser;
import com.community.dto.CommentRequest;
import com.community.dto.CommentResponse;
import com.community.service.CommentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

//댓글 API 컨트롤러
@RestController
@RequestMapping("/api")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @GetMapping("/posts/{postId}/comments") // 게시글의 댓글 목록 조회 API (ID 순서(오래된 순))
    public List<CommentResponse> list(@PathVariable Long postId,
                                      @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        return commentService.list(postId, user);
    }

    @PostMapping("/posts/{postId}/comments") // 댓글 작성 API
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse create(@PathVariable Long postId, @Valid @RequestBody CommentRequest req,
                                  @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        return commentService.create(postId, req, user);
    }

    @DeleteMapping("/comments/{id}") // 댓글 삭제 API
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id,
                       @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        commentService.delete(id, user);
    }
}
