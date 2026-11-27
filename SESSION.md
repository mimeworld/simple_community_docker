# 세션 발급 · 서버 간 이동 · Redis 저장/삭제 흐름

기준 코드: `auth/app.py`(발급/삭제), `backend/.../auth/SessionInterceptor.java`(조회), `proxy/default.conf`(라우팅)

## 1. 구성 요소와 역할

| 구성 요소 | 세션에서 하는 일 |
|---|---|
| 브라우저 | `SESSION_ID` 쿠키만 보관 (사용자 정보는 들고 있지 않음) |
| community-proxy (nginx) | `/auth/` → auth, `/api/` → back 3대(라운드로빈). 쿠키는 그대로 통과시킴 |
| community-auth (FastAPI) | **세션을 만들고(login), 연장하고(me), 수정하고(닉네임), 지운다(logout/비밀번호 변경)** |
| community-back-1~3 (Spring) | 쿠키로 Redis 를 **조회만** 한다. 만들거나 지우거나 만료를 연장하지 않는다 |
| community-redis | 세션의 유일한 저장소. 모든 서버가 같은 Redis 를 본다 |

## 2. Redis 에 저장되는 것과 쿠키

| 대상 | 키 / 이름 | 값 | 수명 |
|---|---|---|---|
| 세션 | `session:{SESSION_ID}` (String) | `{"user_id","username","nickname","role"}` JSON | TTL 7일 (`SESSION_TTL_SECONDS`) |
| 사용자별 세션 목록 | `user_sessions:{user_id}` (Set) | 그 사용자의 SESSION_ID 들 | 세션과 같은 TTL. 비밀번호 변경 시 일괄 삭제용 |
| 쿠키 | `SESSION_ID` | `secrets.token_urlsafe(32)` (추측 불가한 랜덤 문자열) | max-age 7일, `HttpOnly`, `SameSite=Lax`, `Path=/` |

- 쿠키에는 랜덤 ID 만 있고 실제 사용자 정보는 Redis 에만 있다. `HttpOnly` 라 JS(`document.cookie`)로 읽을 수 없다.
- 쿠키 이름과 키 prefix 는 auth 와 Spring 이 같은 값을 써야 한다 (`SESSION_COOKIE`, `SESSION_PREFIX`).

## 3. 로그인: 세션 발급

```
브라우저 ──POST /auth/login {username,password}──▶ proxy ──▶ community-auth
  1) MySQL users 조회 + bcrypt 검증 (실패 시 401, 세션 만들지 않음)
  2) sid = token_urlsafe(32)
  3) Redis  SETEX session:{sid} 7일 {user_id,username,nickname,role}
  4) Redis  SADD  user_sessions:{user_id} sid   +  EXPIRE 7일
  5) 응답 Set-Cookie: SESSION_ID=sid; HttpOnly; SameSite=Lax; Path=/; Max-Age=7일
브라우저 ◀──200 {사용자 정보}── (이후 모든 요청에 쿠키가 자동으로 붙음)
```

## 4. 로그인 이후: 서버를 옮겨 다니는 요청

세션이 서버 메모리가 아니라 Redis 에 있으므로 요청이 어느 서버로 가도 같은 로그인 상태가 유지된다 (sticky session 불필요).

```
GET /api/posts ──▶ proxy ──라운드로빈──▶ community-back-1 ─┐
GET /api/posts ──▶ proxy ──라운드로빈──▶ community-back-2 ─┼─ Redis GET session:{쿠키 sid}
GET /api/posts ──▶ proxy ──라운드로빈──▶ community-back-3 ─┘   있음 → 사용자 정보로 처리
                                                              없음/파싱 실패 → 401
```

| 요청 | 처리 서버 | Redis 동작 |
|---|---|---|
| `/api/**` (게시글·댓글·일정) | back_1~3 중 하나 (매번 다를 수 있음) | `GET session:{sid}` 만 수행 |
| `/auth/me` | community-auth | `GET` 후 `EXPIRE session:{sid}`, `EXPIRE user_sessions:{uid}` (슬라이딩 만료 7일 재연장) |
| `/auth/**` 그 외 | community-auth | 아래 5절 |

- 만료 연장은 auth 의 `/auth/me` 만 한다. 프론트는 페이지를 열 때마다 `requireLogin()` 으로 `/auth/me` 를 부르므로, 7일 안에 한 번이라도 페이지를 열면 계속 유지된다.
- 처리한 back 서버는 응답 헤더 `X-Upstream` 으로 확인할 수 있다.
- 한 back 이 죽어도 nginx 가 다음 서버로 재시도하고(`proxy_next_upstream`), 세션은 Redis 에 있으므로 로그인은 풀리지 않는다.

## 5. 세션이 바뀌거나 지워지는 경우

| 사건 | 처리 서버 | Redis | 쿠키 |
|---|---|---|---|
| **닉네임 변경** `PUT /auth/me` | auth | MySQL 갱신 후 `SETEX session:{sid}` 로 값 덮어씀 (back 이 새 닉네임으로 글 작성) | 변화 없음 |
| **로그아웃** `POST /auth/logout` | auth | `DEL session:{sid}`, `SREM user_sessions:{uid} sid` | `Set-Cookie` 로 삭제 (`delete_cookie`) |
| **비밀번호 변경** `PUT /auth/password` | auth | 이 사용자의 **모든 세션** `DEL` + `user_sessions:{uid}` `DEL` → 모든 기기 로그아웃 | 현재 쿠키 삭제, 다시 로그인 필요 |
| **7일 미사용 만료** | Redis (자동) | `session:{sid}` TTL 만료로 사라짐 | 브라우저가 max-age 로 삭제. 이후 요청은 401 |
| **Redis 컨테이너 삭제 후 재생성** (`docker rm -f`, `deploy.sh` 재배포 등) | - | 볼륨을 붙이지 않아 데이터가 컨테이너와 함께 사라지므로 **모든 세션 소멸** (Redis 기본 RDB 스냅샷은 컨테이너 안에만 저장됨) | 쿠키는 남지만 Redis 에 없어 401 → 전원 재로그인 |
| **Redis 컨테이너 단순 재시작** (`docker restart`) | - | 기본 설정(RDB 스냅샷)이 컨테이너 안에 남아 있어 세션이 유지될 수 있음 (마지막 스냅샷 이후 변경분은 유실 가능) | 변화 없음 |

401 이 오면 프론트 `common.js` 의 `ajaxError` 핸들러가 로그인 페이지로 이동시킨다.

## 6. 참고 / 한계

- `user_sessions:{uid}` 는 세션 키가 TTL 로 먼저 만료돼도 sid 가 목록에 남을 수 있다. 목록 자체의 TTL(7일)과 비밀번호 변경 시 삭제로 정리된다. 인증 판단은 항상 `session:{sid}` 로만 한다.
- 로그아웃은 현재 기기의 세션만 지운다. 다른 기기 세션은 유지된다.
- Spring 은 세션을 읽기만 하므로, 세션 정책(만료 시간 등)을 바꿀 때는 auth 만 수정하면 된다.

## 7. 직접 확인하기

```bash
docker exec community-redis redis-cli --scan --pattern 'session:*'      # 발급된 세션
docker exec community-redis redis-cli --scan --pattern 'user_sessions:*'
docker exec community-redis redis-cli TTL session:<sid>                 # 남은 초
docker exec community-redis redis-cli GET session:<sid>                 # 사용자 JSON
```
로그인 → 위 명령으로 키 생성 확인 → 로그아웃 → 키 삭제 확인 순으로 따라 해 보면 흐름을 볼 수 있다.
