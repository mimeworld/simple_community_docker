# 인증 서비스 (FastAPI + uvicorn)
# 회원가입, 로그인, 로그아웃, 내 정보, 닉네임·비밀번호 변경 기능을 지원한다.
# 세션은 Redis 에 저장한다. 저장 형식은 key = session:{SESSION_ID},  value = JSON 형식이다.
# 브라우저에는 HttpOnly 쿠키(SESSION_ID)만 내려준다. 백엔드도 같은 Redis에서 세션 ID를 가져와 로그인 여부를 판단한다.
# 패스워드는 bcrypt를 이용해 해시로 변환한다.

import json
import logging
import os
import re
import secrets
import time
from contextlib import asynccontextmanager, contextmanager

import bcrypt
import pymysql
import redis
from fastapi import Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import BaseModel
from starlette.exceptions import HTTPException as StarletteHTTPException

# 데이터베이스 (MYSQL) 서버 지정
# DB 패스워드는 기본값이 없으며 환경변수로 반드시 넘겨주어야한다. 만약 없으면 시작 단계에서 바로 종료된다.
DB_PASSWORD = os.getenv("DB_PASSWORD")
if not DB_PASSWORD:
    raise RuntimeError("DB_PASSWORD 환경변수가 필요합니다. (예: docker run -e DB_PASSWORD=...)")
DB = dict(
    host=os.getenv("DB_HOST", "localhost"),
    port=int(os.getenv("DB_PORT", "3306")),
    user=os.getenv("DB_USER", "community"),
    password=DB_PASSWORD,
    database=os.getenv("DB_NAME", "community"),
    charset="utf8mb4",
    cursorclass=pymysql.cursors.DictCursor,
    autocommit=True,
)
COOKIE_NAME = os.getenv("SESSION_COOKIE", "SESSION_ID") # 세션 생성을 위한 쿠키의 이름은 SESSION_ID이다.
SESSION_PREFIX = os.getenv("SESSION_PREFIX", "session:") # Redis에 실제 세션 데이터를 저장할 때 사용하는 Key 접두사를 지정한다.
USER_SESSIONS_PREFIX = os.getenv("USER_SESSIONS_PREFIX", "user_sessions:")  # 사용자별 세션 ID 목록을 Redis의 Set 자료구조를 통해 관리한다.
SESSION_TTL = int(os.getenv("SESSION_TTL_SECONDS", str(60 * 60 * 24 * 7))) #세션의 유지 시간은 7일이다.
USERNAME_RE = r"[A-Za-z0-9_]{4,20}"  # 아이디 규칙 (회원가입과 관리자 계정 생성에 공통 사용)

# 최초 관리자 계정은 컨테이너 실행 시 환경변수로 받아 시작할 때 생성한다.
# ADMIN_USERNAME / ADMIN_PASSWORD 가 모두 있을 때만 동작하며 같은 아이디가 이미 존재하면 아무것도 바꾸지 않는다.
ADMIN_USERNAME = os.getenv("ADMIN_USERNAME")
ADMIN_PASSWORD = os.getenv("ADMIN_PASSWORD")
ADMIN_NICKNAME = os.getenv("ADMIN_NICKNAME", "관리자")
ADMIN_RETRIES = 30      # MySQL이 준비될 때까지 최대 30회
ADMIN_RETRY_DELAY = 2   # 재시도 간격은 60초

# Redis 서버 지정
r = redis.Redis(
    host=os.getenv("REDIS_HOST", "localhost"),
    port=int(os.getenv("REDIS_PORT", "6379")),
    decode_responses=True,
)

log = logging.getLogger("uvicorn.error")

# 서버가 요청을 받기 전에 관리자 계정을 준비한다.
@asynccontextmanager
async def lifespan(_: FastAPI):
    ensure_admin()
    yield


# 문서 UI는 끈다.
app = FastAPI(title="community-auth", lifespan=lifespan, docs_url=None, redoc_url=None, openapi_url=None)


# 에러 처리 코드
# 프론트엔드는 응답 JSON 의 'message' 부분만 읽기 때문에 모든 에러를 {"message": ...}형식으로 통일해서 작성한다.
class ApiError(Exception):
    def __init__(self, status: int, message: str):
        self.status, self.message = status, message


@app.exception_handler(ApiError)
async def api_error(_: Request, e: ApiError):
    return JSONResponse(status_code=e.status, content={"message": e.message})


@app.exception_handler(RequestValidationError)
async def invalid_request(_: Request, __: RequestValidationError):
    return JSONResponse(status_code=400, content={"message": "요청 형식이 올바르지 않습니다."})


@app.exception_handler(StarletteHTTPException)
async def http_error(_: Request, e: StarletteHTTPException):
    msg = "존재하지 않는 경로입니다." if e.status_code == 404 else "허용되지 않는 요청입니다."
    return JSONResponse(status_code=e.status_code, content={"message": msg})


@app.exception_handler(Exception)
async def unhandled(_: Request, e: Exception):
    log.exception("unhandled error", exc_info=e)
    return JSONResponse(status_code=500, content={"message": "서버 오류가 발생했습니다."})


