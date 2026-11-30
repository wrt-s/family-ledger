# 家庭账本 · 完整系统

一套可直接运行的家庭记账系统：**Spring Boot 后端 + uni-app 客户端 + Web 前端 + MySQL**。模块化单体架构，为后期拆分微服务预留边界。

uni-app 客户端在 `ledger-uniapp/`，一套代码可运行 H5、微信小程序和 App，对接现有 `/api` 接口。原网页仍由 jar 的 `static/` 提供。

## 快速开始（3 步）

```bash
# 1. 建库建表（MySQL 8.0）——全新安装
mysql -uroot -p123456 < ledger-app/src/main/resources/db/schema.sql

# 已有旧库升级（幂等可重跑）：
mysql -uroot -p123456 < ledger-app/src/main/resources/db/migration-1.1.sql

# 2. 打包
mvn clean package -DskipTests

# 3. 启动
java -jar ledger-app/target/ledger-app-0.0.1-SNAPSHOT.jar --server.port=8090
```

浏览器打开 **http://localhost:8090/** 即可使用原网页。

### uni-app 客户端

```bash
cd ledger-uniapp
npm install
# 项目是扁平结构（无 src/ 目录），输入目录已固化在 npm scripts（run-uni.js），无需手动设置
npm run dev:h5      # 浏览器 H5，默认 http://localhost:5173（Vite 默认端口，可在 vite.config.js 的 server.port 修改）
npm run build:h5    # 生产构建，产物在 dist/build/h5
npm run dev:mp-weixin   # 微信开发者工具导入 dist/dev/mp-weixin

# 也可直接用项目根目录脚本，会从 .env.production 读取构建地址：
#   bash build-h5.sh   /   构建H5.bat
```

**后端地址配置**：统一在 `ledger-uniapp/common/config.js`，通过构建时环境变量 `VITE_API_BASE_URL` 注入：

```bash
# 开发（不设则用默认值：H5=localhost:8090，App=局域网 IP:8090）
npm run dev:h5

# 上线构建（指向生产 API 域名，不带 /api 后缀）
VITE_API_BASE_URL=https://api.yourdomain.com npm run build:h5
```

也可复制 `ledger-uniapp/.env.example` 为 `.env.production` 并填写地址后直接构建。微信开发者工具请勾选「不校验合法域名」。

> 本地库已在上线前清空，演示账号 `demo/123456` 已失效。首次使用请在登录页注册，新家庭会自动铺好默认账户与分类。
> 接口文档（仅 dev）：http://localhost:8090/swagger-ui.html
> 说明：本机 8080 端口已被其他服务占用，故演示用 8090。可改成任意端口。

## 已实现功能

| 模块 | 功能 |
|---|---|
| 认证 | 注册、登录、JWT 无状态鉴权 |
| 家庭 | 创建家庭、邀请码加入、成员列表、家庭信息；**创建时自动初始化 5 个账户 + 14 个分类** |
| 家庭协作 | **多家庭列表/切换、任命/撤销管理员、踢人、退出家庭、转让户主** |
| 记账 | 记一笔（支出/收入/转账）、**编辑账单**（余额自动重放）、删除（余额自动回滚） |
| 账户分类 | 新建、**改名/图标/排序、归档、删除**（有账单引用的拒绝删除，先归档） |
| 流水 | 按月/类型/账户/分类多条件筛选、分页查询 |
| 预算 | 月度总预算 + 分类预算、实时进度、**超支可配置硬拦截**（默认拦截，返回 5001） |
| AA 结算 | **支出按成员分摊、净额汇总、最少笔数转账方案、还款记录** |
| 报表 | 月度收支总览、分类占比、**成员收支双向榜**、近 6 月趋势、**账户余额对账、CSV 导出** |
| 多币种 | **记账可填原币金额与汇率**，amountCent 恒为折算后的人民币分，余额/报表不受影响 |
| 智能记账 | 一句话记账：大模型解析（支持转账）或**无 Key 时本地规则降级**，产出草稿人工确认后入库 |
| 前端 | uni-app（概览/记账/明细/报表/预算/我的），另保留 jar 内响应式网页 |

## 技术栈

- Java 17 + Spring Boot 3.2.5
- Spring Security + JWT（无状态鉴权）
- MyBatis-Plus 3.5.5（多租户插件自动注入 `family_id`）
- MySQL 8.0
- Maven 多模块：`ledger-common` / `ledger-api` / `ledger-app`
- 前端：uni-app（Vue 3 + Vite），同时保留 jar 内的原生 HTML/CSS/JS 网页

## 目录结构

