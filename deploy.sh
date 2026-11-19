#!/usr/bin/env bash
# VM 배포 (docker compose 미사용, docker run 방식)
# 사용: ./deploy.sh            (프로젝트 폴더 안에서 실행. 비밀번호는 ssh 가 물어봅니다)
#       ./deploy.sh --reset-db  DB 볼륨까지 삭제 후 init.sql 로 초기화
# 동작: 소스를 VM 으로 rsync -> VM 에서 이미지 빌드 -> 컨테이너를 순서대로 재생성
set -e
VM=test@192.168.192.131
DIR=community
RESET_DB=0
[ "$1" = "--reset-db" ] && RESET_DB=1

rsync -az --delete --exclude '.git' --exclude '__pycache__' --exclude 'target' --exclude '.env' ./ $VM:$DIR/

ssh -t $VM "RESET_DB=$RESET_DB DIR=$DIR bash -s" <<'REMOTE'
set -e
cd "$DIR"
D=docker; $D ps >/dev/null 2>&1 || D="sudo docker"

ENV_APP="-e DB_HOST=community_mysql -e DB_USER=community -e DB_PASSWORD=community -e DB_NAME=community -e REDIS_HOST=community_redis"

# --- 이미지 빌드
$D build -t community_mysql ./mysql
$D build -t community_redis ./redis
$D build -t community_auth  ./auth
$D build -t community_back  ./backend
$D build -t community_front ./frontend
$D build -t community_proxy ./proxy

# --- 기존 컨테이너 삭제 (DB 볼륨은 유지)
$D rm -f community_proxy community_front community_back_1 community_back_2 community_back_3 \
         community_auth community_redis community_mysql 2>/dev/null || true
$D network inspect community_net >/dev/null 2>&1 || $D network create community_net
if [ "$RESET_DB" = "1" ]; then $D volume rm community_mysql_data 2>/dev/null || true; fi
$D volume inspect community_mysql_data >/dev/null 2>&1 || $D volume create community_mysql_data

# --- 실행 (순서 중요: DB/Redis -> auth/back/front -> proxy 마지막)
$D run -d --name community_mysql --network community_net \
  -e MYSQL_ROOT_PASSWORD=root -e MYSQL_DATABASE=community -e MYSQL_USER=community -e MYSQL_PASSWORD=community \
  -v community_mysql_data:/var/lib/mysql --restart unless-stopped community_mysql
$D run -d --name community_redis --network community_net --restart unless-stopped community_redis

echo "mysql 준비 대기..."
until [ "$($D inspect -f '{{.State.Health.Status}}' community_mysql)" = "healthy" ]; do sleep 2; done

$D run -d --name community_auth --network community_net $ENV_APP --restart unless-stopped community_auth
for i in 1 2 3; do
  $D run -d --name community_back_$i --network community_net $ENV_APP --restart unless-stopped community_back
done
$D run -d --name community_front --network community_net --restart unless-stopped community_front
$D run -d --name community_proxy --network community_net -p 80:80 --restart unless-stopped community_proxy

$D ps --filter network=community_net
REMOTE
echo "접속: http://192.168.192.131   (Spring Boot 기동에 약 40초 걸림)"