class RegisterBody(BaseModel):
    username: str = ""
    password: str = ""
    nickname: str = ""


class LoginBody(BaseModel):
    username: str = ""
    password: str = ""


class NicknameBody(BaseModel):
    nickname: str = ""


class PasswordBody(BaseModel):
    current_password: str = ""
    new_password: str = ""


@contextmanager
def db():
    conn = pymysql.connect(**DB)
    try:
        yield conn
    finally:
        conn.close()


def hash_pw(pw: str) -> str:
    return bcrypt.hashpw(pw.encode(), bcrypt.gensalt()).decode()


def check_pw(pw: str, hashed: str) -> bool:
    try:
        return bcrypt.checkpw(pw.encode(), hashed.encode())
    except ValueError:  # 해시 형식 오류, bcrypt 72바이트 초과 등
        return False


def check_nickname(nickname: str):
    if not 2 <= len(nickname) <= 20:
        raise ApiError(400, "닉네임은 2~20자로 입력하세요.")

# 환경변수로 받은 관리자 계정을 만드는 코드
def ensure_admin():
    if not ADMIN_USERNAME or not ADMIN_PASSWORD:
        log.info("ADMIN_USERNAME / ADMIN_PASSWORD 가 없어 관리자 계정을 만들지 않습니다.")
        return
    if not re.fullmatch(USERNAME_RE, ADMIN_USERNAME):
        raise RuntimeError("ADMIN_USERNAME 은 영문/숫자/_ 4~20자여야 합니다.")
    if not 6 <= len(ADMIN_PASSWORD) <= 50:
        raise RuntimeError("ADMIN_PASSWORD 는 6~50자여야 합니다.")
    if not 2 <= len(ADMIN_NICKNAME) <= 20:
        raise RuntimeError("ADMIN_NICKNAME 은 2~20자여야 합니다.")

    for attempt in range(1, ADMIN_RETRIES + 1):
        try:
            with db() as conn, conn.cursor() as cur:
                cur.execute("SELECT role FROM users WHERE username=%s", (ADMIN_USERNAME,))
                row = cur.fetchone()
                if row:  # 동일한 계정이 이미 존재하면 계정을 덮어쓰지 않는다.
                    if row["role"] != "ADMIN":
                        log.warning("'%s' 아이디가 이미 일반 사용자로 존재해 관리자 계정을 만들지 않았습니다.", ADMIN_USERNAME)
                    else:
                        log.info("관리자 계정 '%s' 이(가) 이미 있습니다.", ADMIN_USERNAME)
                    return
                try:
                    cur.execute(
                        "INSERT INTO users (username, password_hash, nickname, role) VALUES (%s,%s,%s,'ADMIN')",
                        (ADMIN_USERNAME, hash_pw(ADMIN_PASSWORD), ADMIN_NICKNAME),
                    )
                    log.info("관리자 계정 '%s' 을(를) 생성했습니다.", ADMIN_USERNAME)
                except pymysql.err.IntegrityError:
                    pass 
            return
        except pymysql.MySQLError as e:  # 만약 DB에 접속이 불가능하거나 테이블이 없다면 MySQL이 초기화가 끝날 때까지 재시도하고 그래도 안되면 에러 메시지를 출력한다.
            log.warning("DB 준비 대기 중 (%d/%d): %s", attempt, ADMIN_RETRIES, e)
            time.sleep(ADMIN_RETRY_DELAY)
    raise RuntimeError("DB 에 연결하지 못해 관리자 계정을 만들 수 없습니다. DB 주소와 DB_PASSWORD 를 확인하세요.")


#쿠키의 SESSION_ID로 Redis 세션을 조회
def require_session(request: Request):
    sid = request.cookies.get(COOKIE_NAME)
    raw = r.get(SESSION_PREFIX + sid) if sid else None # 쿠키의 SESSION_ID로 Redis 세션을 조회한다. Redis에서 가져온 JSON 문자열을 파이썬 딕셔너리로 역직렬화 한다.
    if not raw:
        raise ApiError(401, "로그인이 필요합니다.") # SESSION_ID에 해당하는 세션이 존재하지 않는다면 401 에러를 띄운다.
    return json.loads(raw), sid #(세션 딕셔너리(user_id, 사용자 이름, 사용자 닉네임, 사용자 역할), 세션ID)를 반환한다.


# API 구현
# 회원가입 API
@app.post("/auth/register", status_code=201)
def register(d: RegisterBody):
    username, password, nickname = d.username, d.password, d.nickname.strip()
    if not re.fullmatch(USERNAME_RE, username):
        raise ApiError(400, "아이디는 영문/숫자/_ 4~20자로 입력하세요.")
    if not 6 <= len(password) <= 50:
        raise ApiError(400, "비밀번호는 6~50자로 입력하세요.")
    check_nickname(nickname)

    with db() as conn, conn.cursor() as cur:
        cur.execute("SELECT id FROM users WHERE username=%s", (username,))
        if cur.fetchone():
            raise ApiError(409, "이미 사용 중인 아이디입니다.")
        try:
            cur.execute(
                "INSERT INTO users (username, password_hash, nickname) VALUES (%s,%s,%s)",
                (username, hash_pw(password), nickname),
            )
        except pymysql.err.IntegrityError:  # 동시 가입할때 UNIQUE 충돌 (데이터베이스 유일성)
            raise ApiError(409, "이미 사용 중인 아이디입니다.")
    return {"message": "회원가입이 완료되었습니다."}