```
family-ledger/
├── ledger-uniapp/   uni-app 客户端（H5 / 微信小程序 / App）
├── ledger-common/   统一响应、异常、JWT 工具、租户上下文
├── ledger-api/      模块间 DTO（拆微服务时直接复用）
└── ledger-app/
    ├── src/main/resources/
    │   ├── static/          原网页（index.html / css / js）
    │   ├── db/schema.sql    建表脚本
    │   └── application.yml  配置
    └── src/main/java/com/family/ledger/app
        ├── config/        MyBatis-Plus 租户插件、Security、JWT
        ├── support/       BaseEntity（family_id、审计字段、逻辑删除）
        ├── auth/          注册登录、用户表
        ├── family/        创建/加入/切换家庭、成员管理
        ├── ledger/        账户、分类、新家庭默认数据
        ├── transaction/   记一笔、流水、余额联动、多币种
        ├── aa/            AA 分摊、净额结算
        ├── budget/        月度预算与进度
        ├── report/        收支总览、趋势、对账、CSV 导出
        ├── backup/        家庭数据 JSON 备份 / 整库 mysqldump
        ├── recurring/     周期记账
        ├── notification/  站内消息
        └── ai/            一句话 / 小票记账（只出草稿，不写库）
```

## 配置说明

`application.yml` 支持环境变量覆盖。**生产务必** `--spring.profiles.active=prod`，并注入下方必填项。

| 变量 | 说明 | 默认值 |
|---|---|---|
| `DB_USER` / `DB_PASSWORD` | MySQL 账号（prod 必填） | 开发：root / 123456 |
| `DB_HOST` / `DB_PORT` / `DB_NAME` | 库地址（prod） | localhost / 3306 / family_ledger |
| `JWT_SECRET` | JWT 密钥（≥32 字符；prod 必填且禁默认值） | 仅开发默认 |
| `JWT_EXPIRE_HOURS` | Token 有效期小时 | 开发 24 / prod 12 |
| `CORS_ORIGINS` | 允许的前端源，逗号分隔 | 开发 `*`；prod 请显式配置 |
| `REDIS_HOST` | Redis（可选，当前限流为进程内） | localhost |
| `SERVER_PORT` | 端口（本仓库演示常用 8090） | 8080 |
| `DEEPSEEK_API_KEY` | 一句话记账模型密钥 | 空（**空时自动降级本地规则解析，仍可用**） |
| `DEEPSEEK_BASE_URL` / `DEEPSEEK_MODEL` / `DEEPSEEK_TIMEOUT` | 模型接口 | DeepSeek 默认 |
| `BUDGET_BLOCK_EXCEEDED` | 预算超支是否硬拦截 | `true`（改 false 则只提醒不拦截） |
| `APP_SECURITY_HARDEN` | 安全加固开关（prod 自动开） | `false` |
| `DB_BACKUP_ENABLED` | 整库 mysqldump 定时备份 | 开发 `false` / prod `true` |
| `DB_BACKUP_DIR` | 备份目录 | `./data/db-backup` |
| `DB_BACKUP_CRON` | 备份 cron（Spring） | `0 0 3 * * ?`（每天 03:00） |
| `DB_BACKUP_RETENTION_DAYS` | 保留天数 | 开发 7 / prod 14 |
| `MYSQLDUMP_PATH` | mysqldump 可执行文件 | `mysqldump`（Windows 可写绝对路径） |

### 启用一句话记账

用 DeepSeek（兼容 OpenAI 接口），把 Key 注入环境变量后启动：

```bash
DEEPSEEK_API_KEY="sk-你的key" bash start-with-ai.sh
```

然后在「记一笔」页点「✨ 说一句话，自动记账」，输入如"中午吃了35块火锅，微信付的"，系统解析成草稿，**你核对金额分类后**点保存才入库。AI 不直接写库，金额最终由人确认。

换成其他兼容 OpenAI 接口的模型（通义/智谱/OpenAI）只需改 `DEEPSEEK_BASE_URL` 和 `DEEPSEEK_MODEL`。

