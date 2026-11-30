# 家庭账本 · uni-app 移动端（合并版）

这是家庭记账系统**唯一的 uni-app 前端工程**，用于打包 Android / iOS App，也可发布 H5 和微信小程序。后端是同级的 `D:\me\family-ledger`（Spring Boot），接口地址 `http://<局域网IP>:8090/api`。

> 本工程由原 HBuilderX 版（A）与 Vite 版（B）合并而来：**保留了 HBuilderX 免 npm、可直接打包的工程形态和全部美化页面**，同时吸收了 Vite 版的完整接口层、共享组件和工具能力，并补齐了 AA 结算、家庭成员管理、账单编辑、账户对账等前端入口。Vite 版 `D:\me\family-ledger\ledger-uniapp` 已删除，不要再用。

---

## 一、在 HBuilderX 里打开

**打开这个目录**（含 `pages.json` 和 `manifest.json` 的那一层）：

```
D:\me\family-ledger-uniapp
```

HBuilderX 菜单：`文件 → 打开目录`，选上面这个路径。左侧项目树应能看到 `pages.json`、`manifest.json`、`App.vue`、`pages/`、`common/`、`components/`。

> 不要打开 `ledger-app` 或 `family-ledger` 根目录，那些是 Java 工程。

---

## 二、改后端地址

打开 `common/config.js`：

```js
const LAN_IP = '192.168.1.41'   // 你电脑的局域网 IP
const PORT = '8090'
```

| 运行方式 | 用的地址 | 说明 |
|---|---|---|
| 运行到浏览器（H5） | `http://localhost:8090` | 代码里已做平台判断，不用改 |
| 运行到手机 / 模拟器 | `http://192.168.1.41:8090` | 手机必须和电脑在同一 WiFi |

换网络后执行 `ipconfig` 查新的 IPv4 地址，改 `LAN_IP` 即可。

---

## 三、启动后端

```bash
cd D:\me\family-ledger
java -jar ledger-app/target/ledger-app-0.0.1-SNAPSHOT.jar --server.port=8090
```

带 AI 一句话记账功能需要注入 Key（不配也能用，会自动降级本地规则解析）：

```bash
DEEPSEEK_API_KEY="sk-你的key" java -jar ledger-app/target/ledger-app-0.0.1-SNAPSHOT.jar --server.port=8090
```

验证：浏览器打开 `http://localhost:8090/` 能看到网页版账本即正常。

---

## 四、运行到手机 / 打包 App

1. 手机和电脑连**同一 WiFi**，手机开 USB 调试并用数据线连电脑
2. HBuilderX：`运行 → 运行到手机或模拟器 → 运行到Android App基座`
3. 打包：`manifest.json` 可视化界面点「基础配置 → 重新获取」拿到 AppID（当前已有 `__UNI__64610E7`），然后 `发行 → 原生App-云打包`
4. Android 选「使用公共测试证书」即可打出可安装 APK，输出到 `unpackage/release/apk/`

**连不上后端排查顺序**：后端是否在跑 → 手机浏览器访问 `http://192.168.1.41:8090/` → Windows 防火墙放行 8090：

```cmd
netsh advfirewall firewall add rule name="FamilyLedger8090" dir=in action=allow protocol=TCP localport=8090
```

---

## 五、页面结构（12 个页面）

