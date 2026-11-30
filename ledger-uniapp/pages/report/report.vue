<template>
  <view class="page" :class="themeClass">
    <!-- 月份：胶囊 -->
    <view class="month-bar">
      <view class="month-pill">
        <view class="month-btn" @click="changeMonth(-1)">‹</view>
        <view class="month-text">{{ monthText }}</view>
        <view class="month-btn" @click="changeMonth(1)">›</view>
      </view>
      <view class="export-btn" @click="doExport">导出</view>
    </view>

    <!-- 收支总览 -->
    <view class="overview-card">
      <view class="ov-item">
        <view class="ov-label">本月支出</view>
        <view class="ov-value expense">{{ fmtCent(overview.totalExpenseCent) }}</view>
      </view>
      <view class="ov-item">
        <view class="ov-label">本月收入</view>
        <view class="ov-value income">{{ fmtCent(overview.totalIncomeCent) }}</view>
      </view>
      <view class="ov-item">
        <view class="ov-label">结余</view>
        <view class="ov-value" :class="overview.balanceCent >= 0 ? 'income' : 'expense'">
          {{ fmtCent(overview.balanceCent) }}
        </view>
      </view>
    </view>

    <!-- 近 6 月趋势 -->
    <view class="card">
      <view class="card-head">
        <text class="card-title"><text class="title-icon cat"></text> 近 6 个月收支趋势</text>
      </view>
      <view v-if="!trend.length" class="empty">暂无趋势数据</view>
      <view v-else>
        <view class="trend-row" v-for="t in trend" :key="t.month">
          <view class="trend-head">
            <text class="trend-month">{{ t.month }}</text>
            <text class="trend-num">
              <text class="c-expense">支 {{ fmtCent(t.expenseCent) }}</text>
              <text class="c-income" style="margin-left: 16rpx">收 {{ fmtCent(t.incomeCent) }}</text>
            </text>
          </view>
          <view class="bar-track">
            <view class="bar-fill fill-expense" :style="{ width: pct(t.expenseCent, trendMax) + '%' }"></view>
          </view>
          <view class="bar-track" style="margin-top: 6rpx">
            <view class="bar-fill fill-income" :style="{ width: pct(t.incomeCent, trendMax) + '%' }"></view>
          </view>
        </view>
        <view class="legend">
          <view class="legend-item"><view class="legend-dot dot-expense"></view><text>支出</text></view>
          <view class="legend-item"><view class="legend-dot dot-income"></view><text>收入</text></view>
        </view>
      </view>
    </view>

    <!-- 分类占比 -->
    <view class="card">
      <view class="card-head">
        <text class="card-title"><text class="title-icon bud"></text> 本月分类支出</text>
      </view>
      <view v-if="!categoryStats.length" class="empty">本月暂无支出数据</view>
      <view v-else>
        <view class="cat-row" v-for="(c, i) in categoryStats" :key="i">
          <view class="cat-head">
            <text class="cat-name">{{ c.categoryName || '未分类' }}</text>
            <text class="cat-amt">{{ fmtCent(c.amountCent) }} · {{ c.percent }}%</text>
          </view>
          <view class="bar-track">
            <view class="bar-fill" :style="{ width: Math.min(c.percent, 100) + '%', background: colorAt(i) }"></view>
          </view>
        </view>
      </view>
    </view>

    <!-- 成员排行 -->
    <view class="card">
      <view class="card-head">
        <text class="card-title"><text class="title-icon tx"></text> 成员记账排行</text>
      </view>
      <view v-if="!memberStats.length" class="empty">本月暂无记账数据</view>
      <view v-else>
        <view class="rank-item" v-for="(m, i) in memberStats" :key="i">
          <view class="rank-no" :class="{ top: i === 0 }">{{ i + 1 }}</view>
          <view class="rank-main">
            <view class="rank-head">
              <text class="rank-name">{{ m.memberName || '成员' }}</text>
              <text class="rank-amt">{{ fmtCent(m.expenseCent) }}</text>
            </view>
            <view class="bar-track" style="margin-top: 8rpx">
              <view class="bar-fill fill-rank" :style="{ width: pct(m.expenseCent, memberMax) + '%' }"></view>
            </view>
            <view class="rank-count">{{ m.count }} 笔</view>
          </view>
        </view>
      </view>
    </view>

    <view class="bottom-space"></view>
  </view>
</template>

<script>
import { reportApi, exportCsv } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { fmtCent, currentMonth, monthLabel, shiftMonth, toast } from '../../common/util.js'

