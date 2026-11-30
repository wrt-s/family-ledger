<script>
import { getToken, getUser, applyNavTheme } from './common/util.js'

export default {
  onLaunch() {
    console.log('[家庭账本] App Launch')
    const token = getToken()
    const user = getUser()
    if (token && user) {
      console.log('[家庭账本] 已有登录态，用户:', user.nickname || user.username)
    }
  },
  onShow() {
    console.log('[家庭账本] App Show')
    applyNavTheme()
  },
  onHide() {
    console.log('[家庭账本] App Hide')
  }
}
</script>

<style>
/* ============================================================
   家庭账本 · 全局设计系统（暖色手账风）
   米色纸感底 / 赤陶橙强调 / 圆角卡片 / 温和分层阴影
   亮色 / 暗色双主题，通过 CSS 变量继承到所有页面
   ==================================================== */

/* ---------- 亮色令牌（暖色手账） ---------- */
page, .page {
  --primary: #c2703f;
  --primary-2: #d98a5a;
  --primary-dark: #a85a30;
  --primary-light: #fdeee6;
  --grad: linear-gradient(135deg, #c2703f 0%, #d98a5a 100%);

  --expense: #c2703f;
  --expense-soft: #fdeee6;
  --income: #5c8a5a;
  --income-soft: #eaf3ea;
  --transfer: #c9a227;
  --transfer-soft: #f6f1e0;

  --bg: #f7f1e8;
  --card: #fffdf9;
  --card-soft: #fdf8ef;
  --text: #3d3229;
  --text-sub: #a3947e;
  --border: #efe4d3;
  --track: #f3ebdd;

  --shadow-sm: 0 4rpx 16rpx rgba(146, 120, 85, 0.05);
  --shadow: 0 8rpx 30rpx rgba(146, 120, 85, 0.08);
  --shadow-lg: 0 20rpx 50rpx rgba(146, 120, 85, 0.15);

  background-color: var(--bg);
  color: var(--text);
  font-size: 28rpx;
  font-family: -apple-system, BlinkMacSystemFont, 'Helvetica Neue', Helvetica, 'PingFang SC', 'Microsoft YaHei', sans-serif;
}

/* ---------- 暗色令牌（暖褐手账） ---------- */
.page.theme-dark {
  --primary: #e59a68;
  --primary-2: #e8a87c;
  --primary-dark: #c2703f;
  --primary-light: #3a2a22;
  --grad: linear-gradient(135deg, #c2703f 0%, #d98a5a 100%);

  --expense: #e59a68;
  --expense-soft: #3a2a22;
  --income: #7fb078;
  --income-soft: #21342a;
  --transfer: #d4b256;
  --transfer-soft: #332d1c;

  --bg: #191512;
  --card: #221c17;
  --card-soft: #2b241d;
  --text: #f2e8d8;
  --text-sub: #9c8d7b;
  --border: #33291f;
  --track: #2c231b;

  --shadow-sm: 0 4rpx 16rpx rgba(0, 0, 0, 0.2);
  --shadow: 0 8rpx 30rpx rgba(0, 0, 0, 0.35);
  --shadow-lg: 0 20rpx 50rpx rgba(0, 0, 0, 0.5);

  background-color: var(--bg);
  color: var(--text);
}

/* 注：page 根背景由 util.js 的 applyNavTheme() 在各页面 onShow 时同步，
   避免依赖兼容性差的 :has() 选择器 */

/* H5 下 uni-page-body 默认可能带白底，透明化后由页面根 .page 背景接管，
   防止状态栏 / 下拉区域与暖色页面之间出现白缝 */
uni-page-body {
  background: transparent;
}

view, text, input, textarea, button, scroll-view {
  box-sizing: border-box;
}

/* ---------- 全局页面容器：光斑背景 ---------- */
.page {
  min-height: 100vh;
  position: relative;
  /* 基础顶部留白，避免首卡片紧贴/压住原生导航栏；
     各页面自己的 scoped .page padding-top 会覆盖此值 */
  padding-top: 20rpx;
}
/* 顶部柔光装饰（不拦截点击） */
.page::before {
  content: '';
  position: fixed;
  top: -240rpx;
  left: -160rpx;
  width: 640rpx;
  height: 640rpx;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(194, 112, 63, 0.10) 0%, rgba(194, 112, 63, 0) 70%);
  pointer-events: none;
  z-index: 0;
}

/* ---------- 卡片 ---------- */
.card {
  background: var(--card);
  border-radius: 28rpx;
  padding: 30rpx;
  margin: 0 24rpx 24rpx;
  box-shadow: var(--shadow);
  position: relative;
  z-index: 1;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 24rpx;
}

.card-title {
  font-size: 30rpx;
  font-weight: 700;
  color: var(--text);
  position: relative;
  padding-left: 20rpx;
}

.card-title::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 8rpx;
  height: 30rpx;
  border-radius: 8rpx;
  background: var(--grad);
}