| 页面 | 路径 | 说明 |
|---|---|---|
| 登录/注册 | `pages/login/login` | 启动页，有登录态自动跳首页 |
| 创建/加入家庭 | `pages/family/family` | 建家庭后自动初始化 5 账户 + 14 分类 |
| 概览 | `pages/index/index` | 本月收支、分类占比、预算进度、最近账单（Tab） |
| 记一笔 | `pages/add/add` | 支出/收入/转账，**支出可选 AA 分摊成员**（Tab） |
| 一句话记账 | `pages/add/ai` | AI 解析成草稿，核对后保存 |
| 账单明细 | `pages/bill/bill` | 筛选、分页、**编辑（改金额/分类/账户/日期/备注）**、删除（Tab） |
| 报表分析 | `pages/report/report` | 6 月趋势、分类占比、收支双向成员榜（Tab） |
| 账户对账/导出 | `pages/report/reconcile` | 流水重算余额比对、月度 CSV 导出 |
| AA 结算 | `pages/aa/aa` | 成员净额、最少转账方案、还款记录 |
| 预算管理 | `pages/budget/budget` | 总/分类预算，实时聚合，超支拦截提示 |
| 家庭与成员管理 | `pages/family/manage` | 家庭列表/切换、任命撤销管理员、踢人、转让户主、退出 |
| 我的 | `pages/mine/mine` | 家庭信息、成员、账户分类管理、快捷入口（Tab） |

TabBar 5 个：概览 / 记一笔 / 明细 / 报表 / 我的。

---

## 六、代码结构（合并后）

```
family-ledger-uniapp/
├── pages.json              页面路由与 tabBar
├── manifest.json           App 打包配置（名称/版本/权限/AppID）
├── App.vue                 应用入口 + 全局设计系统（靛蓝渐变/卡片/按钮/表单）
├── main.js                 Vue3 入口
├── index.html              H5 宿主页
├── common/                 接口与工具（合并自两端）
│   ├── config.js           后端地址（改这里）
│   ├── request.js          uni.request 封装：token 注入、错误码、401 跳登录
│   ├── api.js              全部接口：认证/家庭/权限/账户分类/账单/预算/报表/AA/AI + CSV 导出
│   └── util.js             本地存储、金额日期格式化、弹窗、角色名等工具
├── components/             共享组件（来自 Vite 版，已适配）
│   ├── MonthBar.vue        月份切换
│   ├── TxRow.vue           账单行
│   ├── BudgetRow.vue       预算进度行
│   └── FormSheet.vue       底部弹窗表单
├── pages/                  12 个页面
└── static/                 静态资源
```

---

## 七、已对齐的后端能力

- **账单编辑**：`PUT /api/transactions/{id}`，回滚旧余额→落新数据→应用新余额，事务保证账实一致
- **账户/分类**：改名称/图标/排序、归档（`includeArchived` 参数）、未被引用时可删
- **预算拦截**：支出落库前校验，后端返回 5001 时前端统一弹窗提示。测试记账请调大预算或设 `BUDGET_BLOCK_EXCEEDED=false`（demo 账号历史预算已超）
- **家庭权限**：家庭列表/切换、任命撤销管理员、踢人、退出、转让户主；切换后自动重新登录换 JWT
- **AA 结算**：支出记账时选参与成员 → 后端生成分摊 → AA 页查看净额与转账方案 → 标记还款
- **账户对账**：按流水重算余额与账面比对，diff 应为 0；月度 CSV 导出带 BOM
- **多币种**：记账可填原币与汇率，`amountCent` 存折算后的人民币分
- **AI 一句话**：有 Key 走 DeepSeek，无 Key 自动降级本地规则解析（实测「35块」=3500 分）

---

## 八、设计说明

**金额一律以「分」为单位**：`util.js` 的 `yuanToCent` / `fmtCent` 负责换算，避免浮点误差。

**token 失效自动跳登录**：`request.js` 捕获业务码 2001、HTTP 401/403 后清空登录态并 `reLaunch` 到登录页。

**建家庭/切换家庭后要重新换 token**：JWT 里的 `familyId` / `role` 是登录时签发的。相关页面保存了密码（`fl_pwd`），操作后调用 `authApi.login` 换取新 token。

**图表不用第三方库**：环形图、柱状图用纯 CSS 实现，避免 echarts 在 App 端兼容问题。

**tabBar 只用文字**：无需图标资源，HBuilderX 不会因缺图报错。
