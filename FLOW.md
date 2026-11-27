# 동작 흐름 정리 (조회 · 생성 · 수정 · 삭제)

기준 코드: `frontend/*.html`, `frontend/js/common.js`, `proxy/default.conf`, `backend/.../controller·service·repository·dto`, `auth/app.py`, `mysql/init.sql`
(소스 주석과 실제 코드를 대조해 작성함. 로그인/세션 상세는 [SESSION.md](SESSION.md), 엔드포인트 명세는 [API.md](API.md) 참고)

## 1. 모든 요청이 지나가는 공통 경로

```
브라우저(HTML + jQuery)
   │  api(method, url, data)  →  $.ajax (JSON, 쿠키 SESSION_ID 자동 첨부)
   ▼
proxy (nginx :80)
   ├─ /auth/ → community-auth (FastAPI :8000)          ← 로그인·세션 담당
   ├─ /api/  → backend_pool (Spring :8080 × 3, 라운드로빈 / 장애 서버는 건너뜀)
   └─ /      → community-front (Apache, 정적 파일)
   ▼
Spring 백엔드 (/api/**)
   1) SessionInterceptor   쿠키 SESSION_ID → Redis "session:{id}" 조회
                           · 없음/파싱 실패 → 401 {"message":"로그인이 필요합니다."} 로 중단
                           · 있음 → SessionUser(userId, username, nickname, role) 를 request 에 저장
   2) Controller           경로 매핑, @Valid 로 요청 본문 검증, @RequestAttribute 로 SessionUser 수신
   3) Service              업무 규칙(존재 확인·권한·게시판 규칙), @Transactional
   4) Repository(JPA)      MySQL 조회/저장/삭제
   5) DTO                  Entity → 응답 JSON (mine / canDelete 같은 "내가 할 수 있는가" 값 포함)
   ※ 어느 단계에서든 예외 발생 → GlobalExceptionHandler 가 {"message": "..."} 로 통일해 응답
```

- 프론트는 응답의 `message` 만 읽어 화면/alert 에 표시한다 (`errMsg(xhr)`).
- 401 이 오면 `common.js` 의 `ajaxError` 핸들러가 로그인 페이지로 이동시킨다.
- 작성자 정보(`author_id`, `author_name`)는 요청 본문이 아니라 **로그인 세션 값**으로 서버가 채운다 (클라이언트가 조작할 수 없음).

### 오류 응답 규칙

| 상황 | 상태 코드 | 발생 위치 |
|---|---|---|
| 로그인 안 됨 / 세션 만료 | 401 | SessionInterceptor |
| 입력값 검증 실패(@Valid) | 400 (DTO 에 적은 메시지) | GlobalExceptionHandler |
| JSON 형식 오류, 파라미터 타입 불일치(예: 잘못된 board 값, 날짜 형식) | 400 "요청 형식이 올바르지 않습니다." | GlobalExceptionHandler |
| 업무 규칙 위반 (`ApiException`) | 400 / 403 / 404 | Service |
| 그 밖의 예외 | 500 "서버 오류가 발생했습니다." | GlobalExceptionHandler |

## 2. 페이지 접속 시 공통 동작 (`requireLogin`)

모든 화면(`board`, `post`, `write`, `calendar`, `profile`)은 열릴 때 같은 순서로 시작한다.

```
1. body 는 hidden-until-auth 상태(화면 숨김)
2. GET /auth/me  (auth 서비스)
     · 실패(401) → login.html 로 이동
     · 성공 → App.user 저장 + 세션 TTL 7일 연장(슬라이딩 만료) + 상단 헤더 렌더링 + 화면 표시
3. 각 페이지의 콜백 실행 → 아래 3~5절의 데이터 조회 시작
```

`index.html` 은 `/auth/me` 성공 시 `board.html?board=NOTICE`, 실패 시 로그인 화면으로 보낸다.

## 3. 게시글 (Post)

### 3-1. 목록 조회 — `board.html`
```
GET /api/posts?board=FREE&page=0&size=10
  Controller  board(필수, enum), page(기본 0), size(기본 10)
  Service     size 를 1~50 으로 제한, page 는 0 미만이면 0
              id 내림차순(최신글 먼저)으로 해당 게시판 글을 페이징 조회
              현재 페이지 글들의 댓글 수를 한 번의 쿼리(countByPostIds)로 가져와 합침 (N+1 방지)
  응답        PageResponse<PostSummary>
              { content[{id, board, title, authorName, viewCount, commentCount, createdAt}],
                page, size, totalElements, totalPages }
프론트      표 렌더링(번호 = totalElements - page*size - 인덱스), 페이지 버튼 클릭 시 load(page) 재호출
            NOTICE 게시판은 관리자가 아니면 [글쓰기] 버튼을 숨김
```