## 接口一览

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/register` | 注册 |
| POST | `/api/auth/login` | 登录，返回 JWT |
| POST | `/api/family/create` | 创建家庭（可无家庭状态调用），返回家庭信息 + 新 JWT |
| POST | `/api/family/join` | 邀请码加入家庭，返回家庭信息 + 新 JWT |
| GET | `/api/family/info` | 当前家庭信息（名称/邀请码/成员数） |
| GET | `/api/family/members` | 家庭成员列表 |
| GET | `/api/family/list` | 我加入的家庭列表（含当前标记） |
| POST | `/api/family/switch` | 切换当前家庭，返回新 JWT |
| PUT | `/api/family/members/{userId}/role` | 任命/撤销管理员 `{role:ADMIN\|MEMBER}` |
| DELETE | `/api/family/members/{userId}` | 踢出成员 |
| POST | `/api/family/leave` | 退出当前家庭（户主需先转让） |
| POST | `/api/family/transfer-owner` | 转让户主 `{userId}` |
| GET/POST | `/api/ledger/accounts` | 账户列表 / 新建（列表支持 `includeArchived=true`） |
| PUT/DELETE | `/api/ledger/accounts/{id}` | 改名/图标/归档 / 删除（有余额或流水不可删） |
| GET/POST | `/api/ledger/categories` | 分类列表 / 新建（列表支持 `type`、`includeArchived`） |
| PUT/DELETE | `/api/ledger/categories/{id}` | 改名/图标/归档 / 删除（预置或被引用的不可删） |
| POST | `/api/transactions` | 记一笔（支持 `shareUserIds` AA、多币种字段） |
| PUT | `/api/transactions/{id}` | 编辑账单（余额自动重放） |
| GET | `/api/transactions` | 流水分页查询 |
| DELETE | `/api/transactions/{id}` | 删除账单（余额回滚） |
| POST/GET | `/api/budgets` | 设置 / 查看预算（实时进度，超支可拦截） |
| GET | `/api/reports/overview` | 月度报表（成员榜收支双向） |
| GET | `/api/reports/trend` | 近 N 月趋势 |
| GET | `/api/reports/reconcile` | 账户余额对账 |
| GET | `/api/reports/export?month=yyyy-MM` | 导出月度流水 CSV（需 Header `Authorization`，勿把 token 放进 URL） |
| GET | `/api/aa/summary` | AA 净额 + 最少转账方案 |
| POST | `/api/aa/settle` | 记录一笔还款 |
| GET | `/api/aa/settlements` | 结算历史 |
| GET | `/api/aa/shares/{txId}` | 某笔账单的分摊明细 |
| POST | `/api/ai/parse-text` | 一句话 → 账单草稿（支持转账；无 Key 本地降级，不写库） |
| POST | `/api/admin/db-backup/run` | 立即整库 mysqldump（仅户主，限流） |
| GET | `/api/admin/db-backup/list` | 列出本地 `.sql.gz` 备份（仅户主） |

调用非 auth 接口时在 Header 带 `Authorization: Bearer <token>`。

## 核心设计

**1. 数据隔离**：所有业务表带 `family_id`，MyBatis-Plus 租户插件自动注入过滤条件。金额一律 BIGINT 存「分」，杜绝浮点误差。JWT 过滤器解析 token 后会再查一次 `family_member`；成员已失效则清空 `fid`，避免旧 token 越权。

**2. 受控的租户旁路**（`@InterceptorIgnore(tenantLine="true")`）：邀请码查询、创建家庭、登录角色查询、成员恢复。均带明确入参限定，禁止无条件全表扫描。

**3. 预算实时聚合**：`spentCent` 存储层保留但不再作为计算依据，查询时从账单实时 SUM。补记/删除账单都能正确反映。

**4. 创建家庭重建上下文**：create/join 时临时把 `TenantContext` 切到目标家庭，操作完恢复原上下文；接口同时返回新 JWT，前端直接换会话。

**5. 微服务演进**：DTO 放 ledger-api，模块间只通过接口调用。拆服务顺序建议：auth → ledger → report，最后补 Nacos/Gateway。

## 测试

```bash
mvn test
```

用 H2 内存库，约 17 个用例（4 个测试类）：Spring 上下文、核心流程（注册登录 / 建家庭 / 账户分类 / 记账 / 预算 / 报表）、增强能力（AA / 多家庭等）、备份解析。**不需要 MySQL**。

另已通过真实 MySQL 端到端验证（注册→建家庭→默认数据→记账→报表→预算→删除→余额回滚），全部通过。

## 上线部署清单

### 1. 准备数据库（MySQL 8.0）

```bash
# 全新安装：schema.sql 自带 CREATE DATABASE 与全部 11 张表，可直接导入空实例
mysql -uroot -p < ledger-app/src/main/resources/db/schema.sql
# 旧库升级（幂等可重跑）：
mysql -uroot -p < ledger-app/src/main/resources/db/migration-1.1.sql
```

建议为应用建独立账号并只授权本库：

```sql
CREATE USER 'ledger'@'%' IDENTIFIED BY '强密码';
GRANT ALL PRIVILEGES ON family_ledger.* TO 'ledger'@'%';
FLUSH PRIVILEGES;
```

### 2. 配置环境变量

复制 `.env.example` 为 `.env.production`，填写真实值。**必填**：`JWT_SECRET`（≥32 位随机串）、`CORS_ORIGINS`（前端域名，禁 `*`）、`DB_USER`/`DB_PASSWORD`。生成密钥：

```bash
openssl rand -hex 32
```

密钥只放 `.env.production`（已加入 `.gitignore`），禁止写入代码或提交版本库。

### 3. 构建后端与前端

```bash
# 后端 jar
mvn clean package -DskipTests

