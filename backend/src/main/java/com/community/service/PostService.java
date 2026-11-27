package com.community.service;

import com.community.auth.SessionUser;
import com.community.common.ApiException;
import com.community.common.PageResponse;
import com.community.domain.Board;
import com.community.domain.Post;
import com.community.dto.PostDetail;
import com.community.dto.PostRequest;
import com.community.dto.PostSummary;
import com.community.repository.CommentRepository;
import com.community.repository.PostRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PostService {

    private final PostRepository postRepository;
    private final CommentRepository commentRepository;

    public PostService(PostRepository postRepository, CommentRepository commentRepository) {
        this.postRepository = postRepository;
        this.commentRepository = commentRepository;
    }

    //게시글 목록 로직
    @Transactional(readOnly = true)
    public PageResponse<PostSummary> list(Board board, int page, int size) { // 게시판 종류(board), 페이지 번호(page), 페이지당 게시글 수(size)를 받아 커스텀 페이징 응답 객체(PageResponse)로 감싼 게시글 요약 목록(PostSummary)을 반환한다.
        int safeSize = Math.min(Math.max(size, 1), 50); // 목록은 최대 50개 까지 제한
        Page<Post> result = postRepository.findByBoard(board,
                PageRequest.of(Math.max(page, 0), safeSize, Sort.by(Sort.Direction.DESC, "id"))); // id 기준으로 내림차순으로 정렬

        Map<Long, Long> counts = new HashMap<>();
        List<Long> ids = result.getContent().stream().map(Post::getId).toList(); // 게시글마다 댓글 수를 따로 조회하는 N+1 문제를 방지하기 위해 리스트 전체를 넘겨 쿼리 한 번으로 댓글 수를 일괄 조회한다.
        if (!ids.isEmpty()) { // 조회된 게시글이 0건이 아니면 실행한다.
            for (Object[] row : commentRepository.countByPostIds(ids)) {
                counts.put((Long) row[0], (Long) row[1]);
            }
        }
        return PageResponse.of(result, p -> PostSummary.of(p, counts.getOrDefault(p.getId(), 0L))); // 페이징 메타데이터(result)는 유지하면서 내부 엔티티(p)만 PostSummary DTO로 변환하며, 해당 게시글의 댓글 수를 표시하되 댓글이 하나도 없다면 기본값 0L을 출력한다.
    }

    //상세 조회 로직
    @Transactional
    public PostDetail get(Long id, SessionUser user) {
        if (!postRepository.existsById(id)) {
            throw ApiException.notFound("존재하지 않는 게시글입니다."); // 없는 게시글 ID를 입력하면 에러 메세지를 띄운다.
        }
        postRepository.increaseViewCount(id); // 조회수 1 증가
        return PostDetail.of(find(id), user); // 게시글 엔티티를 DB에서 조회 후 현재 세션의 사용자 정보와 조합하여 PostDetail DTO로 반환한다.
    }

    //수정 화면용 조회 로직
    @Transactional(readOnly = true)
    public PostDetail getForEdit(Long id, SessionUser user) {
        return PostDetail.of(find(id), user); // 게시글 엔티티를 DB에서 조회 후 현재 세션의 사용자 정보와 조합하여 PostDetail DTO로 반환한다.
    }

    //게시글 생성 로직
    @Transactional
    public PostDetail create(PostRequest req, SessionUser user) { //클라이언트가 보낸 게시글 생성 요청 데이터(req)와 현재 인증된 세션 사용자 정보(user)를 매개변수로 받는다.
        if (req.board() == null) {
            throw ApiException.badRequest("게시판을 선택하세요."); // 게시판 지정이 안되면 에러 메세지를 띄운다.
        }
        if (req.board() == Board.NOTICE && !user.isAdmin()) {
            throw ApiException.forbidden("공지사항은 관리자만 작성할 수 있습니다."); // 공지사항 게시판은 관리자 권한만이 작성이 가능하다.
        }
        Post saved = postRepository.save(new Post(req.board(), req.title().trim(), req.content(),
                user.userId(), user.nickname())); // 게시판, 제목, 내용, 사용자 ID, 닉네임을 게시글 엔티티에 넘긴다.
        return PostDetail.of(saved, user); // 저장된 게시글 엔티티(saved)와 현재 요청자(user) 정보를 조합하여 최종 응답 DTO를 반환한다.
    }

    //게시글 수정 로직
    @Transactional
    public PostDetail update(Long id, PostRequest req, SessionUser user) {
        Post post = find(id);
        if (!post.getAuthorId().equals(user.userId())) {
            throw ApiException.forbidden("본인이 작성한 글만 수정할 수 있습니다."); // 작성자 본인만 수정이 가능하다.
        }
        post.update(req.title().trim(), req.content());
        postRepository.flush(); // 리포지토리에 저장된 내용을 DB에 즉시 전송하여 실행한다.
        return PostDetail.of(post, user); //게시글 엔티티(e)와 현재 요청자(user) 정보를 조합하여 최종 응답 DTO를 반환한다.
    }

    // 게시글 삭제 로직
    @Transactional
    public void delete(Long id, SessionUser user) {
        Post post = find(id);
        if (!post.getAuthorId().equals(user.userId()) && !user.isAdmin()) {
            throw ApiException.forbidden("본인이 작성한 글만 삭제할 수 있습니다."); // 작성자 본인 또는 관리자만 삭제가 가능하다.
        }
        postRepository.delete(post); //해당 게시글을 삭제한다.
    }

    //게시글 조회 메서드
    private Post find(Long id) {
        return postRepository.findById(id).orElseThrow(() -> ApiException.notFound("존재하지 않는 게시글입니다."));
    }
}
