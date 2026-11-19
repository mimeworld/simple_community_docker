package com.community.service;

import com.community.auth.SessionUser;
import com.community.common.ApiException;
import com.community.domain.Comment;
import com.community.dto.CommentRequest;
import com.community.dto.CommentResponse;
import com.community.repository.CommentRepository;
import com.community.repository.PostRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CommentService {

    private final CommentRepository commentRepository;
    private final PostRepository postRepository;

    public CommentService(CommentRepository commentRepository, PostRepository postRepository) {
        this.commentRepository = commentRepository;
        this.postRepository = postRepository;
    }

    // 댓글 조회 로직
    @Transactional(readOnly = true)
    public List<CommentResponse> list(Long postId, SessionUser user) {
        checkPost(postId);
        return commentRepository.findByPostIdOrderByIdAsc(postId).stream() // ID 순으로 오름차순 정렬
                .map(c -> CommentResponse.of(c, user)).toList(); //조회된 각 엔티티(c)와 현재 요청자(user) 정보를 조합하여 리스트로 반환한다.
    }

    // 댓글 생성 로직
    @Transactional
    public CommentResponse create(Long postId, CommentRequest req, SessionUser user) {
        checkPost(postId);
        Comment saved = commentRepository.save(new Comment(postId, req.content().trim(), user.userId(), user.nickname()));
        //게시글 ID, 내용, 사용자 ID, 닉네임을 댓글 엔티티에 넘긴다.
        //내용 앞뒤 공백을 제거하고, 작성자 id/닉네임은 로그인 세션 값으로 저장한다.
        return CommentResponse.of(saved, user); //저장된 댓글 엔티티(saved)와 현재 요청자(user) 정보를 조합하여 최종 응답 DTO를 반환한다.
    }

    //댓글 삭제 로직
    @Transactional
    public void delete(Long commentId, SessionUser user) {
        Comment c = commentRepository.findById(commentId)
                .orElseThrow(() -> ApiException.notFound("존재하지 않는 댓글입니다.")); // 해당 ID의 댓글이 없으면 에러를 띄운다.
        if (!c.getAuthorId().equals(user.userId()) && !user.isAdmin()) {
            throw ApiException.forbidden("본인이 작성한 댓글만 삭제할 수 있습니다."); // 작성자 본인 또는 관리자만 삭제가 가능하다.
        }
        commentRepository.delete(c);
    }

    // 게시글 존재 여부 확인 메서드
    private void checkPost(Long postId) {
        if (!postRepository.existsById(postId)) {
            throw ApiException.notFound("존재하지 않는 게시글입니다.");
        }
    }
}
