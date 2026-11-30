/**
 * uni-app CLI 启动器
 *
 * 项目是扁平结构（没有 src/ 目录），uni CLI 默认会去找 src/manifest.json，
 * 直接运行 `npm run dev:h5` 会报 ENOENT。这里在 CLI 启动前注入 UNI_INPUT_DIR=.，
 * 保证从 IDEA / 终端 / 构建脚本等任何入口启动都不用手动配环境变量。
 *
 * 同时强制使用项目本地的 uni CLI，避免 IDEA 误用全局安装的版本。
 */
const path = require('path')
const { spawnSync } = require('child_process')

const root = path.resolve(__dirname)
process.env.UNI_INPUT_DIR = process.env.UNI_INPUT_DIR || '.'

const binName = process.platform === 'win32' ? 'uni.cmd' : 'uni'
const uniBin = path.join(root, 'node_modules', '.bin', binName)

const result = spawnSync(uniBin, process.argv.slice(2), {
  cwd: root,
  env: process.env,
  stdio: 'inherit',
  shell: process.platform === 'win32',
})

if (result.error) {
  console.error('[run-uni] 启动 uni CLI 失败:', result.error.message)
  process.exit(1)
}
process.exit(result.status === null ? 1 : result.status)
