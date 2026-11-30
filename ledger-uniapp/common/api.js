import { request } from './request.js'
import { BASE_URL, API_PREFIX } from './config.js'
import { getToken } from './util.js'

/* ==================== 认证 ==================== */
export const authApi = {
  login: (username, password) =>
    request('/auth/login', { method: 'POST', data: { username, password } }),
  register: (username, password, nickname) =>
    request('/auth/register', { method: 'POST', data: { username, password, nickname } })
}

/* ==================== 家庭与权限 ==================== */
export const familyApi = {
  info: () => request('/family/info'),
  create: name => request('/family/create', { method: 'POST', data: { name } }),
  join: inviteCode => request('/family/join', { method: 'POST', data: { inviteCode } }),
  members: () => request('/family/members'),
  updateName: name => request('/family/name', { method: 'PUT', data: { name } }),

  /** 我的家庭列表 / 切换家庭（切换后后端返回新 JWT，需重新 setToken） */
  list: () => request('/family/list'),
  switch: familyId => request('/family/switch', { method: 'POST', data: { familyId } }),

  /** 角色与成员管理：仅户主可任命管理员 / 转让户主 */
  updateRole: (userId, role) => request(`/family/members/${userId}/role`, { method: 'PUT', data: { role } }),
  removeMember: userId => request(`/family/members/${userId}`, { method: 'DELETE' }),
  leave: () => request('/family/leave', { method: 'POST' }),
  transferOwner: userId => request('/family/transfer-owner', { method: 'POST', data: { userId } }),
  updateMyNickname: nickname => request('/family/my-nickname', { method: 'PUT', data: { nickname } }),
  resetInviteCode: () => request('/family/reset-invite', { method: 'POST' }),
  dissolve: () => request('/family/dissolve', { method: 'POST' })
}

/* ==================== 账户与分类（含改 / 归档 / 删） ==================== */
export const ledgerApi = {
  accounts: (includeArchived = false) => request(`/ledger/accounts?includeArchived=${includeArchived}`),
  categories: (type, includeArchived = false) =>
    request(`/ledger/categories?includeArchived=${includeArchived}${type ? '&type=' + type : ''}`),
  addAccount: payload => request('/ledger/accounts', { method: 'POST', data: payload }),
  updateAccount: (id, payload) => request(`/ledger/accounts/${id}`, { method: 'PUT', data: payload }),
  deleteAccount: id => request(`/ledger/accounts/${id}`, { method: 'DELETE' }),
  addCategory: payload => request('/ledger/categories', { method: 'POST', data: payload }),
  updateCategory: (id, payload) => request(`/ledger/categories/${id}`, { method: 'PUT', data: payload }),
  deleteCategory: id => request(`/ledger/categories/${id}`, { method: 'DELETE' })
}

/* ==================== 账单（含编辑 / AA 分摊 / 多币种） ==================== */
export const txApi = {
  create: payload => request('/transactions', { method: 'POST', data: payload }),
  update: (id, payload) => request(`/transactions/${id}`, { method: 'PUT', data: payload }),
  list: query => request('/transactions', { data: query }),
  remove: id => request(`/transactions/${id}`, { method: 'DELETE' })
}

/* ==================== 预算 ==================== */
export const budgetApi = {
  list: month => request('/budgets', { data: { month } }),
  set: payload => request('/budgets', { method: 'POST', data: payload })
}

/* ==================== 报表（含余额对账 / CSV 导出） ==================== */
export const reportApi = {
  overview: month => request('/reports/overview', { data: { month } }),
  trend: (months = 6) => request('/reports/trend', { data: { months } }),
  reconcile: () => request('/reports/reconcile')
}

/**
 * 带 Authorization 下载文件，避免把 JWT 塞进 URL。
 * H5 用 fetch + blob；App/小程序用 uni.downloadFile。
 * @returns {Promise<string>} H5 返回空字符串（已触发浏览器下载），其它端返回临时路径
 */
function downloadAuthorized(url, filename) {
  // #ifdef H5
  return fetch(url, {
    headers: { Authorization: 'Bearer ' + getToken() }
  }).then(async res => {
    if (!res.ok) throw new Error('导出失败（' + res.status + '）')
    const blob = await res.blob()
    const objectUrl = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = objectUrl
    a.download = filename || 'download'
    document.body.appendChild(a)
    a.click()
    a.remove()
    setTimeout(() => URL.revokeObjectURL(objectUrl), 1500)
    return ''
  })
  // #endif
  // #ifndef H5
  return new Promise((resolve, reject) => {
    uni.downloadFile({
      url,
      header: { Authorization: 'Bearer ' + getToken() },
      success: res => {
        if (res.statusCode === 200) resolve(res.tempFilePath)
        else reject(new Error('导出失败（' + res.statusCode + '）'))
      },
      fail: () => reject(new Error('导出失败，请检查网络'))
    })
  })
  // #endif
}

/**
 * 导出月度流水 CSV。后端返回二进制流，不能用普通 request（它按 JSON 解析）。
 * @returns {Promise<string>} 本地临时文件路径（H5 为空）
 */
export function exportCsv(month) {
  const url = `${BASE_URL}${API_PREFIX}/reports/export?month=${encodeURIComponent(month)}`
  return downloadAuthorized(url, `ledger-${month}.csv`)
}

/** 导出家庭备份 JSON */
export function exportBackupFile() {
  const url = `${BASE_URL}${API_PREFIX}/backup/export`
  return downloadAuthorized(url, `family-ledger-backup.json`)
}

/* ==================== 消息通知 ==================== */
export const notificationApi = {
  list: () => request('/notifications'),
  unreadCount: () => request('/notifications/unread-count'),
  markRead: id => request(`/notifications/${id}/read`, { method: 'POST' }),
  readAll: () => request('/notifications/read-all', { method: 'POST' })
}

/* ==================== 周期记账 ==================== */
export const recurringApi = {
  list: () => request('/recurring'),
  create: payload => request('/recurring', { method: 'POST', data: payload }),
  update: (id, payload) => request(`/recurring/${id}`, { method: 'PUT', data: payload }),
  toggle: id => request(`/recurring/${id}/toggle`, { method: 'POST' }),
  remove: id => request(`/recurring/${id}`, { method: 'DELETE' }),
  generate: () => request('/recurring/generate', { method: 'POST' })
}

/* ==================== 数据备份与恢复 ==================== */
export const backupApi = {
  exportData: () => exportBackupFile(),
  importData: data => request('/backup/import', { method: 'POST', data })
}

/* ==================== AA 结算 ==================== */
export const aaApi = {
  summary: () => request('/aa/summary'),
  settle: payload => request('/aa/settle', { method: 'POST', data: payload }),
  history: () => request('/aa/settlements'),
  shares: txId => request(`/aa/shares/${txId}`)
}

/* ==================== AI 智能记账（文字 + 小票） ==================== */
/* ==================== 当前用户资料 ==================== */
export const userApi = {
  updateAvatar: imageBase64 => request('/user/avatar', { method: 'PUT', data: { imageBase64 } })
}

/* ==================== AI 智能记账（文字 + 小票） ==================== */
export const aiApi = {
  parseText: text => request('/ai/parse-text', { method: 'POST', data: { text } }),
  /** 小票识别：传 base64 图片（不带 data: 前缀也可以），后端自动规范化 */
  parseImage: (image, remark) => request('/ai/parse-image', { method: 'POST', data: { image, remark } })
}