.card-link {
  font-size: 24rpx;
  color: var(--primary);
  font-weight: 600;
}

/* ---------- 颜色语义 ---------- */
.c-expense { color: var(--expense); }
.c-income { color: var(--income); }
.c-sub { color: var(--text-sub); }
.c-primary { color: var(--primary); }

/* ---------- 按钮 ---------- */
.btn-primary {
  background: var(--grad);
  color: #fffdf9;
  font-size: 30rpx;
  font-weight: 600;
  border-radius: 100rpx;
  height: 92rpx;
  line-height: 92rpx;
  text-align: center;
  border: none;
  box-shadow: 0 12rpx 28rpx rgba(194, 112, 63, 0.28);
  letter-spacing: 1rpx;
  transition: transform 0.18s ease, box-shadow 0.18s ease;
}

.btn-primary::after { border: none; }

.btn-primary:active {
  transform: scale(0.97);
}

.btn-primary[disabled] {
  opacity: 0.55;
  color: #fffdf9;
  background: linear-gradient(135deg, #d98a5a, #c2703f);
  box-shadow: none;
}

.btn-ghost {
  background: var(--card);
  color: var(--text);
  font-size: 28rpx;
  border: 1rpx solid var(--border);
  border-radius: 100rpx;
  height: 84rpx;
  line-height: 82rpx;
  text-align: center;
}

.btn-ghost::after { border: none; }

/* ---------- 表单 ---------- */
.field {
  margin-bottom: 26rpx;
}

.field-label {
  display: block;
  font-size: 24rpx;
  color: var(--text-sub);
  font-weight: 600;
  margin-bottom: 14rpx;
}

.input-box {
  background: var(--card-soft);
  border: 1rpx solid var(--border);
  border-radius: 16rpx;
  height: 92rpx;
  line-height: 92rpx;
  padding: 0 26rpx;
  font-size: 28rpx;
  color: var(--text);
  width: 100%;
  transition: border-color 0.2s ease;
}

.textarea-box {
  background: var(--card-soft);
  border: 1rpx solid var(--border);
  border-radius: 16rpx;
  padding: 22rpx 26rpx;
  font-size: 28rpx;
  color: var(--text);
  width: 100%;
  min-height: 180rpx;
}

/* ---------- 空状态 / 加载 ---------- */
.empty {
  text-align: center;
  color: var(--text-sub);
  font-size: 26rpx;
  padding: 60rpx 0;
}

.loading-box {
  text-align: center;
  color: var(--text-sub);
  font-size: 26rpx;
  padding: 60rpx 0;
}

/* ---------- 通用列表行 ---------- */
.row-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 24rpx 0;
  border-bottom: 1rpx solid var(--border);
}

.row-item:last-child { border-bottom: none; }

/* ---------- 标签 ---------- */
.tag {
  font-size: 22rpx;
  padding: 4rpx 14rpx;
  border-radius: 100rpx;
  background: var(--primary-light);
  color: var(--primary);
}

/* ---------- 通用进度条 ---------- */
.bar-track {
  height: 14rpx;
  background: var(--track);
  border-radius: 100rpx;
  overflow: hidden;
  margin: 12rpx 0 8rpx;
}

.bar-fill {
  height: 100%;
  border-radius: 100rpx;
  background: var(--grad);
}

/* ---------- 提示文字 ---------- */
.tip {
  text-align: center;
  font-size: 21rpx;
  color: var(--text-sub);
  padding: 12rpx 48rpx;
  line-height: 1.6;
}

/* ---------- Toast ---------- */
.toast {
  background: var(--text);
  color: var(--bg);
}

/* ---------- 原生顶栏统一：暖赤陶（与手账风一致） ----------
   仅二级页面（family/notification/budget 等）仍用原生导航栏，
   tab 页已用 navigationStyle:custom，不受此处影响 */
uni-page-head > .uni-page-head {
  background-image: none !important;
  background-color: #c2703f !important;
  box-shadow: 0 2px 12px rgba(194, 112, 63, 0.22) !important;
}
uni-page-head .uni-page-head__title {
  font-weight: 700 !important;
  letter-spacing: 1rpx !important;
  color: #fff !important;
}
uni-page-head uni-icon,
uni-page-head .uni-page-head-hd uni-icon {
  color: #fff !important;
}
</style>
