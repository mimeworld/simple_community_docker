# community_auth : FastAPI 인증 서비스 (회원가입/로그인/내 정보, 세션은 Redis) - ASGI 서버는 uvicorn
# 파이썬 3.12 경량화 이미지 사용
FROM python:3.12-slim
# 작업 디렉토리는 /app
WORKDIR /app 
ENV PYTHONUNBUFFERED=1 TZ=Asia/Seoul \
    DB_HOST=community_mysql \
    REDIS_HOST=community_redis
#Python 패키지 의존성 파일 복사 및 설치 (현재 디렉토리에서 복사)
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
# app.py 복사
COPY app.py .
# 8000번 포트 사용
EXPOSE 8000
# FastAPI 애플리케이션 실행으로 uvicorn을 직접 실행
CMD ["uvicorn", "app:app", "--host", "0.0.0.0", "--port", "8000", "--workers", "2"]
