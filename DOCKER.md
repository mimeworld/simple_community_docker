# 컨테이너 실행 가이드

## 구성

```
브라우저 ─▶ community_proxy (nginx :80) ─┬ /auth/ ─▶ community_auth      (Flask :8000)
                                         ├ /api/      ─▶ backend_pool
                                         │               ├ community_back_1 (Spring :8080)
                                         │               ├ community_back_2
                                         │               └ community_back_3
                                         └ /          ─▶ community_front  (Apache :80)
            community_mysql (:3306) / community_redis (:6379)   ※ 외부 비공개
```

| 파트 | Dockerfile | 이미지 | 컨테이너 |
|---|---|---|---|
| DB | `mysql/Dockerfile` | `community_mysql` | `community_mysql` |
| 세션 저장소 | `redis/Dockerfile` | `community_redis` | `community_redis` |
| 인증 서버 | `auth-service/Dockerfile` | `community_auth` | `community_auth` |
| 백엔드 | `backend/Dockerfile` | `community_back` | `community_back_1` ~ `3` |
| 프론트엔드 | `frontend/Dockerfile` | `community_front` | `community_front` |
| 리버스프록시 | `nginx/Dockerfile` | `community_proxy` | `community_proxy` |

- 모든 컨테이너는 `community_net` 네트워크에 붙고, **컨테이너 이름으로 서로를 찾습니다** (Docker 내장 DNS).
- 외부에 공개되는 포트는 `community_proxy` 의 80 하나뿐입니다.
- 백엔드 3대는 nginx `upstream backend_pool` (`nginx/default.conf`) 로 라운드로빈 분배됩니다.
  세션이 Redis 에 있으므로 요청이 어느 백엔드로 가도 로그인이 유지됩니다.
- DB 는 `community_mysql_data` 볼륨에 저장되고, 볼륨이 비어 있는 최초 기동 때만 `mysql/init.sql` 이 실행되어
  스키마와 관리자 계정 **admin / admin1234** 가 만들어집니다.

아래 `docker run` 명령을 순서대로 실행하세요. (docker compose 는 사용하지 않습니다.)

---

## A. docker run 으로 하나씩 실행

프로젝트 루트(이 파일이 있는 폴더)에서 실행합니다.

### 1. 네트워크 / 볼륨 생성 (최초 1회)
```bash
docker network create community_net
docker volume create community_mysql_data
```

### 2. 이미지 빌드
```bash
docker build -t community_mysql    ./mysql
docker build -t community_redis    ./redis
docker build -t community_auth     ./auth
docker build -t community_back  ./backend
docker build -t community_front ./frontend
docker build -t community_proxy    ./proxy
```

### 3. 컨테이너 실행 (순서대로)

**DB (MySQL)**
```bash
docker run -d --name community_mysql --network community_net \
  -e MYSQL_ROOT_PASSWORD=root \
  -e MYSQL_DATABASE=community \
  -e MYSQL_USER=community \
  -e MYSQL_PASSWORD=community \
  -v community_mysql_data:/var/lib/mysql \
  --restart unless-stopped \
  community_mysql
```

**Redis**
```bash
docker run -d --name community_redis --network community_net \
  --restart unless-stopped \
  community_redis
```

MySQL 이 준비될 때까지 대기 (최초 기동은 초기화 때문에 20~40초 걸림):
```bash
until [ "$(docker inspect -f '{{.State.Health.Status}}' community_mysql)" = "healthy" ]; do sleep 2; done; echo "mysql ready"
```

**인증 서버 (Flask)**
```bash
docker run -d --name community_auth --network community_net \
  -e DB_HOST=community_mysql -e DB_USER=community -e DB_PASSWORD=community -e DB_NAME=community \
  -e REDIS_HOST=community_redis \
  --restart unless-stopped \
  community_auth
```

**백엔드 (Spring Boot) × 3 → backend_pool**
```bash
for i in 1 2 3; do
  docker run -d --name community_back_$i --network community_net \
    -e DB_HOST=community_mysql -e DB_USER=community -e DB_PASSWORD=community -e DB_NAME=community \
    -e REDIS_HOST=community_redis \
    --restart unless-stopped \
    community_back
done
```

**프론트엔드 (Apache)**
```bash
docker run -d --name community_front --network community_net \
  --restart unless-stopped \
  community_front
```
> 개발 중 HTML 수정을 바로 반영하려면 `-v "$PWD/frontend":/usr/local/apache2/htdocs:ro` 를 추가하세요.

**리버스프록시 (nginx)** — 반드시 마지막에 실행 (시작할 때 upstream 컨테이너 이름을 찾기 때문)
```bash
docker run -d --name community_proxy --network community_net \
  -p 80:80 \
  --restart unless-stopped \
  community_proxy
```
> 호스트 80 포트가 사용 중이면 `-p 8081:80` 처럼 바꾸세요.

