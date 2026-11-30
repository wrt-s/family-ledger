<template>
  <view class="app-header-wrap">
    <!-- 悬浮顶栏：初始透明，滚动后变实 -->
    <view class="app-header" :class="{ scrolled: isScrolled }">
      <view class="hdr-status" :style="{ height: statusBarHeight + 'px' }"></view>
      <view class="hdr-bar">
        <view class="hdr-side hdr-left" @click="onLeft">
          <view class="hdr-ico ico-home"></view>
        </view>
        <view class="hdr-center">
          <text class="hdr-title">{{ title }}</text>
        </view>
        <view class="hdr-side hdr-right" @click="onRight">
          <view class="hdr-ico ico-bell"></view>
          <view v-if="unreadCount > 0" class="hdr-dot"></view>
        </view>
      </view>
    </view>
    <!-- 非沉浸式页面：顶栏底衬（滚动时随页面滚走） -->
    <view v-if="!immersive" class="hdr-backdrop" :style="{ height: 'calc(' + statusBarHeight + 'px + 72rpx)' }"></view>
    <!-- 底衬与首卡之间的留白，避免首卡紧贴橙色顶栏视觉重叠 -->
    <view v-if="!immersive" class="hdr-gap"></view>
  </view>
</template>

<script>
import { notificationApi } from '../common/api.js'

export default {
  name: 'AppHeader',
  props: {
    title: { type: String, default: '家庭账本' },
    immersive: { type: Boolean, default: false }
  },
  data() {
    return { statusBarHeight: 0, isScrolled: false, unreadCount: 0 }
  },
  mounted() {
    // #ifdef H5
    this.statusBarHeight = 0
    this.hideNativeHead()
    window.addEventListener('scroll', this.onScroll, true)
    // #endif
    // #ifndef H5
    const info = uni.getSystemInfoSync()
    this.statusBarHeight = info.statusBarHeight || 0
    // #endif
    this.fetchUnread()
    this._onUnreadRefresh = () => this.fetchUnread()
    uni.$on('ledger-unread-refresh', this._onUnreadRefresh)
  },
  onShow() {
    // #ifdef H5
    this.hideNativeHead()
    // #endif
    this.fetchUnread()
  },
  beforeUnmount() {
    if (this._onUnreadRefresh) {
      uni.$off('ledger-unread-refresh', this._onUnreadRefresh)
    }
    // #ifdef H5
    window.removeEventListener('scroll', this.onScroll, true)
    // #endif
  },
  methods: {
    async fetchUnread() {
      try {
        const data = await notificationApi.unreadCount()
        const n = Number(data && data.count)
        this.unreadCount = Number.isFinite(n) && n > 0 ? Math.floor(n) : 0
      } catch (e) {
        this.unreadCount = 0
      }
    },
    hideNativeHead() {
      if (typeof document === 'undefined') return
      const hide = () => {
        const head = document.querySelector('uni-page-head')
        if (head) head.style.display = 'none'
      }
      this.$nextTick(hide)
      setTimeout(hide, 100)
    },
    onScroll(e) {
      const t = e && e.target
      let top = 0
      if (t && t !== document && t.scrollTop != null) {
        top = t.scrollTop
      } else {
        top = window.pageYOffset || document.documentElement.scrollTop || document.body.scrollTop || 0
      }
      this.isScrolled = top > 24
    },
    onLeft() {
      uni.navigateTo({ url: '/pages/family/family' })
    },
    onRight() {
      uni.navigateTo({ url: '/pages/notification/notification' })
    }
  }
}
</script>

<style scoped>
.app-header {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  z-index: 999;
  /* 珊瑚橙实底，与二级页原生导航栏统一 */
  background: #c2703f;
  transition: background 0.28s ease, box-shadow 0.28s ease;
}
.app-header.scrolled {
  background: #cf603e;
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  box-shadow: 0 2rpx 20rpx rgba(146, 70, 45, 0.22);
}
.hdr-status { width: 100%; }
.hdr-bar {
  height: 72rpx;
  display: flex;
  align-items: center;
  padding: 0 24rpx;
}
.hdr-side {
  width: 60rpx;
  height: 60rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(255, 255, 255, 0.2);
  border-radius: 50%;
  flex-shrink: 0;
  transition: background 0.28s ease;
}
.hdr-side:active { background: rgba(255, 255, 255, 0.32); }
.scrolled .hdr-side { background: rgba(255, 255, 255, 0.26); }
.hdr-right {
  position: relative;
  margin-left: auto;
}
.hdr-center {
  flex: 1;
  text-align: center;
  min-width: 0;
}
.hdr-title {
  font-size: 30rpx;
  font-weight: 800;
  color: #fff;
  letter-spacing: 1rpx;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  transition: color 0.28s ease;
}
.scrolled .hdr-title { color: #fff; }
.hdr-ico {
  width: 34rpx;
  height: 34rpx;
  background-color: #fff;
  -webkit-mask-position: center;
  -webkit-mask-repeat: no-repeat;
  -webkit-mask-size: contain;
  mask-position: center;
  mask-repeat: no-repeat;
  mask-size: contain;
  transition: background-color 0.28s ease;
}
.ico-home {
  -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z'/%3E%3Cpolyline points='9 22 9 12 15 12 15 22'/%3E%3C/svg%3E");
  mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z'/%3E%3Cpolyline points='9 22 9 12 15 12 15 22'/%3E%3C/svg%3E");
}
.ico-bell {
  -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9'/%3E%3Cpath d='M13.73 21a2 2 0 0 1-3.46 0'/%3E%3C/svg%3E");
  mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9'/%3E%3Cpath d='M13.73 21a2 2 0 0 1-3.46 0'/%3E%3C/svg%3E");
}
.scrolled .hdr-ico { background-color: #fff; }
.hdr-dot {
  position: absolute;
  top: 8rpx;
  right: 8rpx;
  width: 14rpx;
  height: 14rpx;
  background: #fff7d6;
  border-radius: 50%;
  border: 2rpx solid rgba(194, 112, 63, 0.6);
}
.scrolled .hdr-dot { border-color: #cf603e; }
/* 非沉浸式页面的顶栏底衬：顶栏已是 fixed 实底，此处只用页面同色做占位，
   避免橙色底衬从顶栏下方多露出一条边 */
.hdr-backdrop {
  width: 100%;
  background: var(--bg);
}
/* 底衬与首卡之间的米色留白 */
.hdr-gap {
  width: 100%;
  height: 28rpx;
  background: var(--bg);
}
</style>
