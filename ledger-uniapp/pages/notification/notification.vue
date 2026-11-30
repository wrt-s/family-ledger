<template>
  <view class="page" :class="themeClass">
    <view class="head-bar">
      <text class="head-title">消息通知</text>
      <text v-if="list.length" class="head-action" @click="readAll">全部已读</text>
    </view>

    <view v-if="!list.length" class="empty">暂无消息通知</view>
    <view v-else class="notif-list">
      <view class="notif-item" :class="{ unread: !n.read }" v-for="n in list" :key="n.id" @click="open(n)">
        <text class="notif-icon">{{ iconOf(n.type) }}</text>
        <view class="notif-main">
          <view class="notif-title">
            {{ n.title }}
            <text v-if="!n.read" class="dot"></text>
          </view>
          <view class="notif-content">{{ n.content || '' }}</view>
          <view class="notif-time">{{ fmtTime(n.createdAt) }}</view>
        </view>
      </view>
    </view>

    <view class="bottom-space"></view>
  </view>
</template>

<script>
import { notificationApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { toast } from '../../common/util.js'

export default {
  data() {
    return { list: [] }
  },
  onShow() { this.loadAll(); uni.$emit('ledger-unread-refresh') },
  onHide() { uni.$emit('ledger-unread-refresh') },
  methods: {
    iconOf(type) {
      return { BUDGET: '🎯', AA: '🤝', MEMBER: '👥' }[type] || '📢'
    },
    fmtTime(s) {
      return s ? s.replace('T', ' ').slice(0, 16) : ''
    },
    async loadAll() {
      try { this.list = await notificationApi.list() || [] } catch (e) { showError(e) }
    },
    async open(n) {
      try {
        await notificationApi.markRead(n.id)
        if (n.linkPage === 'budgets') uni.navigateTo({ url: '/pages/budget/budget' })
        else if (n.linkPage === 'aa') uni.navigateTo({ url: '/pages/aa/aa' })
        else this.loadAll()
        uni.$emit('ledger-unread-refresh')
      } catch (e) { showError(e) }
    },
    async readAll() {
      try {
        await notificationApi.readAll()
        toast('已全部标记为已读', 'success')
        this.loadAll()
        uni.$emit('ledger-unread-refresh')
      } catch (e) { showError(e) }
    }
  }
}
</script>

<style scoped>
.page { min-height: 100vh; padding-top: 20rpx; }
.head-bar { display: flex; justify-content: space-between; align-items: center; padding: 8rpx 24rpx 24rpx; }
.head-title { font-size: 34rpx; font-weight: 700; color: var(--text); }
.head-action { font-size: 26rpx; color: var(--primary); }
.notif-list { padding: 0 24rpx; display: flex; flex-direction: column; gap: 16rpx; }
.notif-item { display: flex; gap: 16rpx; background: var(--card); border-radius: 16rpx; padding: 24rpx; border-left: 6rpx solid transparent; }
.notif-item.unread { border-left-color: var(--primary); }
.notif-icon { font-size: 40rpx; flex-shrink: 0; }
.notif-main { flex: 1; min-width: 0; }
.notif-title { font-size: 28rpx; font-weight: 600; color: var(--text); }
.notif-content { font-size: 25rpx; color: var(--text-sub); margin-top: 8rpx; line-height: 1.5; }
.notif-time { font-size: 21rpx; color: var(--text-sub); margin-top: 12rpx; }
.dot { display: inline-block; width: 12rpx; height: 12rpx; background: var(--expense); border-radius: 50%; vertical-align: middle; margin-left: 8rpx; }
.bottom-space { height: 40rpx; }
</style>
