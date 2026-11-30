/**
 * 发行 / 云打包用的 API 根地址兜底（不要带 /api 后缀）。
 *
 * 优先使用构建环境变量 VITE_API_BASE_URL（.env.production）。
 * HBuilder 云打包若读不到 env，再回退到这里。
 *
 * 正式上线请改成你的 HTTPS 域名，例如：
 *   export const RELEASE_API_BASE = 'https://api.example.com'
 * 本地未配置时保持空字符串，开发态会走 localhost / 局域网 IP。
 */
export const RELEASE_API_BASE = ''
