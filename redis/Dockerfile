FROM redis:7-alpine
#컨테이너 내부의 시스템 시간대를 한국 표준시(KST)로 설정
ENV TZ=Asia/Seoul
# Redis 컨테이너가 정상 작동 중인지 주기적으로 스스로 검사한다. 5초마다 검사하며, 3초가 지나면 실패로 간주한다. 10번 이상 지속되면 컨테이너가 정상이 아니라고 판단한다.
HEALTHCHECK --interval=5s --timeout=3s --retries=10 CMD redis-cli ping | grep -q PONG || exit 1
EXPOSE 6379
