/* ==================== 本地存储 & 格式化工具 ==================== */

const TOKEN_KEY = 'fl_token'
const USER_KEY = 'fl_user'
const FAMILY_KEY = 'fl_family'
const THEME_KEY = 'fl_theme'

export function getToken() {
  try {
    return uni.getStorageSync(TOKEN_KEY) || ''
  } catch (e) {
    return ''
  }
}

export function setToken(token) {
  uni.setStorageSync(TOKEN_KEY, token || '')
}

export function getUser() {
  try {
    const raw = uni.getStorageSync(USER_KEY)
    return raw ? JSON.parse(raw) : null
  } catch (e) {
    return null
  }
}

export function setUser(user) {
  uni.setStorageSync(USER_KEY, JSON.stringify(user || {}))
}

export function getFamily() {
  try {
    const raw = uni.getStorageSync(FAMILY_KEY)
    return raw ? JSON.parse(raw) : null
  } catch (e) {
    return null
  }
}

export function setFamily(family) {
  uni.setStorageSync(FAMILY_KEY, JSON.stringify(family || {}))
}

export function clearSession() {
  uni.removeStorageSync(TOKEN_KEY)
  uni.removeStorageSync(USER_KEY)
  uni.removeStorageSync(FAMILY_KEY)
  try { uni.removeStorageSync('fl_pwd') } catch (e) {}
}

/**
 * 用登录 / 创建家庭 / 加入 / 切换家庭等接口返回的会话字段刷新本地状态。
 * 兼容 LoginResponse 与带 token 的 FamilyVO，不再依赖本地存明文密码。
 */
export function applySession(data, fallback = {}) {
  if (!data || !data.token) {
    throw new Error('会话刷新失败：接口未返回 token')
  }
  setToken(data.token)
  const prev = getUser() || {}
  setUser({
    userId: data.userId != null ? data.userId : prev.userId,
    username: data.username || fallback.username || prev.username,
    nickname: data.nickname || fallback.nickname || prev.nickname,
    familyId: data.familyId != null ? data.familyId : (data.id != null ? data.id : null),
    role: data.role || prev.role || null,
    avatar: data.avatar != null ? data.avatar : (prev.avatar || '')
  })
  if (data.id != null || data.name) {
    setFamily({
      id: data.id,
      name: data.name,
      inviteCode: data.inviteCode,
      memberCount: data.memberCount,
      createdAt: data.createdAt
    })
  }
  return getUser()
}

/* ---------- 格式化 ---------- */

/** 分 → ¥1,234.56 */
export function fmtCent(cent) {
  const n = Number(cent || 0) / 100
  return '¥' + n.toFixed(2)
}

/** 分 → 不带符号的金额数字 */
export function centToYuan(cent) {
  return (Number(cent || 0) / 100).toFixed(2)
}

/** 元 → 分（避免浮点误差） */
export function yuanToCent(yuan) {
  return Math.round(Number(yuan || 0) * 100)
}

/** 今天 yyyy-MM-dd */
export function today() {
  const d = new Date()
  return formatDate(d)
}

/** Date → yyyy-MM-dd */
export function formatDate(d) {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

/** 当前月 yyyy-MM */
export function currentMonth() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}

/** 月份加减：shiftMonth('2026-11', -1) → '2026-10' */
export function shiftMonth(month, delta) {
  const [y, m] = String(month).split('-').map(Number)
  const d = new Date(y, m - 1 + delta, 1)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}

/** '2026-11' → '2026 年 11 月' */
export function monthLabel(month) {
  const [y, m] = String(month).split('-')
  return `${y} 年 ${Number(m)} 月`
}

/** 统一提示 */
export function toast(title, icon = 'none') {
  uni.showToast({ title: String(title || ''), icon, duration: 2200 })
}

/** 长文本截断 */
export function textLimit(s, len = 12) {
  const str = String(s == null ? '' : s)
  return str.length > len ? str.slice(0, len) + '…' : str
}

/** 确认弹窗：返回 Promise<boolean> */
export function confirmModal(title, content, confirmText = '确定') {
  return new Promise((resolve) => {
    uni.showModal({
      title,
      content,
      confirmText,
      confirmColor: '#c2703f',
      success: (res) => resolve(!!res.confirm),
      fail: () => resolve(false)
    })
  })
}

/* ---------- 以下来自 Vite 版工具层（合并后新增） ---------- */

/** '2026-11' 且今天是该月则返回今天，否则返回月初 */
export function defaultDate(month) {
  const t = today()
  return t.startsWith(month) ? t : `${month}-01`
}

/** 兼容 LocalDate 数组 [2026,11,25] / 字符串 → 'yyyy-MM-dd' */
export function asDate(value) {
  if (!value) return ''
  if (Array.isArray(value)) {
    const [y, m, d] = value
    return `${y}-${String(m).padStart(2, '0')}-${String(d).padStart(2, '0')}`
  }
  return String(value).slice(0, 10)
}

/** 跨类型 ID 比较（number / string 混用安全） */
export function sameId(a, b) {
  return a != null && b != null && String(a) === String(b)
}

const ROLE_MAP = { OWNER: '户主', ADMIN: '管理员', MEMBER: '成员' }
export function roleName(role) {
  return ROLE_MAP[role] || '成员'
}

export const CHART_COLORS = ['#c2703f', '#5c8a5a', '#c9a227', '#b45c3a', '#d98a5a', '#8c6b5d', '#a9714b', '#7ba86f', '#d4b256', '#e8a87c']

/** 智能提示：长文本用弹窗展示，短的用 toast */
export function toastSmart(message, type = '') {
  const title = String(message || '操作失败')
  if (type !== 'success' && title.length > 14) {
    uni.showModal({ title: '提示', content: title, showCancel: false })
    return
  }
  toast(title, type === 'success' ? 'success' : 'none')
}

/* ==================== 主题切换 ==================== */

/** 当前是否暗色主题 */
export function isDarkTheme() {
  try { return uni.getStorageSync(THEME_KEY) === 'dark' } catch (e) { return false }
}

/** 切换主题，返回切换后的主题值 'dark' | 'light' */
export function toggleTheme() {
  const next = isDarkTheme() ? 'light' : 'dark'
  try { uni.setStorageSync(THEME_KEY, next) } catch (e) {}
  applyNavTheme()
  return next
}

/** 同步原生导航栏配色（H5 / App / 小程序）
 *  options.navBg    原生导航栏底色
 *  options.windowBg 窗口/页面外背景色（下拉露出区、H5 根背景）
 */
export function applyNavTheme(options = {}) {
  const dark = isDarkTheme()
  const navBg = options.navBg || (dark ? '#221c17' : '#c2703f')
  const winBg = options.windowBg || (dark ? '#191512' : '#f7f1e8')
  try {
    uni.setNavigationBarColor({
      frontColor: dark ? '#fffdf9' : '#000000',
      backgroundColor: navBg
    })
  } catch (e) {}
  // 窗口背景色（下拉露出区域），跨端支持
  try {
    uni.setBackgroundColor({ backgroundColor: winBg })
  } catch (e) {}
  // H5 端同步 document 根，防止页面外区域露白
  // #ifdef H5
  try {
    if (typeof document !== 'undefined' && document.documentElement) {
      document.documentElement.style.background = winBg
    }
  } catch (e) {}
  // #endif
}