export default {
  data() {
    return {
      month: currentMonth(),
      overview: {
        totalExpenseCent: 0,
        totalIncomeCent: 0,
        balanceCent: 0,
        categoryStats: [],
        memberStats: []
      },
      categoryStats: [],
      memberStats: [],
      trend: [],
      colors: ['#c2703f', '#5c8a5a', '#c9a227', '#c2703f', '#d98a5a', '#8c6b5d', '#d98a5a', '#7ba86f', '#d98a5a']
    }
  },
  computed: {
    monthText() {
      return monthLabel(this.month)
    },
    trendMax() {
      return Math.max(1, ...this.trend.map(t => Math.max(Number(t.expenseCent || 0), Number(t.incomeCent || 0))))
    },
    memberMax() {
      return Math.max(1, ...this.memberStats.map(m => Number(m.expenseCent || 0)))
    }
  },
  onLoad() {
    this.loadAll()
  },
  methods: {
    fmtCent,

    colorAt(i) {
      return this.colors[i % this.colors.length]
    },

    /** 百分比，最小保留 2% 让零值也能看到一点痕迹 */
    pct(value, max) {
      const v = (Number(value || 0) / max) * 100
      return v > 0 && v < 2 ? 2 : v
    },

    changeMonth(delta) {
      this.month = shiftMonth(this.month, delta)
      this.loadAll()
    },

    async doExport() {
      try {
        const path = await exportCsv(this.month)
        // #ifndef H5
        if (path) {
          uni.openDocument({
            filePath: path,
            fileType: 'csv',
            showMenu: true,
            fail: () => toast('已下载，请在文件中查看')
          })
        }
        // #endif
        // #ifdef H5
        toast('已开始下载')
        // #endif
      } catch (e) {
        showError(e)
      }
    },

    async loadAll() {
      try {
        const [overview, trend] = await Promise.all([
          reportApi.overview(this.month),
          reportApi.trend(6)
        ])
        this.overview = overview || this.overview
        this.categoryStats = (overview && overview.categoryStats) || []
        this.memberStats = (overview && overview.memberStats) || []
        this.trend = trend || []
      } catch (e) {
        showError(e)
      }
    }
  }
}
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding-top: 20rpx;
}

