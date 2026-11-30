<template>
  <view class="page" :class="themeClass">
    <view class="hero" :style="{ paddingTop: statusBarHeight + 40 + 'px' }">
      <view class="logo">💰</view>
      <view class="title">家庭账本</view>
      <view class="sub">一家人的收支，清清楚楚</view>
    </view>

    <view class="form-card">
      <view class="tabs">
        <view class="tab" :class="{ active: mode === 'login' }" @click="mode = 'login'">登录</view>
        <view class="tab" :class="{ active: mode === 'register' }" @click="mode = 'register'">注册</view>
      </view>

      <!-- 登录 -->
      <view v-if="mode === 'login'">
        <view class="field">
          <text class="field-label">用户名</text>
          <input class="input-box" v-model="loginForm.username" placeholder="请输入用户名" placeholder-class="ph" />
        </view>
        <view class="field">
          <text class="field-label">密码</text>
          <input class="input-box" v-model="loginForm.password" password placeholder="请输入密码" placeholder-class="ph" />
        </view>
        <button class="btn-primary submit" :loading="loading" :disabled="loading" @click="doLogin">登录</button>
        <view class="demo-tip">首次使用请注册；创建家庭后会自动初始化账户与分类。</view>
      </view>

      <!-- 注册 -->
      <view v-else>
        <view class="field">
          <text class="field-label">用户名</text>
          <input class="input-box" v-model="regForm.username" placeholder="3-32 位字符" placeholder-class="ph" />
        </view>
        <view class="field">
          <text class="field-label">昵称</text>
          <input class="input-box" v-model="regForm.nickname" placeholder="家人怎么称呼你" placeholder-class="ph" />
        </view>
        <view class="field">
          <text class="field-label">密码</text>
          <input class="input-box" v-model="regForm.password" password placeholder="至少 6 位" placeholder-class="ph" />
        </view>
        <button class="btn-primary submit" :loading="loading" :disabled="loading" @click="doRegister">注册</button>
      </view>
    </view>

    <view class="server-tip">{{ baseUrl }}</view>
  </view>
</template>

<script>
import { authApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { applySession, getToken, getUser } from '../../common/util.js'
import { BASE_URL } from '../../common/config.js'

export default {
  data() {
    return {
      statusBarHeight: 0,
      mode: 'login',
      loading: false,
      baseUrl: BASE_URL,
      loginForm: { username: '', password: '' },
      regForm: { username: '', nickname: '', password: '' }
    }
  },
  onLoad() {
    const info = uni.getSystemInfoSync()
    this.statusBarHeight = info.statusBarHeight || 0

    // 已有登录态则直接进入
    const token = getToken()
    const user = getUser()
    if (token && user && user.userId) {
      if (user.familyId) {
        uni.switchTab({ url: '/pages/index/index' })
      } else {
        uni.navigateTo({ url: '/pages/family/family' })
      }
    }
  },
  methods: {
    async doLogin() {
      const username = (this.loginForm.username || '').trim()
      const password = this.loginForm.password || ''
      if (!username) return uni.showToast({ title: '请输入用户名', icon: 'none' })
      if (!password) return uni.showToast({ title: '请输入密码', icon: 'none' })

      this.loading = true
      try {
        const data = await authApi.login(username, password)
        applySession(data, { username })
        if (data.familyId) {
          uni.switchTab({ url: '/pages/index/index' })
        } else {
          uni.navigateTo({ url: '/pages/family/family' })
        }
      } catch (e) {
        showError(e)
      } finally {
        this.loading = false
      }
    },

    async doRegister() {
      const username = (this.regForm.username || '').trim()
      const nickname = (this.regForm.nickname || '').trim()
      const password = this.regForm.password || ''
      if (!username) return uni.showToast({ title: '请输入用户名', icon: 'none' })
      if (password.length < 6) return uni.showToast({ title: '密码至少 6 位', icon: 'none' })

      this.loading = true
      try {
        await authApi.register(username, password, nickname || username)
        uni.showToast({ title: '注册成功，请登录', icon: 'none' })
        this.mode = 'login'
        this.loginForm.username = username
        this.loginForm.password = ''
      } catch (e) {
        showError(e)
      } finally {
        this.loading = false
      }
    },

  }
}
</script>

<style scoped>
.page {
  min-height: 100vh;
  background: linear-gradient(180deg, #c2703f 0%, #c2703f 30%, #e59a68 44%, var(--bg) 44.2%, var(--bg) 100%);
}

.hero {
  padding-left: 48rpx;
  padding-right: 48rpx;
  padding-bottom: 64rpx;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  position: relative;
}

.hero::after {
  content: '';
  position: absolute;
  right: -60rpx;
  top: 80rpx;
  width: 280rpx;
  height: 280rpx;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.08);
}

.logo {
  width: 116rpx;
  height: 116rpx;
  border-radius: 32rpx;
  background: rgba(255, 255, 255, 0.22);
  border: 1rpx solid rgba(255, 255, 255, 0.35);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 58rpx;
  margin-bottom: 28rpx;
  box-shadow: 0 12rpx 32rpx rgba(0, 0, 0, 0.12);
}

.title {
  font-size: 54rpx;
  font-weight: 700;
  color: var(--card);
  letter-spacing: 2rpx;
  text-shadow: 0 2rpx 12rpx rgba(0, 0, 0, 0.08);
}

.sub {
  font-size: 26rpx;
  color: rgba(255, 255, 255, 0.88);
  margin-top: 12rpx;
}

.form-card {
  margin: 0 40rpx;
  background: var(--card);
  border-radius: 32rpx;
  padding: 44rpx 36rpx 48rpx;
  box-shadow: 0 20rpx 60rpx rgba(31, 41, 55, 0.14);
  position: relative;
  z-index: 2;
}

.tabs {
  display: flex;
  margin-bottom: 40rpx;
  border-bottom: 1rpx solid var(--track);
}

.tab {
  flex: 1;
  text-align: center;
  padding-bottom: 20rpx;
  font-size: 30rpx;
  color: var(--text-sub);
  position: relative;
}

.tab.active {
  color: var(--primary);
  font-weight: 700;
}

.tab.active::after {
  content: '';
  position: absolute;
  left: 50%;
  bottom: -1rpx;
  transform: translateX(-50%);
  width: 64rpx;
  height: 6rpx;
  border-radius: 6rpx;
  background: linear-gradient(90deg, #c2703f, #c2703f);
}

.ph {
  color: var(--text-sub);
}

.submit {
  margin-top: 20rpx;
}

.demo-tip {
  text-align: center;
  font-size: 24rpx;
  color: var(--text-sub);
  margin-top: 30rpx;
  background: var(--card-soft);
  padding: 18rpx 16rpx;
  border-radius: 14rpx;
  line-height: 1.5;
}

.server-tip {
  text-align: center;
  font-size: 21rpx;
  color: var(--text-sub);
  margin-top: 40rpx;
  padding-bottom: 40rpx;
}
</style>
