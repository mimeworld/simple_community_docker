#!/bin/bash
# 백엔드 3개 로드밸런싱 확인 스크립트
# 사용법: ./lb-test.sh [요청횟수=12] [베이스URL=http://localhost]
N=${1:-12}
BASE=${2:-http://localhost}
NET=community-net
CONTAINERS="community-back-1 community-back-2 community-back-3"
# 백엔드 /api/ 의 GET 엔드포인트. 로그인 필요로 401이 나와도 프록시가 X-Upstream 헤더를 붙여준다.
URL="$BASE/api/posts?board=FREE"

# 컨테이너 IP -> 이름 매핑 (X-Upstream 헤더는 IP:포트로 나오기 때문)
declare -A name_of count
for c in $CONTAINERS; do
  ip=$(docker inspect -f "{{(index .NetworkSettings.Networks \"$NET\").IPAddress}}" "$c" 2>/dev/null)
  if [ -z "$ip" ]; then
    echo "[!] $c 의 IP를 찾지 못함 (컨테이너가 없거나 $NET 에 속하지 않음)"
    continue
  fi
  name_of[$ip]=$c
  count[$c]=0
  printf "[*] %-17s : %s\n" "$c" "$ip"
  state=$(docker inspect -f '{{.State.Status}} (restarts={{.RestartCount}})' "$c")
  echo "    상태: $state"
done

echo "[*] $URL 로 $N 번 요청..."
other=0
for i in $(seq 1 "$N"); do
  # 응답 헤더만 받아서 X-Upstream 추출 (재시도 시 'a, b' 형태이므로 마지막 값 사용)
  resp=$(curl -s -o /dev/null -D - -w 'CODE:%{http_code}' "$URL" | tr -d '\r')
  hdr=$(echo "$resp" | grep -i '^x-upstream:' | sed 's/^[^:]*: *//')
  code=$(echo "$resp" | grep -o 'CODE:[0-9]*' | cut -d: -f2)
  last=${hdr##*, }
  ip=${last%%:*}
  c=${name_of[$ip]}
  if [ -n "$c" ]; then
    count[$c]=$(( ${count[$c]} + 1 ))
  else
    other=$(( other + 1 ))
  fi
done

echo "[*] 컨테이너별 처리 건수 (round-robin):"
for c in $CONTAINERS; do
  printf " %-17s : %s\n" "$c" "${count[$c]:-0}"
done
[ "$other" -gt 0 ] && echo " 매칭 실패(헤더 없음/502 등) : $other"
echo "[*] 마지막 요청 응답코드 : $code (401/400이어도 분산 확인에는 문제 없음)"
