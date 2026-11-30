import { BASE_URL, API_PREFIX } from './config.js'
import { getToken, clearSession } from './util.js'

/** 防止并发 401 时重复跳转登录页 */
let redirecting = false

function goLogin() {
  if (redirecting) return
  redirecting = true
  clearSession()
  uni.reLaunch({
    url: '/pages/login/login',
    complete: () => {
      setTimeout(() => {
        redirecting = false
      }, 800)
    }
  })
}

/**
 * 统一请求封装
 * @param {string} path  接口路径，如 '/auth/login'
 * @param {object} options { method, data, loading, silent }
 * @returns {Promise<any>} 直接 resolve 业务数据（result.data）
 */
export function request(path, options = {}) {
  const { method = 'GET', data = {}, loading = false, silent = false } = options
  const token = getToken()

  if (loading) {
    uni.showLoading({ title: '加载中', mask: true })
  }

  return new Promise((resolve, reject) => {
    uni.request({
      url: BASE_URL + API_PREFIX + path,
      method,
      data,
      timeout: 20000,
      header: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: 'Bearer ' + token } : {})
      },
      success: (res) => {
        const body = res.data
        const status = res.statusCode

        // HTTP 层失败
        if (status === 403) {
          reject(new Error('登录已失效，请重新登录'))
          goLogin()
          return
        }
        if (status === 401) {
          reject(new Error('未登录'))
          goLogin()
          return
        }
        if (status >= 500) {
          reject(new Error('服务器异常（' + status + '）'))
          return
        }

        // 响应不是标准结构（如网关错误页）
        if (!body || typeof body !== 'object' || typeof body.code === 'undefined') {
          reject(new Error('服务返回异常，请检查后端是否正常'))
          return
        }

        if (body.code !== 0) {
          if (body.code === 2001) {
            reject(new Error('登录已过期，请重新登录'))
            goLogin()
            return
          }
          reject(new Error(body.message || '操作失败'))
          return
        }

        resolve(body.data)
      },
      fail: (err) => {
        const msg = (err && err.errMsg) || ''
        if (msg.indexOf('timeout') >= 0) {
          reject(new Error('请求超时，请检查网络'))
        } else {
          reject(new Error('连不上服务器：' + BASE_URL))
        }
      },
      complete: () => {
        if (loading) uni.hideLoading()
      }
    })
  })
}

/** 统一错误提示 */
export function showError(e) {
  const msg = (e && e.message) || '操作失败'
  uni.showToast({ title: msg, icon: 'none', duration: 2500 })
}

export default request