# 前端（npm scripts 已固化输入目录；脚本从 .env.production 读取地址）
bash build-h5.sh     # Windows 用 构建H5.bat
# 或手动：cd ledger-uniapp && VITE_API_BASE_URL=https://api.yourdomain.com npm run build:h5
# 前端产物 dist/build/h5
```

### 4. 启动

```bash
bash start-prod.sh          # Linux / macOS / Git Bash
```

Windows 双击 `启动生产版.bat`。两者都会读取 `.env.production` 并以 `--spring.profiles.active=prod` 启动。启动时会执行安全门禁校验：弱 JWT 密钥或 `CORS_ORIGINS=*` 会**直接拒绝启动**。

### 5. 验证

- 后端：`curl http://<服务器>:8090/api/family/info` 返回 401（说明鉴权生效、服务正常）
- 前端：部署 `dist/build/h5` 到静态服务器，打开页面能注册/登录并记账
- Swagger 在 prod 下已关闭，属预期行为

## 权限与防护（已落地）

| 能力 | 规则 |
|---|---|
| 角色 | MEMBER 可记账；删他人账单 / 设预算 / 看邀请码需 OWNER 或 ADMIN |
| 余额 | 非信用卡支出/转出不可透支 |
| 限流 | 注册 / 登录 / 加入家庭 / AI 解析进程内滑动窗口 |
| 会话 | JWT 默认 24h（prod 12h）；过滤器实时校验成员 |
| 整库备份 | mysqldump + gzip；定时任务可关；手动触发需户主 |

## 整库定时备份

与「设置页家庭 JSON 导出」不同：JSON 是单家庭业务迁移；整库备份覆盖全部表（含用户），用于机器故障恢复。

**启用（需本机安装 MySQL 客户端工具）：**

```bash
export DB_BACKUP_ENABLED=true
# Windows 示例：
# set MYSQLDUMP_PATH=C:\Program Files\MySQL\MySQL Server 8.0\bin\mysqldump.exe
java -jar ledger-app/target/ledger-app-0.0.1-SNAPSHOT.jar
```

- 定时：默认每天 03:00；文件形如 `family_ledger_yyyyMMdd_HHmmss.sql.gz`
- 手动：户主调用 `POST /api/admin/db-backup/run`；列表 `GET /api/admin/db-backup/list`
- 备份含 `password_hash`，目录已进 `.gitignore`，勿提交、勿对公网开放下载

**恢复（应用外操作，无自动一键恢复）：**

```bash
# 1. 停应用
# 2. 解压并导入（会覆盖目标库数据，先确认库名）
gunzip -c data/db-backup/family_ledger_20260101_030000.sql.gz | mysql -u$DB_USER -p$DB_PASSWORD family_ledger
# Windows 可用 Git Bash，或先 gunzip 再 mysql < file.sql
# 3. 再启动应用
```

## dev / prod 差异

| 项 | dev | prod（`application-prod.yml`） |
|---|---|---|
| JWT 密钥 | 可有开发默认 | 缺省或弱密钥则**拒绝启动** |
| MySQL | 本地 root | 必填 `DB_USER`/`DB_PASSWORD`，默认 SSL |
| SQL 日志 | StdOutImpl | NoLogging |
| CORS | `*` | `CORS_ORIGINS` 显式域名 |
| Swagger | 开启 | 关闭 |
| 整库备份 | 默认关 | 默认开（可 `DB_BACKUP_ENABLED=false`） |

## 常见坑

1. **新用户登录后 `familyId` 为空**：正常（还没建/加家庭）。前端创建/加入家庭后会用接口返回的新 JWT 刷新会话。
2. **8080 端口冲突**：本机 8080 有其他服务，用 `--server.port=8090` 指定端口。
3. **组件扫描**：启动类用 `scanBasePackages = "com.family.ledger"`，确保扫描到 common 模块的全局异常处理器，否则业务异常会返回 500 而非错误码。
4. **`month` 关键字**：H2 中是关键字，测试配置已用 `NON_KEYWORDS=MONTH`；MySQL 无需处理。
5. **Lombok 不生效**：父 pom 已配置 `annotationProcessorPaths`，新增模块时不要覆盖。
6. **支出被 5001 拦截**：预算硬拦截默认开启。若记支出被拦，可调大该分类预算、设 `BUDGET_BLOCK_EXCEEDED=false` 改为只提醒，或新建家庭重新开始。
7. **删除账户/分类报 4005**：有余额或账单引用的记录不能删，请改用归档（PUT 传 `archived:true`），历史账实不会丢。
8. **旧库升级**：从旧版 schema 升级务必先跑 `db/migration-1.1.sql`（幂等），否则新列/新表缺失会导致 500。
