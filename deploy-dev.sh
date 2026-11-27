#!/usr/bin/env bash
# 개발용: deploy.sh 와 같지만 소스를 컨테이너에 바인딩(마운트)해서 재빌드 없이 수정이 반영된다.
#   front : ./frontend  -> htdocs (HTML/JS/CSS 저장 후 새로고침만)
#   auth  : ./auth      -> /app, uvicorn --reload (app.py 저장하면 자동 재시작)
#   proxy : ./proxy/default.conf -> nginx conf (수정 후: docker exec community-proxy nginx -s reload)
#   back  : Java 는 빌드가 필요해 바인딩하지 않음 (수정 시 community-back 이미지 재빌드)
# 같은 이름의 컨테이너가 있으면 먼저 ./undeploy.sh
#
# 약한 기본값은 이 개발용 스크립트에서만 허용한다. (실서비스는 deploy.sh + 환경변수)
# 필요하면 실행 전에 export 로 덮어쓸 수 있다.
cd "$(dirname "$0")" || exit 1
set -e
ROOT="$(pwd)"
export MYSQL_ROOT_PASSWORD="${MYSQL_ROOT_PASSWORD:-root}"
export DB_PASSWORD="${DB_PASSWORD:-community}"
export ADMIN_USERNAME="${ADMIN_USERNAME:-admin}"
export ADMIN_PASSWORD="${ADMIN_PASSWORD:-admin1234}"

docker build -t community-mysql ./mysql
docker build -t community-redis ./redis
docker build -t community-auth  ./auth
docker build -t community-back  ./backend
docker build -t community-front ./frontend
docker build -t community-proxy ./proxy

docker network create community-net 2>/dev/null || true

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
  -e ADMIN_USERNAME -e ADMIN_PASSWORD \
  -v "$ROOT/auth":/app \
  community-auth uvicorn app:app --host 0.0.0.0 --port 8000 --reload

for i in 1 2 3; do
  docker run -d --name community-back-$i --network community-net \
    -e DB_HOST=community-mysql -e DB_USER=community -e DB_PASSWORD -e DB_NAME=community \
    -e REDIS_HOST=community-redis \
    --restart unless-stopped community-back
done

docker run -d --name community-front --network community-net \
  -v "$ROOT/frontend":/usr/local/apache2/htdocs:ro \
  community-front

docker run -d --name community-proxy --network community-net \
  -p 80:80 \
  -v "$ROOT/proxy/default.conf":/etc/nginx/conf.d/default.conf:ro \
  community-proxy
