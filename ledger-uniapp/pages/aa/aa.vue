<template>
  <view class="page" :class="themeClass">
    <view class="hero">
      <view class="hero-title">AA 结算</view>
      <view class="hero-sub">谁垫付、谁欠谁，一眼看清</view>
    </view>

    <view class="card">
      <view class="card-head">
        <text class="card-title">成员净额</text>
        <text class="card-link" @click="load">刷新</text>
      </view>
      <view v-if="loading" class="loading-box">加载中…</view>
      <view v-else-if="!balances.length" class="empty">暂无 AA 账单，记账时选择「参与分摊」即可产生结算数据</view>
      <view v-else>
        <view v-for="b in balances" :key="b.userId" class="bal-row">
          <view class="bal-avatar">{{ (b.nickname || '成').slice(0, 1) }}</view>
          <view class="bal-main">
            <text class="bal-name">{{ b.nickname || '家庭成员' }}</text>
            <text class="bal-sub">垫付 {{ fmtCent(b.paidForOthersCent) }} · 应付 {{ fmtCent(b.owedByOthersCent) }}</text>
          </view>
          <text class="bal-net" :class="netClass(b.netCent)">{{ netText(b.netCent) }}</text>
        </view>
      </view>
    </view>

    <view class="card">
      <view class="card-head"><text class="card-title">建议转账</text></view>
      <view v-if="!plans.length" class="empty">{{ balances.length ? '已结清，无需转账' : '暂无结算方案' }}</view>
      <view v-else>
        <view v-for="(p, i) in plans" :key="i" class="plan-row">
          <view class="plan-flow">
            <text class="plan-name">{{ p.fromNickname }}</text>
            <text class="plan-arrow">→</text>
            <text class="plan-name">{{ p.toNickname }}</text>
          </view>
          <view class="plan-right">
            <text class="plan-amount">{{ fmtCent(p.amountCent) }}</text>
            <text class="plan-settle" @click="openSettle(p)">标记已还</text>
          </view>
        </view>
      </view>
    </view>

    <view class="card">
      <view class="card-head"><text class="card-title">还款记录</text></view>
      <view v-if="!history.length" class="empty">暂无还款记录</view>
      <view v-else>
        <view v-for="h in history" :key="h.id" class="his-row">
          <view class="his-main">
            <text class="his-name">{{ h.fromNickname }} → {{ h.toNickname }}</text>
            <text class="his-sub">{{ asDate(h.occurredDate) }} {{ h.remark ? '· ' + h.remark : '' }}</text>
          </view>
          <text class="his-amount">{{ fmtCent(h.amountCent) }}</text>
        </view>
      </view>
    </view>

    <FormSheet v-model="settleOpen" title="标记已还款" @confirm="doSettle">
      <view class="field">
        <text class="field-label">付款人</text>
        <picker mode="selector" :range="memberNames" :value="fromIndex" @change="e => fromIndex = Number(e.detail.value)">
          <view class="input-box">{{ memberNames[fromIndex] || '请选择' }} ›</view>
        </picker>
      </view>
      <view class="field">
        <text class="field-label">收款人</text>
        <picker mode="selector" :range="memberNames" :value="toIndex" @change="e => toIndex = Number(e.detail.value)">
          <view class="input-box">{{ memberNames[toIndex] || '请选择' }} ›</view>
        </picker>
      </view>
      <view class="field">
        <text class="field-label">金额（元）</text>
        <input class="input-box" v-model="settleAmount" type="digit" placeholder="0.00" placeholder-class="ph" />
      </view>
      <view class="field">
        <text class="field-label">日期</text>
        <picker mode="date" :value="settleDate" @change="e => settleDate = e.detail.value">
          <view class="input-box">{{ settleDate }} ›</view>
        </picker>
      </view>
      <view class="field">
        <text class="field-label">备注</text>
        <input class="input-box" v-model="settleRemark" placeholder="选填" placeholder-class="ph" />
      </view>
    </FormSheet>

    <view class="bottom-space"></view>
  </view>
</template>

