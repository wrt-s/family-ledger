-- ============================================================
-- 增量迁移：从"基础版"升级到"修复版"
-- 适用：已经用旧 schema.sql 建过库、且库里有数据的情况
-- 全新安装请直接用 schema.sql，不需要执行本文件
-- 用法：mysql -uroot -p123456 < db/migration-1.1.sql
-- ============================================================

USE family_ledger;

-- MySQL 8.0 不支持 ADD COLUMN IF NOT EXISTS，用 information_schema 判重保证幂等
SET @col := (SELECT COUNT(1) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = 'family_ledger' AND TABLE_NAME = 'account' AND COLUMN_NAME = 'archived');
SET @sql := IF(@col = 0,
  'ALTER TABLE account ADD COLUMN archived TINYINT NOT NULL DEFAULT 0 COMMENT ''0=正常 1=已归档'' AFTER sort_order',
  'SELECT ''account.archived 已存在，跳过'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col := (SELECT COUNT(1) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = 'family_ledger' AND TABLE_NAME = 'category' AND COLUMN_NAME = 'archived');
SET @sql := IF(@col = 0,
  'ALTER TABLE category ADD COLUMN archived TINYINT NOT NULL DEFAULT 0 COMMENT ''0=正常 1=已归档'' AFTER built_in',
  'SELECT ''category.archived 已存在，跳过'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 5) 账单多币种：amount_cent 保持为折算后的人民币分，下列字段仅供展示核对
SET @col := (SELECT COUNT(1) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = 'family_ledger' AND TABLE_NAME = 'ledger_transaction' AND COLUMN_NAME = 'currency');
SET @sql := IF(@col = 0,
  'ALTER TABLE ledger_transaction ADD COLUMN currency VARCHAR(8) DEFAULT ''CNY'' COMMENT ''原币币种'' AFTER source',
  'SELECT ''ledger_transaction.currency 已存在，跳过'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col := (SELECT COUNT(1) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = 'family_ledger' AND TABLE_NAME = 'ledger_transaction' AND COLUMN_NAME = 'original_amount_cent');
SET @sql := IF(@col = 0,
  'ALTER TABLE ledger_transaction ADD COLUMN original_amount_cent BIGINT COMMENT ''原币金额'' AFTER currency',
  'SELECT ''ledger_transaction.original_amount_cent 已存在，跳过'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @col := (SELECT COUNT(1) FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = 'family_ledger' AND TABLE_NAME = 'ledger_transaction' AND COLUMN_NAME = 'exchange_rate');
SET @sql := IF(@col = 0,
  'ALTER TABLE ledger_transaction ADD COLUMN exchange_rate DECIMAL(20,8) COMMENT ''原币兑人民币汇率'' AFTER original_amount_cent',
  'SELECT ''ledger_transaction.exchange_rate 已存在，跳过'' AS msg');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 账单分摊（AA）：谁垫付、哪些成员参与分摊
CREATE TABLE IF NOT EXISTS tx_share (
  id           BIGINT PRIMARY KEY,
  family_id    BIGINT NOT NULL,
  tx_id        BIGINT NOT NULL COMMENT '对应 ledger_transaction.id',
  user_id      BIGINT NOT NULL COMMENT '分摊成员',
  share_cent   BIGINT NOT NULL COMMENT '该成员应承担金额（分）',
  settled      TINYINT NOT NULL DEFAULT 0 COMMENT '是否已结算',
  created_at   DATETIME NOT NULL,
  updated_at   DATETIME NOT NULL,
  deleted      TINYINT NOT NULL DEFAULT 0,
  KEY idx_family_tx (family_id, tx_id),
  KEY idx_user (family_id, user_id, settled)
) ENGINE=InnoDB COMMENT='账单AA分摊明细';

-- 结算记录：结算后写入，便于对账
CREATE TABLE IF NOT EXISTS settlement (
  id           BIGINT PRIMARY KEY,
  family_id    BIGINT NOT NULL,
  from_user_id BIGINT NOT NULL COMMENT '付款方',
  to_user_id   BIGINT NOT NULL COMMENT '收款方',
  amount_cent  BIGINT NOT NULL,
  remark       VARCHAR(255),
  occurred_date DATE COMMENT '结算日期',
  created_at   DATETIME NOT NULL,
  updated_at   DATETIME NOT NULL,
  deleted      TINYINT NOT NULL DEFAULT 0,
  KEY idx_family (family_id)
) ENGINE=InnoDB COMMENT='成员结算记录';

-- 预算拦截开关（写在 application.yml）：
-- app.budget.block-exceeded=true  (默认硬拦截，返回 5001)
-- app.budget.block-exceeded=false (仅提示不拦截)

-- 周期记账规则（重复导入安全）
CREATE TABLE IF NOT EXISTS recurring_rule (
  id            BIGINT PRIMARY KEY,
  family_id     BIGINT NOT NULL,
  name          VARCHAR(64) NOT NULL COMMENT '规则名称',
  amount_cent   BIGINT NOT NULL COMMENT '金额，单位分',
  type          VARCHAR(16) NOT NULL COMMENT 'EXPENSE/INCOME',
  account_id    BIGINT NOT NULL,
  category_id   BIGINT,
  member_id     BIGINT NOT NULL,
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

CREATE TABLE IF NOT EXISTS notification (
  id BIGINT PRIMARY KEY,
  family_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  type VARCHAR(32) NOT NULL,
  title VARCHAR(128) NOT NULL,
  content VARCHAR(512),
  link_page VARCHAR(64),
  read_flag TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_user (family_id, user_id, read_flag),
  KEY idx_created (created_at)
) ENGINE=InnoDB COMMENT='站内通知';