### 3-2. 상세 조회 + 댓글 — `post.html?id=`
```
1) GET /api/posts/{id}
     Service  존재 확인(없으면 404) → 조회수 +1 (DB update 쿼리) → 글 조회 → PostDetail
     응답     본문, 조회수 + mine(내 글) / canDelete(내 글 또는 관리자)
     프론트   mine 이면 [수정], canDelete 이면 [삭제] 버튼 표시
2) GET /api/posts/{id}/comments            ← 1) 성공 후 호출
     Service  글 존재 확인(404) → 댓글을 id 오름차순(오래된 순)으로 반환
     응답     CommentResponse[] (각 댓글에 canDelete)
```
조회수는 상세 조회(`GET /api/posts/{id}`)를 호출할 때마다 증가한다. 수정 화면 조회(`/edit`)는 증가시키지 않는다.

### 3-3. 생성 — `write.html` → `POST /api/posts`
```
1. 화면: 게시판 select 구성 (NOTICE 는 관리자에게만 보임), 제목·내용 입력
2. POST /api/posts  { board, title, content }
3. Controller  @Valid: title 필수·200자 이하, content 필수·20000자 이하
4. Service     board 가 null → 400 "게시판을 선택하세요."
               board 가 NOTICE 이고 관리자 아님 → 403
               제목 trim 후 저장 (작성자 id/닉네임 = 세션 값)
5. 응답 201 PostDetail → 프론트가 post.html?id={새 id} 로 이동
```

### 3-4. 수정 — `write.html?id=` → `PUT /api/posts/{id}`
```
1. GET /api/posts/{id}/edit      수정 화면용 조회(조회수 증가 없음)
     · 서버는 "내 글인지" 검사하지 않고 PostDetail 만 돌려준다.
     · 프론트가 p.mine 이 false 면 alert 후 뒤로 가기로 막는다. (게시글은 모두가 읽을 수 있으므로 정보 노출은 없음)
     · 게시판 select 는 해당 글의 게시판 하나로 고정 + disabled
2. PUT /api/posts/{id}  { board(무시됨), title, content }
3. Service     글 없음 → 404 / 작성자 본인이 아니면 → 403 (관리자도 수정 불가)
               제목·내용만 변경, flush 후 PostDetail 반환 (updatedAt 자동 갱신)
4. 프론트      post.html?id= 로 이동
```

### 3-5. 삭제 — `DELETE /api/posts/{id}`
```
1. 프론트: confirm("이 글을 삭제할까요?") → DELETE
2. Service  글 없음 → 404 / 작성자 본인도 관리자도 아니면 → 403 / 통과 시 삭제
3. DB       comments.post_id 외래키가 ON DELETE CASCADE → 그 글의 댓글도 함께 삭제됨
4. 응답 204 → board.html?board={글의 게시판} 으로 이동
```

## 4. 댓글 (Comment) — 별도 화면 없이 `post.html` 안에서 동작

| 동작 | 요청 | 서버 처리 | 프론트 후속 |
|---|---|---|---|
| 목록 | `GET /api/posts/{postId}/comments` | 글 존재 확인(404) → id 오름차순 | 개수·목록 렌더링 |
| 작성 | `POST /api/posts/{postId}/comments` `{content}` | `@Valid`(필수·1000자 이하) → 글 존재 확인(404) → trim 후 저장, 작성자=세션 → **201** | 입력창 비우고 목록 다시 조회 |
| 삭제 | `DELETE /api/comments/{id}` | 댓글 없음 404 / **작성자 본인 또는 관리자**만 가능(403) → **204** | confirm 후 목록 다시 조회 |
| 수정 | (없음) | 댓글 수정 기능은 제공하지 않음 | - |

## 5. 일정 (Event) — `calendar.html`

일정 1건은 **여러 날짜**를 가질 수 있다 (`events` + `event_dates` 테이블). 모든 회원의 일정이 한 달력에 함께 보인다.

### 5-1. 조회
```
화면 진입 / 이전달·다음달·오늘 / 날짜 클릭(다른 달) 시 loadMonth()
  프론트  달력은 항상 42칸(6주). 시작 = 이번 달 1일이 속한 주의 일요일, 끝 = 시작 + 41일
  GET /api/events?from=YYYY-MM-DD&to=YYYY-MM-DD
  Service  from > to 이거나 기간이 400일 초과 → 400 "조회 기간이 올바르지 않습니다."
           기간 안에 날짜가 하루라도 걸리는 일정을 id 순으로 조회(distinct)
  응답     EventResponse[] { id, title, description, dates[](오름차순), authorName, mine, canDelete }
  프론트  날짜 칸마다 해당 날짜 일정 최대 2개 표시(+N개 더), 칸 선택 시 오른쪽에 그날의 일정 목록
```

