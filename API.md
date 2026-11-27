# Community API 명세서

분석 기준: `auth/app.py`, `backend/.../controller/*`, `frontend/*.html`, `proxy/default.conf`, `docker-commands.txt`

## 1. 구성 요약

| 컨테이너 | 기술 | 포트 | 역할 |
|---|---|---|---|
| community-front | Apache httpd | 80 | 정적 HTML/JS/CSS 서빙 |
| community-auth (로그인) | FastAPI | 8000 | 회원가입/로그인/로그아웃/내 정보/비밀번호 변경. Redis 세션 생성 |
| community-back-1~3 (백엔드) | Spring Boot | 8080 | 게시글/댓글/일정. Redis 세션을 읽어 인증 |
| community-mysql / community-redis | - | 3306 / 6379 | 내부 전용 (외부 노출 없음) |

- 인증 방식: 로그인 시 FastAPI가 `SESSION_ID` 쿠키(HttpOnly, SameSite=Lax, path=/, 7일)를 발급하고 Redis에 `session:{id}` 저장. Spring은 같은 Redis를 조회(`SessionInterceptor`)하므로 sticky session 불필요. 발급·이동·삭제 흐름 전체는 **[SESSION.md](SESSION.md)** 참고.
- Spring의 `/api/**`는 전부 세션 인터셉터 적용 → 미로그인 시 `401 {"message":"로그인이 필요합니다."}`. (공개 엔드포인트 없음)
- 공통 오류 응답: `{"message": "..."}`
- 프런트는 `AUTH_BASE=''`, `API_BASE=''` (같은 origin 상대경로) 사용 → 프록시 라우팅이 전제.

## 2. 라우팅 분류 요약 (nginx 설정용)

| 경로 패턴 | 대상 컨테이너 | 비고 |
|---|---|---|
| `/auth/**` | **로그인(auth, FastAPI :8000)** | `/api/` 와 겹치지 않는 별도 prefix |
| `/api/posts/**`, `/api/comments/**`, `/api/events/**` | **백엔드(Spring :8080 ×3)** | 현재 설정은 `/api/` 전체를 backend로 보냄 |
| `/` 및 `/*.html`, `/js/**`, `/css/**` | **프론트엔드(Apache :80)** | 그 외 전부 |

## 3. 로그인 컨테이너 (FastAPI) API

### 3.1 POST `/auth/register` — 회원가입
- 인증: 불필요
- Body: `{ "username": string, "password": string, "nickname": string }`
  - username: `[A-Za-z0-9_]` 4~20자 / password: 6~50자 / nickname: 2~20자(trim)
- 201: `{ "message": "회원가입이 완료되었습니다." }`
- 400: 형식 오류(검증 메시지) / 409: 이미 사용 중인 아이디

### 3.2 POST `/auth/login` — 로그인
- 인증: 불필요
- Body: `{ "username": string, "password": string }`
- 200: `{ "user_id": number, "username": string, "nickname": string, "role": "USER"|"ADMIN" }` + `Set-Cookie: SESSION_ID=...`
- 401: 아이디 또는 비밀번호 불일치

### 3.3 POST `/auth/logout` — 로그아웃
- 인증: 불필요(쿠키 있으면 Redis 세션 삭제)
- 200: `{ "message": "로그아웃 되었습니다." }` + 쿠키 삭제

### 3.4 GET `/auth/me` — 내 정보 / 로그인 확인
- 인증: 필요(쿠키). 호출 시 세션 TTL 연장
- 200: `{ user_id, username, nickname, role }` / 401: 로그인 필요

### 3.5 PUT `/auth/me` — 닉네임 수정
- 인증: 필요
- Body: `{ "nickname": string }` (2~20자)
- 200: 갱신된 세션 객체. posts/comments/events의 `author_name`도 일괄 변경
- 400 / 401

### 3.6 PUT `/auth/password` — 비밀번호 변경
- 인증: 필요
- Body: `{ "current_password": string, "new_password": string }` (새 비밀번호 6~50자)
- 200: `{ "message": "비밀번호가 변경되었습니다. 다시 로그인해 주세요." }` (이 사용자의 모든 세션 삭제 + 쿠키 삭제)
- 400: 현재 비밀번호 불일치/형식 오류 / 401

### 3.7 GET `/auth/health` — 헬스체크
- 인증: 불필요 / 200: `{ "status": "ok" }`

## 4. 백엔드 컨테이너 (Spring Boot) API

모든 엔드포인트 인증 필요(401 공통). 게시판 enum `Board`: `FREE`, `QUESTION`, `NOTICE`.

### 4.1 게시글 `PostController` (`/api/posts`)

| 메서드 | 경로 | 설명 | 성공 |
|---|---|---|---|
| GET | `/api/posts?board={Board}&page=0&size=10` | 게시글 목록(페이징). `board` 필수 | 200 `PageResponse<PostSummary>` |
| GET | `/api/posts/{id}` | 상세 조회(조회수 +1) | 200 `PostDetail` |
| GET | `/api/posts/{id}/edit` | 수정 화면용 조회(조회수 증가 없음). 서버는 작성자 검사를 하지 않으며, 본인 글 여부는 응답의 `mine` 으로 프론트가 판단 | 200 `PostDetail` |
| POST | `/api/posts` | 작성. `NOTICE`는 관리자만 | 201 `PostDetail` |
| PUT | `/api/posts/{id}` | 수정(본인만, board는 무시) | 200 `PostDetail` |
| DELETE | `/api/posts/{id}` | 삭제(본인 또는 관리자) | 204 |

