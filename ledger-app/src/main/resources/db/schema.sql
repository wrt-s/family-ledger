-- ============================================================
-- 家庭记账建表脚本  MySQL 8.0
-- 约定：金额一律 BIGINT 存"分"；所有业务表带 family_id 做租户隔离
-- ============================================================

CREATE DATABASE IF NOT EXISTS family_ledger DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE family_ledger;

-- 系统用户（全局表，无 family_id）
CREATE TABLE IF NOT EXISTS sys_user (
  id              BIGINT PRIMARY KEY COMMENT '雪花ID',
  username        VARCHAR(64) NOT NULL COMMENT '登录名',
  password_hash   VARCHAR(128) NOT NULL COMMENT 'BCrypt 哈希',
  nickname        VARCHAR(64),
  avatar          VARCHAR(255),
  current_family_id BIGINT COMMENT '当前家庭ID',
  created_at      DATETIME NOT NULL,
  updated_at      DATETIME NOT NULL,
  deleted         TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_username (username)
) ENGINE=InnoDB COMMENT='系统用户';

-- 家庭（全局表；family_id 列冗余存自身 id，便于统一租户插件）
CREATE TABLE IF NOT EXISTS family (
  id          BIGINT PRIMARY KEY,
  family_id   BIGINT NOT NULL COMMENT '= id，冗余字段',
  name        VARCHAR(64) NOT NULL,
  invite_code VARCHAR(16) NOT NULL COMMENT '邀请码',
  owner_id    BIGINT NOT NULL,
  created_at  DATETIME NOT NULL,
  updated_at  DATETIME NOT NULL,
  deleted     TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_invite (invite_code),
  KEY idx_family_id (family_id)
) ENGINE=InnoDB COMMENT='家庭';

-- 家庭成员
CREATE TABLE IF NOT EXISTS family_member (
  id          BIGINT PRIMARY KEY,
  family_id   BIGINT NOT NULL,
  user_id     BIGINT NOT NULL,
  nickname    VARCHAR(64),
  role        VARCHAR(16) NOT NULL COMMENT 'OWNER/ADMIN/MEMBER',
  created_at  DATETIME NOT NULL,
  updated_at  DATETIME NOT NULL,
  deleted     TINYINT NOT NULL DEFAULT 0,
  KEY idx_family (family_id),
  UNIQUE KEY uk_family_user (family_id, user_id)
) ENGINE=InnoDB COMMENT='家庭成员';

-- 资金账户
CREATE TABLE IF NOT EXISTS account (
  id           BIGINT PRIMARY KEY,
  family_id    BIGINT NOT NULL,
  name         VARCHAR(64) NOT NULL,
  type         VARCHAR(16) NOT NULL COMMENT 'CASH/DEBIT/CREDIT/WECHAT/ALIPAY',
  balance_cent BIGINT NOT NULL DEFAULT 0 COMMENT '余额，单位分',
  icon         VARCHAR(64),
  sort_order   INT DEFAULT 0,
  archived     TINYINT NOT NULL DEFAULT 0 COMMENT '0=正常 1=已归档',
  created_at   DATETIME NOT NULL,
  updated_at   DATETIME NOT NULL,
  deleted      TINYINT NOT NULL DEFAULT 0,
  KEY idx_family (family_id)
) ENGINE=InnoDB COMMENT='资金账户';

-- 收支分类
CREATE TABLE IF NOT EXISTS category (
  id          BIGINT PRIMARY KEY,
  family_id   BIGINT NOT NULL,
  name        VARCHAR(64) NOT NULL,
  type        VARCHAR(16) NOT NULL COMMENT 'EXPENSE/INCOME',
  icon        VARCHAR(64),
  sort_order  INT DEFAULT 0,
  built_in    TINYINT NOT NULL DEFAULT 0,
  archived    TINYINT NOT NULL DEFAULT 0 COMMENT '0=正常 1=已归档',
  created_at  DATETIME NOT NULL,
  updated_at  DATETIME NOT NULL,
  deleted     TINYINT NOT NULL DEFAULT 0,
  KEY idx_family (family_id)
) ENGINE=InnoDB COMMENT='收支分类';

-- 账单流水（表名避开 transaction 关键字）
CREATE TABLE IF NOT EXISTS ledger_transaction (
  id            BIGINT PRIMARY KEY,
  family_id     BIGINT NOT NULL,
  amount_cent   BIGINT NOT NULL COMMENT '金额，单位分',
  type          VARCHAR(16) NOT NULL COMMENT 'EXPENSE/INCOME/TRANSFER',
  account_id    BIGINT NOT NULL,
  to_account_id BIGINT COMMENT '转账目标账户',
  category_id   BIGINT,
  member_id     BIGINT NOT NULL COMMENT '记账人',
  occurred_date DATE NOT NULL,
  remark        VARCHAR(255),
  source        VARCHAR(16) DEFAULT 'MANUAL' COMMENT 'MANUAL/RULE/VOICE',
  currency      VARCHAR(8) DEFAULT 'CNY' COMMENT '原币币种，CNY 表示为人民币',
  original_amount_cent BIGINT COMMENT '原币金额（原币最小单位）',
  exchange_rate DECIMAL(20,8) COMMENT '原币→人民币汇率',
  created_at    DATETIME NOT NULL,
  updated_at    DATETIME NOT NULL,
  deleted       TINYINT NOT NULL DEFAULT 0,
  KEY idx_family_date (family_id, occurred_date),
  KEY idx_family_account (family_id, account_id),
  KEY idx_family_category (family_id, category_id)
) ENGINE=InnoDB COMMENT='账单流水';