접속: **http://localhost** (VM 이면 `http://<VM IP>`)

> Spring Boot 는 기동에 약 40초 걸립니다. 그 전에 `/api/` 를 호출하면 502 가 납니다.
> 확인: `docker logs community_back_1 2>&1 | grep 'Started CommunityApplication'`

### 4. 상태 확인 / 로그
```bash
docker ps --filter network=community_net
docker logs -f community_back_1
docker logs -f community_proxy
```

### 5. 종료 / 삭제
```bash
# 컨테이너 삭제 (데이터는 볼륨에 남음)
docker rm -f community_proxy community_front community_back_1 community_back_2 community_back_3 \
             community_auth community_redis community_mysql

# DB 까지 초기화하려면 (다음 기동 시 init.sql 재실행 → admin 계정 재생성)
docker volume rm community_mysql_data

# 네트워크 삭제
docker network rm community_net
```

### 6. 코드 수정 후 한 파트만 재배포
```bash
# 예) 백엔드: 이미지 다시 빌드 후 1대씩 교체 → 나머지 2대가 요청을 받으므로 무중단
docker build -t community_back ./backend
for i in 1 2 3; do
  docker rm -f community_back_$i
  docker run -d --name community_back_$i --network community_net \
    -e DB_HOST=community_mysql -e DB_USER=community -e DB_PASSWORD=community -e DB_NAME=community \
    -e REDIS_HOST=community_redis --restart unless-stopped community_back
  # 기동 완료(약 40초)까지 대기 후 다음 대 교체
  until docker logs community_back_$i 2>&1 | grep -q 'Started CommunityApplication'; do sleep 2; done
done

# 예) nginx 설정 수정
docker build -t community_proxy ./proxy
docker rm -f community_proxy
docker run -d --name community_proxy --network community_net -p 80:80 --restart unless-stopped community_proxy
```

---

## 로드밸런싱 확인

`/api/` 응답에는 처리한 백엔드 주소가 `X-Upstream` 헤더로 붙습니다.

```bash
# 로그인 후 쿠키 저장
curl -s -c /tmp/cj -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin1234"}' http://localhost/auth/login

# 6번 호출 → 3대의 IP 가 번갈아 나옴
for i in $(seq 6); do
  curl -s -o /dev/null -D - -b /tmp/cj "http://localhost/api/posts?board=FREE" | grep -i x-upstream
done

# 컨테이너 IP 확인
docker inspect -f '{{.Name}} {{(index .NetworkSettings.Networks "community_net").IPAddress}}' \
  community_back_1 community_back_2 community_back_3
```

장애 테스트: `docker stop community_back_2` 후 다시 호출하면 나머지 2대로만 분배됩니다
(`docker start community_back_2` 로 복구).

---

## DB 백업 / 복원 (다른 컴퓨터로 데이터 옮기기)

### 내보내기 (원본 PC, mysql 컨테이너가 떠 있는 상태)
```bash
docker exec community_mysql sh -c 'mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 --single-transaction --routines --databases community > /tmp/community.sql'
docker cp community_mysql:/tmp/community.sql ./community.sql
```
(`>` 리다이렉션을 컨테이너 안에서 하고 `docker cp` 로 꺼내면 PowerShell 의 인코딩 문제를 피할 수 있습니다.)

### 복원 방법 1 (권장): 컨테이너를 띄운 뒤 넣기
새 PC 에서 이미지 로드 → mysql 컨테이너 run → healthy 가 된 후:
```bash
docker cp ./community.sql community_mysql:/tmp/community.sql
docker exec community_mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 < /tmp/community.sql'
```
볼륨에 데이터가 이미 있어도 동작합니다(덤프에 `DROP TABLE IF EXISTS` 포함 → 덮어씀).

### 복원 방법 2: 최초 run 때 자동 복원
볼륨이 비어 있는 최초 기동에만 동작합니다. 덤프를 initdb 폴더에 마운트하면 이미지의 `init.sql` 다음에 실행됩니다.
```bash
docker run -d --name community_mysql --network community_net   -e MYSQL_ROOT_PASSWORD=root -e MYSQL_DATABASE=community -e MYSQL_USER=community -e MYSQL_PASSWORD=community   -v community_mysql_data:/var/lib/mysql   -v "$PWD/community.sql":/docker-entrypoint-initdb.d/zz_restore.sql:ro   --restart unless-stopped community_mysql
```
- 파일명이 `init.sql` 보다 뒤(알파벳순)여야 합니다(`zz_`).
- 볼륨이 이미 있으면 실행되지 않으니 이때는 방법 1 을 쓰세요.

### 주의
- Redis 세션은 DB 에 없으므로 복원 후 모두 다시 로그인해야 합니다.
- 덤프에는 비밀번호 해시와 회원 정보가 들어 있으니 외부에 공개하지 마세요.