<script>
import { aaApi, familyApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { asDate, fmtCent, today, yuanToCent, toast, toastSmart } from '../../common/util.js'
import FormSheet from '../../components/FormSheet.vue'

export default {
  components: { FormSheet },
  data() {
    return {
      loading: true,
      balances: [],
      plans: [],
      history: [],
      members: [],
      settleOpen: false,
      fromIndex: 0,
      toIndex: 0,
      settleAmount: '',
      settleDate: today(),
      settleRemark: ''
    }
  },
  computed: {
    memberNames() {
      return this.members.map(m => m.nickname || m.username || '成员')
    }
  },
  onShow() {
    this.load()
  },
  methods: {
    fmtCent, asDate,
    netClass(n) {
      return Number(n) > 0 ? 'c-income' : (Number(n) < 0 ? 'c-expense' : 'c-sub')
    },
    netText(n) {
      const v = Number(n)
      if (v > 0) return '应收 ' + fmtCent(v)
      if (v < 0) return '应付 ' + fmtCent(-v)
      return '已结清'
    },
    async load() {
      this.loading = true
      try {
        const [summary, history, members] = await Promise.all([
          aaApi.summary(),
          aaApi.history(),
          familyApi.members()
        ])
        this.balances = (summary && summary.balances) || []
        this.plans = (summary && summary.plans) || []
        this.history = history || []
        this.members = members || []
      } catch (e) {
        showError(e)
      } finally {
        this.loading = false
      }
    },
    openSettle(plan) {
      const fi = this.members.findIndex(m => String(m.userId) === String(plan.fromUserId))
      const ti = this.members.findIndex(m => String(m.userId) === String(plan.toUserId))
      this.fromIndex = fi >= 0 ? fi : 0
      this.toIndex = ti >= 0 ? ti : 0
      this.settleAmount = (Number(plan.amountCent) / 100).toFixed(2)
      this.settleRemark = ''
      this.settleDate = today()
      this.settleOpen = true
    },
    async doSettle() {
      const from = this.members[this.fromIndex]
      const to = this.members[this.toIndex]
      const cent = yuanToCent(this.settleAmount)
      if (!from || !to) return toast('请选择付款人与收款人')
      if (String(from.userId) === String(to.userId)) return toast('付款人与收款人不能相同')
      if (cent <= 0) return toast('请输入有效金额')
      try {
        await aaApi.settle({
          fromUserId: from.userId,
          toUserId: to.userId,
          amountCent: cent,
          occurredDate: this.settleDate,
          remark: this.settleRemark
        })
        this.settleOpen = false
        toastSmart('还款已记录', 'success')
        await this.load()
      } catch (e) {
        showError(e)
      }
    }
  }
}
</script>

<style scoped>
.hero {
  margin: 0 24rpx 24rpx;
  padding: 36rpx 32rpx;
  border-radius: 32rpx;
  background: linear-gradient(145deg, #c2703f 0%, #c2703f 55%, #e59a68 100%);
  color: var(--card);
  box-shadow: 0 18rpx 40rpx rgba(194, 112, 63, 0.28);
}
.hero-title { font-size: 40rpx; font-weight: 800; }
.hero-sub { margin-top: 10rpx; font-size: 24rpx; opacity: 0.85; }

.bal-row, .plan-row, .his-row {
  display: flex; align-items: center; gap: 18rpx;
  padding: 20rpx 0; border-bottom: 1rpx solid var(--border);
}
.bal-row:last-child, .plan-row:last-child, .his-row:last-child { border-bottom: none; }
.bal-avatar {
  width: 68rpx; height: 68rpx; line-height: 68rpx; text-align: center;
  border-radius: 50%; background: var(--primary-light); color: var(--primary-dark); font-weight: 800;
}
.bal-main, .his-main { flex: 1; min-width: 0; }
.bal-name, .his-name { display: block; font-size: 28rpx; font-weight: 700; color: var(--text); }
.bal-sub, .his-sub { display: block; margin-top: 6rpx; font-size: 21rpx; color: var(--text-sub); }
.bal-net { font-size: 26rpx; font-weight: 800; flex-shrink: 0; }
.plan-flow { flex: 1; display: flex; align-items: center; gap: 12rpx; flex-wrap: wrap; }
.plan-name { font-size: 27rpx; font-weight: 700; color: var(--text); }
.plan-arrow { font-size: 26rpx; color: var(--text-sub); }
.plan-right { display: flex; flex-direction: column; align-items: flex-end; gap: 6rpx; }
.plan-amount { font-size: 28rpx; font-weight: 800; color: var(--expense); }
.plan-settle { font-size: 22rpx; color: var(--primary); background: var(--primary-light); padding: 6rpx 14rpx; border-radius: 999rpx; }
.his-amount { font-size: 26rpx; font-weight: 800; color: var(--income); }
.bottom-space { height: 40rpx; }
</style>