-- 预算（category_id=0 表示月度总预算；勿用 NULL，否则 MySQL UNIQUE 允许多条总预算）
-- 已有库迁移：UPDATE budget SET category_id=0 WHERE category_id IS NULL;
--           ALTER TABLE budget MODIFY category_id BIGINT NOT NULL DEFAULT 0;
CREATE TABLE IF NOT EXISTS budget (
  id            BIGINT PRIMARY KEY,
  family_id     BIGINT NOT NULL,
  category_id   BIGINT NOT NULL DEFAULT 0 COMMENT '0=月度总预算',
  month         VARCHAR(7) NOT NULL COMMENT 'yyyy-MM',
  limit_cent    BIGINT NOT NULL,
  spent_cent    BIGINT NOT NULL DEFAULT 0,
  alert_percent INT NOT NULL DEFAULT 80,
  created_at    DATETIME NOT NULL,
  updated_at    DATETIME NOT NULL,
  deleted       TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_budget (family_id, month, category_id)
) ENGINE=InnoDB COMMENT='预算';

-- 账单分摊（AA）：记录每笔支出由哪些成员分摊、各自金额
CREATE TABLE IF NOT EXISTS tx_share (
  id           BIGINT PRIMARY KEY,
  family_id    BIGINT NOT NULL,
  tx_id        BIGINT NOT NULL COMMENT '对应 ledger_transaction.id',
  user_id      BIGINT NOT NULL COMMENT '分摊成员 userId',
  share_cent   BIGINT NOT NULL COMMENT '应承担金额（分）',
  settled      TINYINT NOT NULL DEFAULT 0 COMMENT '是否已结算',
  created_at   DATETIME NOT NULL,
  updated_at   DATETIME NOT NULL,
  deleted      TINYINT NOT NULL DEFAULT 0,
  KEY idx_family_tx (family_id, tx_id),
  KEY idx_user (family_id, user_id, settled)
) ENGINE=InnoDB COMMENT='账单AA分摊明细';

-- 成员结算记录
CREATE TABLE IF NOT EXISTS settlement (
  id           BIGINT PRIMARY KEY,
  family_id    BIGINT NOT NULL,
  from_user_id BIGINT NOT NULL COMMENT '付款方 userId',
  to_user_id   BIGINT NOT NULL COMMENT '收款方 userId',
  amount_cent  BIGINT NOT NULL,
  remark       VARCHAR(255),
  occurred_date DATE COMMENT '结算日期',
  created_at   DATETIME NOT NULL,
  updated_at   DATETIME NOT NULL,
  deleted      TINYINT NOT NULL DEFAULT 0,
  KEY idx_family (family_id)
) ENGINE=InnoDB COMMENT='成员结算记录';

-- 周期记账规则：每月固定日期自动生成账单（房租/工资/订阅等）
CREATE TABLE IF NOT EXISTS recurring_rule (
  id            BIGINT PRIMARY KEY,
  family_id     BIGINT NOT NULL,
  name          VARCHAR(64) NOT NULL COMMENT '规则名称，如"房租"',
  amount_cent   BIGINT NOT NULL COMMENT '金额，单位分',
  type          VARCHAR(16) NOT NULL COMMENT 'EXPENSE/INCOME',
  account_id    BIGINT NOT NULL,
  category_id   BIGINT,
  member_id     BIGINT NOT NULL COMMENT '创建人',
  day_of_month  INT NOT NULL COMMENT '每月几号生成，1-28',
  remark        VARCHAR(255),
  enabled       TINYINT NOT NULL DEFAULT 1 COMMENT '0=暂停 1=启用',
  last_run_month VARCHAR(7) COMMENT '上次生成月份 yyyy-MM，防重复',
  created_at    DATETIME NOT NULL,
  updated_at    DATETIME NOT NULL,
  deleted       TINYINT NOT NULL DEFAULT 0,
  KEY idx_family (family_id),
  KEY idx_enabled (family_id, enabled)
) ENGINE=InnoDB COMMENT='周期记账规则';

-- 站内通知：预算超支/AA待结算/成员变动等
CREATE TABLE IF NOT EXISTS notification (
  id          BIGINT PRIMARY KEY,
  family_id   BIGINT NOT NULL,
  user_id     BIGINT NOT NULL COMMENT '接收人 userId',
  type        VARCHAR(32) NOT NULL COMMENT 'BUDGET/AA/MEMBER',
  title       VARCHAR(128) NOT NULL,
  content     VARCHAR(512),
  link_page   VARCHAR(64) COMMENT '点击跳转页面，如 budgets/aa',
  read_flag   TINYINT NOT NULL DEFAULT 0 COMMENT '0=未读 1=已读',
  created_at  DATETIME NOT NULL,
  updated_at  DATETIME NOT NULL,
  deleted     TINYINT NOT NULL DEFAULT 0,
  KEY idx_user (family_id, user_id, read_flag),
  KEY idx_created (created_at)
) ENGINE=InnoDB COMMENT='站内通知';
