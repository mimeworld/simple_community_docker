#!/usr/bin/env bash
# deploy.sh / deploy-dev.sh 의 역순으로 컨테이너 -> 이미지 -> 네트워크 삭제
# DB 데이터 볼륨(community-mysql-data)은 남긴다. 데이터까지 지우려면: docker volume rm community-mysql-data
cd "$(dirname "$0")" || exit 1

# --- 컨테이너 (run 의 역순)
docker rm -f community-proxy
docker rm -f community-front
docker rm -f community-back-3 community-back-2 community-back-1
docker rm -f community-auth
docker rm -f community-redis
docker rm -f community-mysql

# --- 이미지 (build 의 역순)
docker rmi community-proxy
docker rmi community-front
docker rmi community-back
docker rmi community-auth
docker rmi community-redis
docker rmi community-mysql

# --- 네트워크
docker network rm community-net
