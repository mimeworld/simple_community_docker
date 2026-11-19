SET NAMES utf8mb4;  -- 초기화 스크립트의 한글 데이터가 깨지지 않도록 utf8mb4을 사용한다.
CREATE DATABASE IF NOT EXISTS community DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE community;

CREATE TABLE IF NOT EXISTS users (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  username      VARCHAR(30)  NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  nickname      VARCHAR(30)  NOT NULL,
  role          VARCHAR(10)  NOT NULL DEFAULT 'USER', -- USER / ADMIN
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS posts (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  board       VARCHAR(20)  NOT NULL, -- FREE / QUESTION / NOTICE
  title       VARCHAR(200) NOT NULL,
  content     TEXT         NOT NULL,
  author_id   BIGINT       NOT NULL,
  author_name VARCHAR(30)  NOT NULL,
  view_count  INT          NOT NULL DEFAULT 0,
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_posts_board_id (board, id DESC)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS comments (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  post_id     BIGINT      NOT NULL,
  content     VARCHAR(1000) NOT NULL,
  author_id   BIGINT      NOT NULL,
  author_name VARCHAR(30) NOT NULL,
  created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_comments_post (post_id),
  CONSTRAINT fk_comments_post FOREIGN KEY (post_id) REFERENCES posts(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS events (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  title       VARCHAR(100) NOT NULL,
  description VARCHAR(2000),
  author_id   BIGINT       NOT NULL,
  author_name VARCHAR(30)  NOT NULL,
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 일정 1건이 여러 날짜를 가질 수 있다.
CREATE TABLE IF NOT EXISTS event_dates (
  event_id   BIGINT NOT NULL,
  event_date DATE   NOT NULL,
  PRIMARY KEY (event_id, event_date),
  INDEX idx_event_dates_date (event_date),
  CONSTRAINT fk_event_dates_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- 초기 관리자 계정을 생성하며 최초 기동 시 1회 생성된다. 계정명은 admin 계정 패스워드는 admin1234 (bcrypt로 해시됨)
INSERT INTO users (username, password_hash, nickname, role)
VALUES ('admin', '$2b$12$DYdN7h/7xdbrLX7vn.AnoOgxpkIcYcTTg3Oo5zmjDUc6x4pzE.WrG', '관리자', 'ADMIN')
ON DUPLICATE KEY UPDATE username = username;
