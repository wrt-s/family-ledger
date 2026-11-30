import { RELEASE_API_BASE } from './release-api-base.js'

/**
 * 后端服务地址
 *
 * 开发（运行到手机 / dev）：未配置发行地址时
 *   App → http://<LAN_IP>:8090
 *   H5  → http://localhost:8090
 *
 * 发行（云打包 / build）：
 *   优先 .env.production 的 VITE_API_BASE_URL
 *   否则用 release-api-base.js 的 RELEASE_API_BASE（勿把个人隧道写死进仓库）
 *
 * 勿用 typeof import.meta / try-catch 包 env：App 真机里会抛错并被误判成「未配置」，
 * 从而错误回退到局域网 IP。
 */

function trimBase(url) {
  return url ? String(url).replace(/\/+$/, '') : ''
}

const fromEnv = trimBase(import.meta.env.VITE_API_BASE_URL)
const CONFIGURED =
  fromEnv || (import.meta.env.PROD ? trimBase(RELEASE_API_BASE) : '')

/** 本机开发：真机调试时改成电脑当前 IPv4 */
const LAN_IP = '192.168.1.41'
const PORT = '8090'

let baseUrl = CONFIGURED || `http://${LAN_IP}:${PORT}`

// #ifdef H5
if (!CONFIGURED) baseUrl = `http://localhost:${PORT}`
// #endif

export const BASE_URL = baseUrl

/** API 前缀 */
export const API_PREFIX = '/api'
