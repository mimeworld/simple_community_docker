# community-proxy : 단일 진입점 (리버스프록시 + backend_pool 로드밸런싱)
FROM nginx:1.27-alpine
ENV TZ=Asia/Seoul
COPY default.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
