package com.community.controller;

import com.community.auth.SessionInterceptor;
import com.community.auth.SessionUser;
import com.community.common.PageResponse;
import com.community.domain.Board;
import com.community.dto.PostDetail;
import com.community.dto.PostRequest;
import com.community.dto.PostSummary;
import com.community.service.PostService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

//게시글 API 컨트롤러
@RestController
@RequestMapping("/api/posts") // 
public class PostController {

    private final PostService postService;

    public PostController(PostService postService) {
        this.postService = postService;
    }

    @GetMapping // 게시판별 목록 조회 (기본값은 0페이지, 10개)
    public PageResponse<PostSummary> list(@RequestParam Board board,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "10") int size) {
        return postService.list(board, page, size);
    }

    @GetMapping("/{id}") // 상세 조회 API
    public PostDetail get(@PathVariable Long id,
                          @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        return postService.get(id, user);
    }

    @GetMapping("/{id}/edit") // 수정 화면 API
    public PostDetail getForEdit(@PathVariable Long id,
                                 @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        return postService.getForEdit(id, user);
    }

    @PostMapping // 글 작성 API
    @ResponseStatus(HttpStatus.CREATED)
    public PostDetail create(@Valid @RequestBody PostRequest req,
                             @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        return postService.create(req, user);
    }

    @PutMapping("/{id}") // 글 수정 API
    public PostDetail update(@PathVariable Long id, @Valid @RequestBody PostRequest req,
                             @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        return postService.update(id, req, user);
    }

    @DeleteMapping("/{id}") // 글 삭제 API
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id,
                       @RequestAttribute(SessionInterceptor.ATTR) SessionUser user) {
        postService.delete(id, user);
    }
}