### 5-2. 생성
```
[+ 일정 추가] → 폼: 제목, 설명(선택), 날짜 범위(시작일~종료일)를 "추가"하면 날짜 칩으로 쌓임(중복 제외)
POST /api/events { title, description, dates[] }
  @Valid   title 필수·100자 이하 / description 2000자 이하 / dates 1~366개
  Service  제목 trim, 설명이 공백이면 null, 날짜는 중복 제거·정렬(TreeSet) 후 저장, 작성자=세션
  응답 201 → 프론트: 폼 닫고 loadMonth() 로 달력 갱신
```

### 5-3. 수정
```
오른쪽 목록의 [수정](mine 인 일정에만 보임) → 기존 값으로 폼 채움
PUT /api/events/{id} { title, description, dates[] }
  Service  일정 없음 404 / 작성자 본인이 아니면 403 (관리자도 수정 불가)
           제목·설명 갱신 + 날짜 목록을 비우고 새 날짜들로 교체, flush
  → 프론트: 폼 닫고 loadMonth()
```

### 5-4. 삭제
```
[삭제](canDelete 인 일정에만 보임) → confirm("선택된 모든 날짜에서 삭제됩니다")
DELETE /api/events/{id}
  Service  일정 없음 404 / 작성자 본인 또는 관리자만 가능(403) → 삭제 (날짜 행도 함께 삭제: FK ON DELETE CASCADE)
  응답 204 → 프론트: loadMonth()
```

## 6. 권한 한눈에 보기

| 대상 | 조회 | 작성 | 수정 | 삭제 |
|---|---|---|---|---|
| 게시글 | 로그인 회원 전체 | 로그인 회원 (**NOTICE 는 관리자만**) | **작성자 본인만** | 작성자 본인 또는 관리자 |
| 댓글 | 로그인 회원 전체 | 로그인 회원 | (기능 없음) | 작성자 본인 또는 관리자 |
| 일정 | 로그인 회원 전체 | 로그인 회원 | **작성자 본인만** | 작성자 본인 또는 관리자 |

"수정"은 관리자 예외가 없고, "삭제"에만 관리자 예외가 있다. 응답의 `mine` / `canDelete` 는 프론트가 버튼을 보일지 정하는 용도일 뿐이고, 실제 권한 검사는 항상 서버(Service)에서 다시 한다.

## 7. 회원/세션 관련 동작 요약 (`/auth/**`, FastAPI)

| 동작 | 요청 | 핵심 처리 |
|---|---|---|
| 회원가입 | `POST /auth/register` | 아이디(영문/숫자/_ 4~20자)·비밀번호(6~50자)·닉네임(2~20자) 검증 → 중복 아이디 409 → bcrypt 해시 저장 |
| 로그인 | `POST /auth/login` | DB 조회 + bcrypt 검증 → 랜덤 `sid` 생성 → Redis `session:{sid}`(7일) 저장 → `SESSION_ID` 쿠키(HttpOnly) 발급 |
| 내 정보/연장 | `GET /auth/me` | 세션 확인 후 TTL 7일 재연장 |
| 닉네임 변경 | `PUT /auth/me` | users 갱신 + **posts / comments / events 의 `author_name` 일괄 갱신** + Redis 세션의 닉네임 덮어쓰기 |
| 비밀번호 변경 | `PUT /auth/password` | 현재 비밀번호 검증 → 해시 교체 → 이 사용자의 **모든 세션 삭제**(전 기기 로그아웃) + 쿠키 삭제 |
| 로그아웃 | `POST /auth/logout` | 현재 세션만 Redis 에서 삭제 + 쿠키 삭제 |

Spring 백엔드는 Redis 세션을 **읽기만** 한다. 만료 연장·삭제는 auth 서비스만 한다.

## 8. 데이터 구조 (`mysql/init.sql`)

```
users(id, username UNIQUE, password_hash, nickname, role[USER|ADMIN])
posts(id, board[FREE|QUESTION|NOTICE], title, content, author_id, author_name, view_count, created_at, updated_at)
comments(id, post_id → posts.id [CASCADE], content, author_id, author_name, created_at)
events(id, title, description, author_id, author_name, created_at)
event_dates(event_id → events.id [CASCADE], event_date)   PK(event_id, event_date)
```
- 글/댓글/일정은 작성자의 `id` 와 `닉네임`을 **직접 복사해서** 저장한다(조인 없이 표시). 닉네임이 바뀌면 auth 서비스가 `author_name` 을 일괄 수정한다.
- 테이블은 Spring 이 만들지 않는다(`ddl-auto: none`). 최초 기동 시 `init.sql` 이 만든다. 관리자 계정은 `init.sql` 이 아니라 auth 컨테이너가 시작할 때 `ADMIN_USERNAME`/`ADMIN_PASSWORD` 환경변수로 생성한다(이미 있으면 그대로 둠).
