<template>
  <view class="page" :class="themeClass">
    <AppHeader title="家庭账本" />
    <!-- 顶部：家庭名 + 月份卡 -->
    <view class="hd">
      <view class="hd-l">
        <view class="hn">{{ familyName || '我的家庭' }}</view>
        <view class="hs">一起把日子过得明明白白</view>
      </view>
      <view class="month-ctrl">
        <text class="mb" @click="changeMonth(-1)">‹</text>
        <view class="month">
          <view class="m">{{ monthNum }}</view>
          <view class="d">{{ yearNum }}</view>
        </view>
        <text class="mb" @click="changeMonth(1)">›</text>
      </view>
    </view>

    <!-- 本月支出总卡 -->
    <view class="total">
      <view class="t-row">
        <view>
          <view class="t-lab">本月支出</view>
          <view class="t-num"><text class="t-cur">¥</text>{{ money(overview.totalExpenseCent) }}</view>
        </view>
        <view class="t-badge" :class="budgetBadge.ok ? 'ok' : 'warn'">
          {{ budgetBadge.text }}
        </view>
      </view>
      <view class="t-sub">
        <view>收入<b>{{ money(overview.totalIncomeCent) }}</b></view>
        <view>结余<b>{{ money(overview.balanceCent) }}</b></view>
        <view>记录<b>{{ overview.transactionCount || 0 }} 笔</b></view>
      </view>
    </view>

    <!-- 分类支出占比 -->
    <view class="sec">
      <b>分类支出占比</b>
      <text class="more" @click="goReport">查看报表 ›</text>
    </view>
    <view class="card">
      <view v-if="!categoryStats.length" class="empty">本月暂无支出数据</view>
      <view v-else>
        <view class="cat-row" v-for="(c, i) in categoryStats.slice(0, 5)" :key="i">
          <view class="cat-head">
            <text class="cat-name">{{ c.categoryName || '未分类' }}</text>
            <text class="cat-amt">{{ money(c.amountCent) }} · {{ c.percent }}%</text>
          </view>
          <view class="bar-track">
            <view class="bar-fill" :style="{ width: Math.min(c.percent, 100) + '%', background: barColor(i) }"></view>
          </view>
        </view>
      </view>
    </view>

    <!-- 预算进度 -->
    <view class="sec">
      <b>预算进度</b>
      <text class="more" @click="goBudget">管理 ›</text>
    </view>
    <view class="card">
      <view v-if="!budgets.length" class="empty">
        尚未设置预算，<text class="link-inline" @click="goBudget">去设置</text>
      </view>
      <view v-else>
        <view class="budget-item" v-for="b in budgets.slice(0, 4)" :key="b.id">
          <view class="budget-head">
            <text class="budget-name">{{ b.categoryName || '月度总预算' }}</text>
            <text class="budget-amt">
              <text class="c-expense">{{ money(b.spentCent) }}</text> / {{ money(b.limitCent) }}
            </text>
          </view>
          <view class="bar-track">
            <view class="bar-fill" :class="statusClass(b.status)"
                  :style="{ width: Math.min(b.percent, 100) + '%' }"></view>
          </view>
          <view class="budget-foot">
            <text>已用 {{ b.percent }}%</text>
            <text :class="'status-' + statusClass(b.status)">{{ statusText(b.status) }}</text>
          </view>
        </view>
      </view>
    </view>

    <!-- 最近账单 -->
    <view class="sec">
      <b>最近账单</b>
      <text class="more" @click="goBill">全部 ›</text>
    </view>
    <view class="card">
      <view v-if="!recent.length" class="empty">本月还没有账单</view>
      <view v-else>
        <view class="tx-row" v-for="r in recent" :key="r.id">
          <view class="tx-ic" :class="iconTone(r.type)">{{ catIcon(r.categoryId, r.type) }}</view>
          <view class="tx-mid">
            <view class="tx-name">{{ r.categoryName || typeName(r.type) }}</view>
            <view class="tx-meta">{{ r.occurredDate }}{{ r.remark ? ' · ' + r.remark : '' }}</view>
            <view class="tx-tag" :class="iconTone(r.type)">{{ typeName(r.type) }}</view>
          </view>
          <view class="tx-amt" :class="amountClass(r.type)">{{ amountText(r) }}</view>
        </view>
      </view>
    </view>

    <view class="bottom-space"></view>

    <!-- 悬浮记一笔 -->
    <view class="fab" @click="goAdd">
      <text class="fab-plus">+</text>记一笔
    </view>
  </view>
