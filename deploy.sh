#!/usr/bin/env bash
# 이미지 빌드 + 컨테이너 실행만 수행 (이미 같은 이름의 컨테이너가 있으면 먼저 ./undeploy.sh)
# 모든 컨테이너/이미지 이름은 community- 접두사.
#
# 실서비스용: 패스워드는 스크립트에 쓰지 않고 실행 전에 환경변수로 넘긴다. (기본값 없음, 없으면 즉시 종료)
#   export MYSQL_ROOT_PASSWORD='...'   # MySQL root
#   export DB_PASSWORD='...'           # 앱용 DB 계정 (MySQL / auth / back 이 같은 값을 사용)
#   export ADMIN_USERNAME='...' ADMIN_PASSWORD='...'   # (선택) 최초 관리자 계정. 이미 있으면 무시됨
#   ./deploy.sh
cd "$(dirname "$0")" || exit 1
set -e
: "${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD 환경변수가 필요합니다}"
: "${DB_PASSWORD:?DB_PASSWORD 환경변수가 필요합니다}"
# 값 없이 '-e NAME' 으로 넘기면 현재 셸의 값이 그대로 전달되므로 명령행(ps)에 패스워드가 노출되지 않는다.
export MYSQL_ROOT_PASSWORD DB_PASSWORD

# --- 이미지 빌드
docker build -t community-mysql ./mysql
docker build -t community-redis ./redis
docker build -t community-auth  ./auth
docker build -t community-back  ./backend
docker build -t community-front ./frontend
docker build -t community-proxy ./proxy

# --- 네트워크 (run 의 --network 에 필요)
docker network create community-net 2>/dev/null || true

# --- 컨테이너 실행 (mysql/redis -> auth/back/front -> proxy 마지막)
docker run -d --name community-mysql --network community-net \
  -e MYSQL_ROOT_PASSWORD -e MYSQL_DATABASE=community \
  -e MYSQL_USER=community -e MYSQL_PASSWORD="$DB_PASSWORD" \
  -v community-mysql-data:/var/lib/mysql \
  --restart unless-stopped community-mysql

docker run -d --name community-redis --network community-net \
  --restart unless-stopped community-redis

docker run -d --name community-auth --network community-net \
  -e DB_HOST=community-mysql -e DB_USER=community -e DB_PASSWORD -e DB_NAME=community \
  -e REDIS_HOST=community-redis \
  -e ADMIN_USERNAME -e ADMIN_PASSWORD -e ADMIN_NICKNAME \
  --restart unless-stopped community-auth

for i in 1 2 3; do
  docker run -d --name community-back-$i --network community-net \
    -e DB_HOST=community-mysql -e DB_USER=community -e DB_PASSWORD -e DB_NAME=community \
    -e REDIS_HOST=community-redis \
    --restart unless-stopped community-back
done

docker run -d --name community-front --network community-net \
  --restart unless-stopped community-front

docker run -d --name community-proxy --network community-net \
  -p 80:80 \
  --restart unless-stopped community-proxy
