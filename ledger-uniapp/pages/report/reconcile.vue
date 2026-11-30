<template>
  <view class="page" :class="themeClass">
    <view class="card">
      <view class="card-head">
        <text class="card-title">账户余额对账</text>
        <text class="card-link" @click="load">刷新</text>
      </view>
      <view class="tip-left">按全部流水重新计算各账户余额，与账户表记录比对。diff 应为 0，否则说明账实不一致。</view>
      <view v-if="loading" class="loading-box">加载中…</view>
      <view v-else-if="!rows.length" class="empty">暂无账户</view>
      <view v-else>
        <view v-for="r in rows" :key="r.accountId" class="rec-row">
          <view class="rec-main">
            <text class="rec-name">{{ r.accountName }}</text>
            <text class="rec-sub">账面 {{ fmtCent(r.bookBalanceCent) }} · 流水重算 {{ fmtCent(r.calculatedCent) }}</text>
          </view>
          <text class="rec-diff" :class="Number(r.diffCent) === 0 ? 'ok' : 'bad'">
            {{ Number(r.diffCent) === 0 ? '一致' : fmtCent(r.diffCent) }}
          </text>
        </view>
      </view>
    </view>

    <view class="card">
      <view class="card-head"><text class="card-title">流水导出</text></view>
      <view class="field">
        <text class="field-label">导出月份</text>
        <picker mode="date" fields="month" :value="month" @change="e => month = e.detail.value">
          <view class="input-box">{{ month }} ›</view>
        </picker>
      </view>
      <button class="btn-primary" :loading="exporting" :disabled="exporting" @click="doExport">导出 CSV</button>
      <view class="tip-left">导出文件含当月全部流水，UTF-8 BOM 编码，可直接用 Excel 打开。</view>
    </view>

    <view class="bottom-space"></view>
  </view>
</template>

<script>
import { reportApi, exportCsv } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { fmtCent, currentMonth, toastSmart } from '../../common/util.js'

export default {
  data() {
    return {
      loading: true,
      exporting: false,
      rows: [],
      month: currentMonth()
    }
  },
  onShow() {
    this.load()
  },
  methods: {
    fmtCent,
    async load() {
      this.loading = true
      try {
        this.rows = await reportApi.reconcile() || []
      } catch (e) {
        showError(e)
      } finally {
        this.loading = false
      }
    },
    async doExport() {
      this.exporting = true
      try {
        const path = await exportCsv(this.month)
        if (path) {
          uni.openDocument({
            filePath: path,
            fileType: 'csv',
            showMenu: true,
            fail: () => toastSmart('已下载：' + path)
          })
        } else {
          toastSmart('已在浏览器打开导出', 'success')
        }
      } catch (e) {
        showError(e)
      } finally {
        this.exporting = false
      }
    }
  }
}
</script>

<style scoped>
.tip-left { font-size: 23rpx; color: var(--text-sub); line-height: 1.6; margin-bottom: 20rpx; }
.rec-row { display: flex; align-items: center; gap: 16rpx; padding: 20rpx 0; border-bottom: 1rpx solid var(--border); }
.rec-row:last-child { border-bottom: none; }
.rec-main { flex: 1; min-width: 0; }
.rec-name { display: block; font-size: 28rpx; font-weight: 700; color: var(--text); }
.rec-sub { display: block; margin-top: 6rpx; font-size: 21rpx; color: var(--text-sub); }
.rec-diff { font-size: 24rpx; font-weight: 800; flex-shrink: 0; }
.rec-diff.ok { color: var(--income); }
.rec-diff.bad { color: var(--expense); }
.bottom-space { height: 40rpx; }
</style>