</template>

<script>
import { reportApi, budgetApi, txApi, ledgerApi, familyApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { fmtCent, currentMonth, monthLabel, shiftMonth } from '../../common/util.js'

export default {
  data() {
    return {
      month: currentMonth(),
      loading: false,
      overview: { totalExpenseCent: 0, totalIncomeCent: 0, balanceCent: 0, transactionCount: 0, categoryStats: [] },
      categoryStats: [],
      budgets: [],
      recent: [],
      categories: [],
      familyName: ''
    }
  },
  computed: {
    monthText() {
      return monthLabel(this.month)
    },
    monthNum() {
      const parts = String(this.month).split('-')
      return Number(parts[1]) + '月'
    },
    yearNum() {
      return String(this.month).split('-')[0]
    },
    /** 顶部预算徽章：与预算进度使用同一份 budgets 状态，避免两处结论冲突 */
    budgetBadge() {
      if (!this.budgets.length) return { ok: true, text: '未设预算' }
      const exceeded = this.budgets.some(b => b.status === 'EXCEEDED')
      const warning = this.budgets.some(b => b.status === 'WARNING')
      if (exceeded) return { ok: false, text: '已超支' }
      if (warning) return { ok: false, text: '接近上限' }
      return { ok: true, text: '预算内 ✓' }
    }
  },
  onShow() {
    uni.$emit('ledger-unread-refresh')
    this.loadAll()
  },
  onPullDownRefresh() {
    this.loadAll().then(() => uni.stopPullDownRefresh())
  },
  methods: {
    fmtCent,

    /** 分 → 带千分位的金额数字（不含 ¥） */
    money(cent) {
      const n = Number(cent || 0) / 100
      return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    },

    /** 进度条配色：暖色手账色板 */
    barColor(i) {
      const palette = ['#c2703f', '#5c8a5a', '#c9a227', '#a9714b', '#8c6b5d']
      return palette[i % palette.length]
    },

    /** 图标底色分类 */
    iconTone(type) {
      if (type === 'INCOME') return 'g'
      if (type === 'TRANSFER') return 'y'
      return 'a'
    },

    changeMonth(delta) {
      this.month = shiftMonth(this.month, delta)
      this.loadAll()
    },

    async loadAll() {
      this.loading = true
      try {
        const [overview, budgets, page, cats, fam] = await Promise.all([
          reportApi.overview(this.month),
          budgetApi.list(this.month),
          txApi.list({ month: this.month, page: 1, size: 6 }),
          ledgerApi.categories(),
          familyApi.info()
        ])
        this.overview = overview || this.overview
        this.categoryStats = overview.categoryStats || []
        this.budgets = budgets || []
        this.recent = (page && page.records) || []
        this.categories = cats || []
        if (fam && fam.name) {
          this.familyName = fam.name
        }
      } catch (e) {
        showError(e)
      } finally {
        this.loading = false
      }
    },

    catIcon(categoryId, type) {
      const c = this.categories.find(x => x.id === categoryId)
      if (c && c.icon) return c.icon
      if (type === 'INCOME') return '💰'
      if (type === 'TRANSFER') return '🔄'
      return '📦'
    },

    typeName(type) {
      return type === 'INCOME' ? '收入' : type === 'TRANSFER' ? '转账' : '支出'
    },

    amountClass(type) {
      return type === 'INCOME' ? 'c-income' : type === 'TRANSFER' ? 'c-sub' : 'c-expense'
    },

    amountText(r) {
      const sign = r.type === 'INCOME' ? '+' : r.type === 'TRANSFER' ? '' : '-'
      return sign + '¥' + this.money(r.amountCent)
    },

    statusClass(status) {
      if (status === 'EXCEEDED') return 'exceeded'
      if (status === 'WARNING') return 'warning'
      return 'normal'
    },

    statusText(status) {
      if (status === 'EXCEEDED') return '已超支'
      if (status === 'WARNING') return '接近上限'
      return '正常'
    },

    goReport() {
      uni.navigateTo({ url: '/pages/report/report' })
    },
    goBudget() {
      uni.navigateTo({ url: '/pages/budget/budget' })
    },
    goBill() {
      uni.switchTab({ url: '/pages/bill/bill' })
    },
    goAdd() {
      uni.switchTab({ url: '/pages/add/add' })
    }
  }
}
</script>

<style scoped>
/* ============================================================
   首页 · 暖色手账风
   米色纸感底 / 赤陶橙强调 / 圆角卡片 / 小标签
   ==================================================== */
.page {
  min-height: 100vh;
  background: #f7f1e8;
  padding: 0 32rpx;
  padding-top: 24rpx;
  box-sizing: border-box;
}
/* 覆盖全局光斑，暖色纸感底不需要 */
.page::before { display: none !important; }

/* ---------- 顶部 ---------- */
.hd {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  padding-top: 12rpx;
}
.hd-l { flex: 1; min-width: 0; }
.hi {
  font-size: 20rpx;
  color: #a3947e;
  letter-spacing: 2rpx;
  font-weight: 700;
}
.hn {
  margin-top: 10rpx;
  font-size: 44rpx;
  font-weight: 800;
  color: #3d3229;
  letter-spacing: -0.5rpx;
}
.hs {
  font-size: 22rpx;
  color: #a3947e;
  margin-top: 8rpx;
}
.month-ctrl {
  display: flex;
  align-items: center;
  gap: 2rpx;
  flex-shrink: 0;
  margin-left: 16rpx;
}
.mb {
  font-size: 32rpx;
  color: #c0ad92;
  font-weight: 700;
  padding: 0 6rpx;
  line-height: 1;
}
.month {
  background: #fffdf9;
  border: 1px solid #efe4d3;
  border-radius: 20rpx;
  padding: 12rpx 18rpx;
  text-align: center;
  box-shadow: 0 6rpx 18rpx rgba(146, 120, 85, 0.07);
}
.month .m {
  font-size: 22rpx;
  color: #b5a68f;
  font-weight: 600;
  white-space: nowrap;
}
.month .d {
  font-size: 30rpx;
  font-weight: 800;
  color: #c2703f;
  margin-top: 2rpx;
  letter-spacing: -0.5rpx;
}

/* ---------- 本月支出总卡 ---------- */
.total {
  margin-top: 34rpx;
  background: linear-gradient(135deg, #fff5ee 0%, #fdf3e4 100%);
  border: 1px solid #efe4d3;
  border-radius: 36rpx;
  padding: 36rpx 34rpx 32rpx;
  box-shadow: 0 12rpx 34rpx rgba(160, 130, 90, 0.09);
  position: relative;
  overflow: hidden;
}
.total::after {
  content: '';
  position: absolute;
  right: -50rpx;
  bottom: -70rpx;
  width: 240rpx;
  height: 240rpx;
  border-radius: 50%;
  background: rgba(194, 112, 63, 0.06);
}
.t-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  position: relative;
  z-index: 2;
}
.t-lab {
  font-size: 22rpx;
  color: #a3947e;
  font-weight: 700;
  letter-spacing: 1rpx;
}
.t-num {
  margin-top: 12rpx;
  font-size: 68rpx;
  font-weight: 800;
  color: #3d3229;
  letter-spacing: -2.5rpx;
  line-height: 1;
}
.t-cur {
  font-size: 32rpx;
  font-weight: 600;
  color: #a3947e;
  margin-right: 4rpx;
}
.t-badge {
  font-size: 20rpx;
  font-weight: 700;
  padding: 9rpx 18rpx;
  border-radius: 18rpx;
  flex-shrink: 0;
}
.t-badge.ok { background: #eaf3ea; color: #5c8a5a; }
.t-badge.warn { background: #fdeee6; color: #c2703f; }
.t-sub {
  margin-top: 26rpx;
  display: flex;
  gap: 40rpx;
  position: relative;
  z-index: 2;
}
.t-sub view {
  font-size: 20rpx;
  color: #a3947e;
}
.t-sub b {
  display: block;
  font-size: 26rpx;
  color: #3d3229;
  margin-top: 4rpx;
  font-weight: 700;
}

/* ---------- 分区标题 ---------- */
.sec {
  margin-top: 40rpx;
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 18rpx;
}
.sec b {
  font-size: 30rpx;
  font-weight: 800;
  color: #3d3229;
  letter-spacing: 0.5rpx;
  position: relative;
  padding-left: 20rpx;
}
.sec b::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 7rpx;
  height: 26rpx;
  background: #c2703f;
  border-radius: 4rpx;
}
.more {
  font-size: 22rpx;
  color: #b5a68f;
  font-weight: 600;
}

/* ---------- 卡片 ---------- */
.card {
  background: #fffdf9;
  border: 1px solid #efe4d3;
  border-radius: 32rpx;
  padding: 28rpx 26rpx;
  box-shadow: 0 6rpx 22rpx rgba(146, 120, 85, 0.055);
}
.empty {
  font-size: 24rpx;
  color: #b5a68f;
  text-align: center;
  padding: 30rpx 0;
}
.link-inline {
  color: #c2703f;
  font-weight: 700;
}

/* 分类占比 */
.cat-row { margin-bottom: 22rpx; }
.cat-row:last-child { margin-bottom: 0; }
.cat-head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  margin-bottom: 10rpx;
}
.cat-name {
  font-size: 25rpx;
  color: #3d3229;
  font-weight: 700;
}
.cat-amt {
  font-size: 21rpx;
  color: #a3947e;
  font-weight: 600;
}
.bar-track {
  height: 10rpx;
  background: #f3ebdd;
  border-radius: 6rpx;
  overflow: hidden;
}
.bar-fill {
  height: 100%;
  border-radius: 6rpx;
  transition: width 0.5s ease;
}
.bar-fill.normal { background: linear-gradient(90deg, #7ba86f, #5c8a5a); }
.bar-fill.warning { background: linear-gradient(90deg, #d9a441, #c9a227); }
.bar-fill.exceeded { background: linear-gradient(90deg, #d98060, #c2703f); }

/* 预算 */
.budget-item { margin-bottom: 26rpx; }
.budget-item:last-child { margin-bottom: 0; }
.budget-head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  margin-bottom: 10rpx;
}
.budget-name {
  font-size: 25rpx;
  color: #3d3229;
  font-weight: 700;
}
.budget-amt {
  font-size: 21rpx;
  color: #a3947e;
  font-weight: 600;
}
.budget-foot {
  display: flex;
  justify-content: space-between;
  margin-top: 8rpx;
  font-size: 20rpx;
  color: #b5a68f;
}
.status-normal { color: #5c8a5a; }
.status-warning { color: #c9a227; }
.status-exceeded { color: #c2703f; }

/* 账单行 */
.tx-row {
  display: flex;
  align-items: center;
  padding: 22rpx 0;
  border-bottom: 1px solid #f3ebdd;
}
.tx-row:last-child { border-bottom: none; padding-bottom: 4rpx; }
.tx-ic {
  width: 84rpx;
  height: 84rpx;
  border-radius: 26rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 38rpx;
  flex-shrink: 0;
  background: #fdeee6;
  margin-right: 22rpx;
}
.tx-ic.g { background: #eaf3ea; }
.tx-ic.y { background: #f6f1e0; }
.tx-mid { flex: 1; min-width: 0; }
.tx-name {
  font-size: 27rpx;
  font-weight: 700;
  color: #3d3229;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tx-meta {
  font-size: 20rpx;
  color: #b5a68f;
  margin-top: 6rpx;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tx-tag {
  display: inline-block;
  font-size: 18rpx;
  font-weight: 700;
  padding: 3rpx 12rpx;
  border-radius: 12rpx;
  margin-top: 10rpx;
  background: #fdf3e4;
  color: #b07a45;
}
.tx-tag.g { background: #eaf3ea; color: #5c8a5a; }
.tx-tag.y { background: #f6f1e0; color: #b8912f; }
.tx-amt {
  font-size: 29rpx;
  font-weight: 800;
  letter-spacing: -0.5rpx;
  flex-shrink: 0;
  margin-left: 16rpx;
}

/* ---------- 金额色 ---------- */
.c-expense { color: #c2703f; }
.c-income { color: #5c8a5a; }
.c-sub { color: #a3947e; }

/* ---------- 悬浮按钮 ---------- */
.fab {
  position: fixed;
  right: 36rpx;
  bottom: calc(env(safe-area-inset-bottom, 0px) + 130rpx);
  height: 92rpx;
  padding: 0 36rpx;
  border-radius: 46rpx;
  background: #3d3229;
  color: #fdf8ef;
  display: flex;
  align-items: center;
  gap: 12rpx;
  font-size: 26rpx;
  font-weight: 700;
  box-shadow: 0 16rpx 40rpx rgba(61, 50, 41, 0.32);
  z-index: 20;
}
.fab-plus {
  font-size: 34rpx;
  color: #e8a87c;
  font-weight: 500;
  line-height: 1;
}

.bottom-space { height: 200rpx; }

/* ============================================================
   暗色主题 · 暖褐
   ==================================================== */
.page.theme-dark { background: #191512; }

.theme-dark .hn { color: #f2e8d8; }
.theme-dark .hs, .theme-dark .hi { color: #9c8d7b; }
.theme-dark .month {
  background: #221c17;
  border-color: #33291f;
  box-shadow: 0 6rpx 18rpx rgba(0, 0, 0, 0.3);
}
.theme-dark .month .m { color: #9c8d7b; }
.theme-dark .month .d { color: #e59a68; }
.theme-dark .mb { color: #7a6a58; }

.theme-dark .total {
  background: linear-gradient(135deg, #241d17 0%, #2b211a 100%);
  border-color: #3a2d22;
  box-shadow: 0 12rpx 34rpx rgba(0, 0, 0, 0.35);
}
.theme-dark .t-lab, .theme-dark .t-cur { color: #9c8d7b; }
.theme-dark .t-num { color: #f2e8d8; }
.theme-dark .t-sub view { color: #9c8d7b; }
.theme-dark .t-sub b { color: #f2e8d8; }
.theme-dark .t-badge.ok { background: #21342a; color: #7fb078; }
.theme-dark .t-badge.warn { background: #3a2a22; color: #e59a68; }

.theme-dark .sec b { color: #f2e8d8; }
.theme-dark .sec b::before { background: #e59a68; }
.theme-dark .more { color: #9c8d7b; }

.theme-dark .card {
  background: #221c17;
  border-color: #33291f;
  box-shadow: 0 6rpx 22rpx rgba(0, 0, 0, 0.3);
}
.theme-dark .cat-name, .theme-dark .budget-name, .theme-dark .tx-name { color: #f2e8d8; }
.theme-dark .cat-amt, .theme-dark .budget-amt, .theme-dark .budget-foot,
.theme-dark .tx-meta { color: #9c8d7b; }
.theme-dark .bar-track { background: #33291f; }
.theme-dark .tx-row { border-bottom-color: #2c231b; }
.theme-dark .tx-ic { background: #3a2a22; }
.theme-dark .tx-ic.g { background: #21342a; }
.theme-dark .tx-ic.y { background: #332d1c; }
.theme-dark .tx-tag { background: #3a2a22; color: #e59a68; }
.theme-dark .tx-tag.g { background: #21342a; color: #7fb078; }
.theme-dark .tx-tag.y { background: #332d1c; color: #d4b256; }
.theme-dark .empty { color: #9c8d7b; }
.theme-dark .c-expense { color: #e59a68; }
.theme-dark .c-income { color: #7fb078; }
.theme-dark .fab { background: #f2e8d8; color: #191512; box-shadow: 0 16rpx 40rpx rgba(0, 0, 0, 0.5); }
</style>
