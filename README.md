# Community

게시판(공지/자유/질문) + 댓글 + 회원 일정 공유 커뮤니티.

| 구성 | 기술 |
|---|---|
| 프론트엔드 | 순수 HTML / jQuery / CSS (`frontend/`) – Apache httpd 가 서빙 |
| 게시판·댓글·일정 API | Spring Boot 3 (Controller / Service / Repository / DTO) (`backend/`) |
| 로그인·회원가입·내 정보 | FastAPI + uvicorn (`auth/`) |
| 세션 | Redis (`session:{SESSION_ID}`) |
| DB | MySQL 8 (`mysql/init.sql`) |
| 진입점 | nginx 리버스프록시 (`nginx/default.conf`) |

## 컨테이너로 실행 (nginx 단일 진입점)
```
브라우저 ─▶ community-proxy(:80) ─┬ /auth/ ─▶ community-auth (FastAPI)
                                  ├ /api/      ─▶ backend_pool: community-back-1~3 (Spring Boot)
                                  └ /          ─▶ community-front (Apache, HTML)
                                  community-mysql / community-redis (community-net 내부망)
```
파트별 Dockerfile, `docker run` 개별 실행 명령, 로드밸런싱 확인 방법은 **[DOCKER.md](DOCKER.md)**, API 목록은 **[API.md](API.md)**, 세션 발급/삭제 흐름은 **[SESSION.md](SESSION.md)**, 실행은 `./deploy.sh`(이미지 빌드+run), 개발용 바인딩은 `./deploy-dev.sh`, 삭제는 `./undeploy.sh`.

접속: **http://localhost** (VM이면 `http://<VM IP>`). 외부에 공개되는 포트는 proxy 80 하나뿐입니다.

- 코드·설정을 수정하면 해당 이미지를 다시 build 하고 컨테이너를 재생성해야 합니다. (프론트는 `-v "$PWD/frontend":/usr/local/apache2/htdocs:ro` 로 띄우면 새로고침만으로 반영)
- 백엔드는 3대(`community-back-1`~`3`)가 nginx `upstream backend_pool` 로 라운드로빈됩니다. 세션이 Redis 라 인스턴스가 바뀌어도 로그인이 유지됩니다.
- `mysql/init.sql` 은 DB 볼륨(`community-mysql-data`)이 비어있을 때만 실행됩니다. 스키마를 바꿨다면 컨테이너를 지우고 `docker volume rm community-mysql-data`.
- 관리자 계정은 이미지/`init.sql` 에 들어 있지 않습니다. `community-auth` 실행 시 `ADMIN_USERNAME` / `ADMIN_PASSWORD` 환경변수를 주면 시작할 때 생성합니다(이미 있으면 변경하지 않음). `./deploy-dev.sh` 는 개발용 기본값 `admin` / `admin1234` 를 사용하며, 실서비스는 `./deploy.sh` 에 환경변수로 직접 넘기세요.
- DB 패스워드(`MYSQL_ROOT_PASSWORD`, `DB_PASSWORD`)는 코드에 기본값이 없어 환경변수로 반드시 넘겨야 합니다.
- 다른 회원을 관리자로 지정 (공지사항은 ADMIN 만 작성 가능):
  ```bash
  docker exec -it community-mysql sh -c 'mysql -ucommunity -p"$MYSQL_PASSWORD" community -e "UPDATE users SET role='"'"'ADMIN'"'"' WHERE username='"'"'내아이디'"'"';"'
  ```
  모든 회원이 공지를 쓰게 하려면 `PostService.create` 의 NOTICE 체크와 프론트 `board.html`/`write.html` 의 NOTICE 분기를 제거하세요.

## 동작 구조
- 로그인: 브라우저 → FastAPI `/auth/login` → Redis 에 세션 저장 + `SESSION_ID` 쿠키 발급
- 게시판/일정 API: 브라우저 → Spring (`/api/**`) → `SessionInterceptor` 가 쿠키로 Redis 조회 → 없으면 401 → 프론트가 로그인 화면으로 이동
- 권한: 글/일정 수정은 작성자만, 삭제는 작성자 또는 ADMIN. 댓글 삭제는 작성자 또는 ADMIN.
- 내 정보: 닉네임 변경(기존 글/댓글/일정 작성자명도 변경), 비밀번호 변경

## API 요약
Spring
| Method | URL | 설명 |
|---|---|---|
| GET | `/api/posts?board=FREE&page=0&size=10` | 글 목록 |
| GET/POST | `/api/posts`, `/api/posts/{id}` | 상세(조회수+1) / 작성 |
| PUT/DELETE | `/api/posts/{id}` | 수정 / 삭제 |
| GET/POST | `/api/posts/{id}/comments` | 댓글 목록 / 작성 |
| DELETE | `/api/comments/{id}` | 댓글 삭제 |
| GET | `/api/events?from=YYYY-MM-DD&to=YYYY-MM-DD` | 기간 내 일정 |
| POST/PUT/DELETE | `/api/events`, `/api/events/{id}` | 일정 작성(여러 날짜) / 수정 / 삭제 |

FastAPI: `POST /auth/register`, `POST /auth/login`, `POST /auth/logout`, `GET/PUT /auth/me`, `PUT /auth/password`