# 로그인 API
@app.post("/auth/login")
def login(d: LoginBody):
    with db() as conn, conn.cursor() as cur:
        cur.execute(
            "SELECT id, username, password_hash, nickname, role FROM users WHERE username=%s",
            (d.username,),
        )
        user = cur.fetchone()
    if not user or not check_pw(d.password, user["password_hash"]):
        raise ApiError(401, "아이디 또는 비밀번호가 올바르지 않습니다.")

    sid = secrets.token_urlsafe(32)
    payload = {
        "user_id": user["id"],
        "username": user["username"],
        "nickname": user["nickname"],
        "role": user["role"],
    }
    #JSON 문자열로 직렬화하여 Redis에 저장한다.
    r.setex(SESSION_PREFIX + sid, SESSION_TTL, json.dumps(payload))
    r.sadd(USER_SESSIONS_PREFIX + str(user["id"]), sid)
    r.expire(USER_SESSIONS_PREFIX + str(user["id"]), SESSION_TTL)
    resp = JSONResponse(payload)
    resp.set_cookie(COOKIE_NAME, sid, max_age=SESSION_TTL, httponly=True, samesite="lax", path="/")
    return resp


@app.post("/auth/logout")
def logout(request: Request):
    sid = request.cookies.get(COOKIE_NAME) # 개별 세션을 지우기 전에 먼저 쿠키를 조회한다.
    if sid:
        raw = r.get(SESSION_PREFIX + sid)
        r.delete(SESSION_PREFIX + sid)  # Redis에서 해당 세션 키를 삭제해서 로그아웃 처리한다.
        if raw:
            r.srem(USER_SESSIONS_PREFIX + str(json.loads(raw)["user_id"]), sid) # 유저의 전체 세션 목록(Set)에서도 현재 세션 ID를 제거한다.
    resp = JSONResponse({"message": "로그아웃 되었습니다."})
    resp.delete_cookie(COOKIE_NAME, path="/")
    return resp


@app.get("/auth/me")
def me(sess=Depends(require_session)):
    s, sid = sess
    r.expire(SESSION_PREFIX + sid, SESSION_TTL)  # 접속 시 세션 TTL을 연장한다.
    r.expire(USER_SESSIONS_PREFIX + str(s["user_id"]), SESSION_TTL)  # 세션 목록이 세션보다 먼저 만료되지 않도록한다.
    return s


@app.put("/auth/me")
def update_me(d: NicknameBody, sess=Depends(require_session)):
    # 닉네임 수정을 할 수 있다. 닉네임을 수정하면 기존에 쓴 글, 댓글, 일정의 작성자 표시도 함께 바뀐다.
    s, sid = sess
    nickname = d.nickname.strip()
    check_nickname(nickname)
    with db() as conn, conn.cursor() as cur:
        cur.execute("UPDATE users SET nickname=%s WHERE id=%s", (nickname, s["user_id"]))
        for table in ("posts", "comments", "events"):
            cur.execute(f"UPDATE {table} SET author_name=%s WHERE author_id=%s", (nickname, s["user_id"]))
    s["nickname"] = nickname
    r.setex(SESSION_PREFIX + sid, SESSION_TTL, json.dumps(s))  # 다시 JSON 문자열로 직렬화해 세션 내에 닉네임 부분을 덮어씌워 변경사항을 업데이트한다.
    return s


@app.put("/auth/password")
#패스워드 변경
def change_password(d: PasswordBody, sess=Depends(require_session)):
    s, sid = sess
    if not 6 <= len(d.new_password) <= 50:
        raise ApiError(400, "새 비밀번호는 6~50자로 입력하세요.")
    with db() as conn, conn.cursor() as cur:
        cur.execute("SELECT password_hash FROM users WHERE id=%s", (s["user_id"],))
        row = cur.fetchone()
        if not row or not check_pw(d.current_password, row["password_hash"]):
            raise ApiError(400, "현재 비밀번호가 올바르지 않습니다.")
        cur.execute("UPDATE users SET password_hash=%s WHERE id=%s", (hash_pw(d.new_password), s["user_id"]))

    # 비밀번호 변경 후에는 현재 세션을 포함한 이 사용자의 모든 세션을 삭제하고 모든 기기에서 로그아웃된다.
    list_key = USER_SESSIONS_PREFIX + str(s["user_id"])
    sids = set(r.smembers(list_key)) | {sid}
    r.delete(list_key, *[SESSION_PREFIX + x for x in sids])
    resp = JSONResponse({"message": "비밀번호가 변경되었습니다. 다시 로그인해 주세요."})
    resp.delete_cookie(COOKIE_NAME, path="/")# 세션 ID를 저장한 쿠키도 삭제한다.
    return resp


@app.get("/auth/health")
def health():
    return {"status": "ok"}