- 요청 `PostRequest`: `{ board?: Board, title: string(≤200, 필수), content: string(≤20000, 필수) }`
- 오류: 400(검증/게시판 미선택), 403(권한 없음), 404(존재하지 않는 게시글)
- `PageResponse`: `{ content[], page, size, totalElements, totalPages }`
- `PostSummary`: `{ id, board, title, authorName, viewCount, commentCount, createdAt }`
- `PostDetail`: `{ id, board, title, content, authorId, authorName, viewCount, createdAt, updatedAt, mine, canDelete }`

### 4.2 댓글 `CommentController` (`/api`)

| 메서드 | 경로 | 설명 | 성공 |
|---|---|---|---|
| GET | `/api/posts/{postId}/comments` | 댓글 목록 | 200 `CommentResponse[]` |
| POST | `/api/posts/{postId}/comments` | 댓글 작성 | 201 `CommentResponse` |
| DELETE | `/api/comments/{id}` | 댓글 삭제(본인/관리자) | 204 |

- 요청 `CommentRequest`: `{ content: string(필수, ≤1000) }`
- `CommentResponse`: `{ id, postId, content, authorId, authorName, createdAt, canDelete }`
- 오류: 400 / 403 / 404(존재하지 않는 게시글·댓글)

### 4.3 일정 `EventController` (`/api/events`)

| 메서드 | 경로 | 설명 | 성공 |
|---|---|---|---|
| GET | `/api/events?from=YYYY-MM-DD&to=YYYY-MM-DD` | 기간 내 전체 회원 일정 조회 | 200 `EventResponse[]` |
| POST | `/api/events` | 일정 등록 | 201 `EventResponse` |
| PUT | `/api/events/{id}` | 일정 수정(본인만) | 200 `EventResponse` |
| DELETE | `/api/events/{id}` | 일정 삭제(본인 또는 관리자) | 204 |

- 요청 `EventRequest`: `{ title: string(필수, ≤100), description?: string(≤2000), dates: "YYYY-MM-DD"[] (1~366개) }`
- `EventResponse`: `{ id, title, description, dates[], authorId, authorName, createdAt, mine, canDelete }`
- 오류: 400(기간 오류/검증), 403, 404(존재하지 않는 일정)

## 5. 프론트엔드 컨테이너 (Apache) — 정적 페이지

API는 아니지만 `/` 라우팅 대상. 각 페이지가 호출하는 API는 공통 `requireLogin()`으로 `GET /auth/me`를 선행 호출.

| 경로 | 설명 |
|---|---|
| `/` , `/index.html` | 메인 |
| `/login.html` | 로그인/회원가입 (auth API 호출) |
| `/board.html?board=` | 게시판 목록 |
| `/post.html?id=` | 게시글 상세/댓글 |
| `/write.html` | 글 작성/수정 |
| `/calendar.html` | 일정 |
| `/profile.html` | 내 정보(닉네임/비밀번호) |
| `/css/style.css`, `/js/common.js`, `/js/config.js` | 정적 리소스 |

## 6. 전체 API 한눈에 보기

| # | Method | Path | 컨테이너 | 인증 |
|---|---|---|---|---|
| 1 | POST | `/auth/register` | 로그인 | X |
| 2 | POST | `/auth/login` | 로그인 | X |
| 3 | POST | `/auth/logout` | 로그인 | X |
| 4 | GET | `/auth/me` | 로그인 | O |
| 5 | PUT | `/auth/me` | 로그인 | O |
| 6 | PUT | `/auth/password` | 로그인 | O |
| 7 | GET | `/auth/health` | 로그인 | X |
| 8 | GET | `/api/posts` | 백엔드 | O |
| 9 | GET | `/api/posts/{id}` | 백엔드 | O |
| 10 | GET | `/api/posts/{id}/edit` | 백엔드 | O |
| 11 | POST | `/api/posts` | 백엔드 | O |
| 12 | PUT | `/api/posts/{id}` | 백엔드 | O |
| 13 | DELETE | `/api/posts/{id}` | 백엔드 | O |
| 14 | GET | `/api/posts/{postId}/comments` | 백엔드 | O |
| 15 | POST | `/api/posts/{postId}/comments` | 백엔드 | O |
| 16 | DELETE | `/api/comments/{id}` | 백엔드 | O |
| 17 | GET | `/api/events` | 백엔드 | O |
| 18 | POST | `/api/events` | 백엔드 | O |
| 19 | PUT | `/api/events/{id}` | 백엔드 | O |
| 20 | DELETE | `/api/events/{id}` | 백엔드 | O |
| - | GET | `/`, `/*.html`, `/js/**`, `/css/**` | 프론트엔드 | - |

## 7. nginx 설정 시 참고 사항

- `/auth/` 는 `/api/` 와 겹치지 않는 별도 `location` 으로 login(auth) 컨테이너에 직접 연결합니다(`default.conf`).
- 백엔드는 헬스체크 엔드포인트가 없음(`/api/**`가 전부 세션 인터셉터 적용 → 401). 헬스체크는 auth의 `/auth/health`만 가능.
- 모든 요청이 proxy 한 곳(같은 origin)을 거치므로 CORS 설정은 두지 않음(auth/Spring 모두 제거).
- `client_max_body_size 5m`, `X-Forwarded-*` 헤더 전달은 기존 설정 유지 권장.
- 쿠키 `SESSION_ID`는 path=/ 이므로 프론트/백엔드/로그인이 같은 도메인(origin)이어야 함.
- 서비스 간 포트: frontend 80, auth 8000, backend 8080.
