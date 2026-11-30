import App from './App.vue'
import { createSSRApp } from 'vue'
import { isDarkTheme, toggleTheme as doToggleTheme, applyNavTheme } from './common/util.js'
import AppHeader from './components/AppHeader.vue'

export function createApp() {
  const app = createSSRApp(App)
  // 全局注册自定义顶栏（组件为扁平文件，不走 easycom 自动注册）
  app.component('AppHeader', AppHeader)

  // 全局注入主题能力：所有页面根元素用 :class="themeClass" 即可响应暗色主题
  app.mixin({
    data() {
      return { themeTick: 0 }
    },
    onShow() {
      // 暖色手账 tab 页使用米色窗口背景，避免顶部白缝
      let route = ''
      try {
        const pages = getCurrentPages()
        route = pages.length ? pages[pages.length - 1].route : ''
      } catch (e) {}
      const warmPages = ['pages/index/index']
      const dark = isDarkTheme()
      if (warmPages.indexOf(route) >= 0) {
        applyNavTheme({ windowBg: dark ? '#191512' : '#f7f1e8' })
      } else {
        applyNavTheme()
      }
      // H5 下 tab 页用 navigationStyle:custom，原生 head 需手动隐藏。
      // 二级页（family/notification 等）保留原生 head 提供返回键。
      // #ifdef H5
      setTimeout(() => {
        try {
          const pages = getCurrentPages()
          const route = pages.length ? pages[pages.length - 1].route : ''
          const customPages = [
            'pages/index/index', 'pages/add/add', 'pages/bill/bill',
            'pages/mine/mine', 'pages/login/login'
          ]
          const head = document.querySelector('uni-page-head')
          if (head) head.style.display = customPages.indexOf(route) >= 0 ? 'none' : ''
        } catch (e) {}
      }, 80)
      // #endif
    },
    computed: {
      themeClass() {
        // isDarkTheme 读自本地存储；themeTick 变化强制重算
        return (this.themeTick >= 0 && isDarkTheme()) ? 'theme-dark' : ''
      }
    },
    methods: {
      toggleAppTheme() {
        doToggleTheme()
        this.themeTick++
      }
    }
  })

  return { app }
}
