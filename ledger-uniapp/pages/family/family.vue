<template>
  <view class="page" :class="themeClass">
    <view class="head">
      <view class="head-icon"></view>
      <view class="head-title">加入家庭</view>
      <view class="head-sub">创建一个新账本，或凭邀请码加入家人</view>
    </view>

    <view class="card-box">
      <view class="tabs">
        <view class="tab" :class="{ active: mode === 'create' }" @click="mode = 'create'">创建家庭</view>
        <view class="tab" :class="{ active: mode === 'join' }" @click="mode = 'join'">加入家庭</view>
      </view>

      <view v-if="mode === 'create'">
        <view class="field">
          <text class="field-label">家庭名称</text>
          <input class="input-box" v-model="familyName" placeholder="例如：王家账本" placeholder-class="ph" />
        </view>
        <view class="hint">创建后会自动为你生成 5 个资金账户和 14 个收支分类，可直接开始记账。</view>
        <button class="btn-primary" :loading="loading" :disabled="loading" @click="doCreate">创建并开启记账</button>
      </view>

      <view v-else>
        <view class="field">
          <text class="field-label">邀请码</text>
          <input class="input-box code-input" v-model="inviteCode" placeholder="输入家人分享的邀请码"
                 placeholder-class="ph" maxlength="8" />
        </view>
        <view class="hint">邀请码可在家人的「我的 → 家庭信息」里查看。</view>
        <button class="btn-primary" :loading="loading" :disabled="loading" @click="doJoin">加入家庭</button>
      </view>

      <button class="btn-ghost logout" @click="doLogout">退出登录</button>
    </view>
  </view>
</template>

<script>
import { familyApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { applySession, getUser, clearSession, toast } from '../../common/util.js'

export default {
  data() {
    return {
      mode: 'create',
      loading: false,
      familyName: '',
      inviteCode: ''
    }
  },
  onShow() {
    const user = getUser()
    if (user && user.familyId) {
      uni.switchTab({ url: '/pages/index/index' })
    }
  },
  methods: {
    async doCreate() {
      const name = (this.familyName || '').trim()
      if (!name) return uni.showToast({ title: '请输入家庭名称', icon: 'none' })

      this.loading = true
      try {
        const data = await familyApi.create(name)
        applySession(data)
        if (!getUser().familyId) {
          throw new Error('家庭创建成功但上下文未刷新，请退出重新登录')
        }
        toast('家庭创建成功')
        uni.switchTab({ url: '/pages/index/index' })
      } catch (e) {
        showError(e)
      } finally {
        this.loading = false
      }
    },

    async doJoin() {
      const code = (this.inviteCode || '').trim().toUpperCase()
      if (!code) return uni.showToast({ title: '请输入邀请码', icon: 'none' })

      this.loading = true
      try {
        const data = await familyApi.join(code)
        applySession(data)
        toast('已加入家庭')
        uni.switchTab({ url: '/pages/index/index' })
      } catch (e) {
        showError(e)
      } finally {
        this.loading = false
      }
    },

    doLogout() {
      clearSession()
      uni.reLaunch({ url: '/pages/login/login' })
    }
  }
}
</script>

<style scoped>
.page {
  min-height: 100vh;
  background: linear-gradient(180deg, #fdeee6 0%, #f7f1e8 320rpx, #f7f1e8 100%);
  padding: 48rpx 0;
}

.head {
  padding: 0 48rpx 44rpx;
}

.head-icon {
  width: 100rpx;
  height: 100rpx;
  border-radius: 28rpx;
  background: linear-gradient(135deg, #c2703f, #d98a5a);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 24rpx;
  box-shadow: 0 12rpx 30rpx rgba(194, 112, 63, 0.26);
  position: relative;
}
.head-icon::after {
  content: '';
  width: 56rpx;
  height: 56rpx;
  background-color: #fff;
  -webkit-mask-position: center; -webkit-mask-repeat: no-repeat; -webkit-mask-size: contain;
  mask-position: center; mask-repeat: no-repeat; mask-size: contain;
  -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2'/%3E%3Ccircle cx='9' cy='7' r='4'/%3E%3Cpath d='M23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75'/%3E%3C/svg%3E");
  mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2'/%3E%3Ccircle cx='9' cy='7' r='4'/%3E%3Cpath d='M23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75'/%3E%3C/svg%3E");
}

.head-title {
  font-size: 46rpx;
  font-weight: 700;
  color: var(--text);
}

.head-sub {
  font-size: 26rpx;
  color: var(--text-sub);
  margin-top: 12rpx;
}

.card-box {
  margin: 0 40rpx;
  background: var(--card);
  border-radius: 32rpx;
  padding: 44rpx 36rpx;
  box-shadow: 0 16rpx 48rpx rgba(31, 41, 55, 0.1);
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

.code-input {
  letter-spacing: 6rpx;
  font-weight: 600;
}

.hint {
  font-size: 23rpx;
  color: var(--text-sub);
  line-height: 1.6;
  margin: 8rpx 0 32rpx;
  background: var(--card-soft);
  padding: 18rpx 20rpx;
  border-radius: 14rpx;
}

.logout {
  margin-top: 24rpx;
}
</style>
