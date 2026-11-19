# 실행 시 MYSQL_ROOT_PASSWORD / MYSQL_DATABASE / MYSQL_USER / MYSQL_PASSWORD 를 환경변수로 넘겨주어야 한다.
FROM mysql:8.0
ENV TZ=Asia/Seoul
# 볼륨이 비어 있을 때(최초 기동)만 실행됨
COPY init.sql /docker-entrypoint-initdb.d/init.sql
# TCP(127.0.0.1)로 확인해야 초기화 중 임시 서버를 '준비됨'으로 오인하지 않음
HEALTHCHECK --interval=5s --timeout=5s --retries=20 \
  CMD mysqladmin ping -h 127.0.0.1 -uroot -p"$MYSQL_ROOT_PASSWORD" --silent || exit 1
EXPOSE 3306
CMD ["mysqld", "--character-set-server=utf8mb4", "--collation-server=utf8mb4_unicode_ci"]