.month-bar {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20rpx 0 28rpx;
  position: relative;
}
.month-pill {
  display: flex;
  align-items: center;
  background: var(--card);
  border-radius: 100rpx;
  padding: 8rpx;
  box-shadow: var(--shadow-sm);
  border: 1rpx solid var(--border);
}
.export-btn {
  position: absolute;
  right: 24rpx;
  padding: 14rpx 28rpx;
  background: linear-gradient(135deg, #c2703f, #d98a5a);
  color: #fff;
  font-size: 24rpx;
  font-weight: 700;
  border-radius: 100rpx;
  box-shadow: 0 6rpx 16rpx rgba(194, 112, 63, 0.35);
}
.month-btn {
  width: 60rpx;
  height: 60rpx;
  line-height: 56rpx;
  text-align: center;
  border-radius: 50%;
  background: var(--primary-light);
  color: var(--primary);
  font-size: 38rpx;
  font-weight: 700;
}
.month-text {
  font-size: 30rpx;
  font-weight: 700;
  color: var(--text);
  margin: 0 32rpx;
  min-width: 200rpx;
  text-align: center;
}

/* 分区标题图标（与首页同款） */
.title-icon {
  display: inline-block;
  width: 40rpx;
  height: 40rpx;
  border-radius: 12rpx;
  margin-right: 8rpx;
  vertical-align: middle;
}
.title-icon::after {
  content: '';
  display: block;
  width: 26rpx;
  height: 26rpx;
  margin: 7rpx auto;
  background-color: var(--primary);
  -webkit-mask-position: center; -webkit-mask-repeat: no-repeat; -webkit-mask-size: contain;
  mask-position: center; mask-repeat: no-repeat; mask-size: contain;
}
.title-icon.cat { background: #fdeee6; }
.title-icon.bud { background: #fdeee6; }
.title-icon.tx  { background: #eaf3ea; }
.theme-dark .title-icon.cat { background: #3a1f2c; }
.title-icon.cat::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cline x1='18' y1='20' x2='18' y2='10'/%3E%3Cline x1='12' y1='20' x2='12' y2='4'/%3E%3Cline x1='6' y1='20' x2='6' y2='14'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cline x1='18' y1='20' x2='18' y2='10'/%3E%3Cline x1='12' y1='20' x2='12' y2='4'/%3E%3Cline x1='6' y1='20' x2='6' y2='14'/%3E%3C/svg%3E"); }
.title-icon.bud::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M21.21 15.89A10 10 0 1 1 8 2.83'/%3E%3Cpath d='M22 12A10 10 0 0 0 12 2v10z'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M21.21 15.89A10 10 0 1 1 8 2.83'/%3E%3Cpath d='M22 12A10 10 0 0 0 12 2v10z'/%3E%3C/svg%3E"); }
.title-icon.tx::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Ccircle cx='12' cy='8' r='6'/%3E%3Cpath d='M8.21 13.89L7 22l5-3 5 3-1.21-8.11'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Ccircle cx='12' cy='8' r='6'/%3E%3Cpath d='M8.21 13.89L7 22l5-3 5 3-1.21-8.11'/%3E%3C/svg%3E"); }
.theme-dark .title-icon.bud { background: #3a2a22; }
.theme-dark .title-icon.tx  { background: #12332a; }

/* 总览：渐变主卡 */
.overview-card {
  display: flex;
  align-items: center;
  margin: 0 24rpx 20rpx;
  border-radius: 24rpx;
  padding: 30rpx 12rpx;
  background: linear-gradient(120deg, #c2703f 0%, #c2703f 52%, #d98a5a 100%);
  box-shadow: 0 14rpx 34rpx rgba(194, 112, 63, 0.26);
}
.ov-item {
  flex: 1;
  text-align: center;
  position: relative;
}
.ov-item:not(:last-child)::after {
  content: '';
  position: absolute;
  right: 0;
  top: 8rpx;
  width: 1rpx;
  height: 60rpx;
  background: rgba(255, 255, 255, 0.25);
}
.ov-label {
  font-size: 22rpx;
  color: rgba(255, 255, 255, 0.78);
  margin-bottom: 12rpx;
}
.ov-value {
  font-size: 32rpx;
  font-weight: 800;
  color: #fff;
  letter-spacing: -0.5rpx;
}
.ov-value.expense { color: #fff; }
.ov-value.income  { color: #fff; }

/* 趋势 */
.trend-row {
  margin-bottom: 28rpx;
}

.trend-row:last-of-type { margin-bottom: 0; }

.trend-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.trend-month {
  font-size: 25rpx;
  font-weight: 600;
  color: var(--text);
}

.trend-num {
  font-size: 22rpx;
}

.legend {
  display: flex;
  margin-top: 24rpx;
}

.legend-item {
  display: flex;
  align-items: center;
  margin-right: 32rpx;
  font-size: 22rpx;
  color: var(--text-sub);
}

.legend-dot {
  width: 16rpx;
  height: 16rpx;
  border-radius: 5rpx;
  margin-right: 8rpx;
}

.dot-expense { background: linear-gradient(135deg, #d98060, #c2703f); }
.dot-income { background: linear-gradient(135deg, #7fb078, #5c8a5a); }

.fill-expense { background: linear-gradient(90deg, #d98060, #c2703f); }
.fill-income { background: linear-gradient(90deg, #7fb078, #5c8a5a); }
.fill-rank { background: linear-gradient(90deg, #e59a68, #c2703f); }

/* 分类 */
.cat-row {
  margin-bottom: 24rpx;
}

.cat-row:last-child { margin-bottom: 0; }

.cat-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.cat-name {
  font-size: 26rpx;
  color: var(--text);
  font-weight: 600;
}

.cat-amt {
  font-size: 23rpx;
  color: var(--text-sub);
}

/* 排行 */
.rank-item {
  display: flex;
  align-items: flex-start;
  margin-bottom: 28rpx;
}

.rank-item:last-child { margin-bottom: 0; }

.rank-no {
  width: 48rpx;
  height: 48rpx;
  line-height: 48rpx;
  text-align: center;
  border-radius: 16rpx;
  background: var(--track);
  color: var(--text-sub);
  font-size: 24rpx;
  font-weight: 700;
  margin-right: 18rpx;
  flex-shrink: 0;
}

.rank-no.top {
  background: linear-gradient(135deg, #d4b256, #c9a227);
  color: var(--card);
  box-shadow: 0 6rpx 16rpx rgba(201, 162, 39, 0.3);
}

.rank-main {
  flex: 1;
  min-width: 0;
}

.rank-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.rank-name {
  font-size: 26rpx;
  font-weight: 600;
  color: var(--text);
}

.rank-amt {
  font-size: 26rpx;
  font-weight: 700;
  color: var(--text);
}

.rank-count {
  font-size: 21rpx;
  color: var(--text-sub);
  margin-top: 6rpx;
}

.bottom-space { height: 40rpx; }
</style>
