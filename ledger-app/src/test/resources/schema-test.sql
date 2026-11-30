-- H2 测试库建表（MySQL 兼容模式）。结构与 db/schema.sql 一致，去掉 MySQL 专有语法。
CREATE TABLE IF NOT EXISTS sys_user (
  id BIGINT PRIMARY KEY,
  username VARCHAR(64) NOT NULL,
  password_hash VARCHAR(128) NOT NULL,
  nickname VARCHAR(64),
  avatar VARCHAR(255),
  current_family_id BIGINT,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS family (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  name VARCHAR(64) NOT NULL,
  invite_code VARCHAR(16) NOT NULL,
  owner_id BIGINT NOT NULL,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS family_member (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  nickname VARCHAR(64),
  role VARCHAR(16) NOT NULL,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS account (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  name VARCHAR(64) NOT NULL,
  type VARCHAR(16) NOT NULL,
  balance_cent BIGINT NOT NULL DEFAULT 0,
  icon VARCHAR(64),
  sort_order INT DEFAULT 0,
  archived INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS category (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  name VARCHAR(64) NOT NULL,
  type VARCHAR(16) NOT NULL,
  icon VARCHAR(64),
  sort_order INT DEFAULT 0,
  built_in INT NOT NULL DEFAULT 0,
  archived INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ledger_transaction (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  amount_cent BIGINT NOT NULL,
  type VARCHAR(16) NOT NULL,
  account_id BIGINT NOT NULL,
  to_account_id BIGINT,
  category_id BIGINT,
  member_id BIGINT NOT NULL,
  occurred_date DATE NOT NULL,
  remark VARCHAR(255),
  source VARCHAR(16) DEFAULT 'MANUAL',
  currency VARCHAR(8) DEFAULT 'CNY',
  original_amount_cent BIGINT,
  exchange_rate DECIMAL(20,8),
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS budget (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  category_id BIGINT NOT NULL DEFAULT 0,
  month VARCHAR(7) NOT NULL,
  limit_cent BIGINT NOT NULL,
  spent_cent BIGINT NOT NULL DEFAULT 0,
  alert_percent INT NOT NULL DEFAULT 80,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0,
  UNIQUE (family_id, month, category_id)
);

CREATE TABLE IF NOT EXISTS tx_share (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  tx_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  share_cent BIGINT NOT NULL,
  settled INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS settlement (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  from_user_id BIGINT NOT NULL,
  to_user_id BIGINT NOT NULL,
  amount_cent BIGINT NOT NULL,
  remark VARCHAR(255),
  occurred_date DATE,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS recurring_rule (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  name VARCHAR(64) NOT NULL,
  amount_cent BIGINT NOT NULL,
  type VARCHAR(16) NOT NULL,
  account_id BIGINT NOT NULL,
  category_id BIGINT,
  member_id BIGINT NOT NULL,
  day_of_month INT NOT NULL,
  remark VARCHAR(255),
  enabled INT NOT NULL DEFAULT 1,
  last_run_month VARCHAR(7),
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS notification (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  type VARCHAR(32) NOT NULL,
  title VARCHAR(128) NOT NULL,
  content VARCHAR(512),
  link_page VARCHAR(64),
  read_flag INT NOT NULL DEFAULT 0,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  deleted INT NOT NULL DEFAULT 0
);
