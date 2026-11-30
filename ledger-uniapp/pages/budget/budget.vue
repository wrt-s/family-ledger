<template>
  <view class="page" :class="themeClass">
    <!-- 月份 -->
    <view class="month-bar">
      <view class="month-btn" @click="changeMonth(-1)">‹</view>
      <view class="month-text">{{ monthText }}</view>
      <view class="month-btn" @click="changeMonth(1)">›</view>
    </view>

    <!-- 设置预算按钮 -->
    <view class="top-actions" v-if="!showForm">
      <button class="btn-primary btn-set" @click="openForm">+ 设置预算</button>
    </view>

    <!-- 设置表单 -->
    <view class="card" v-if="showForm">
      <view class="card-head">
        <text class="card-title">设置预算</text>
        <text class="card-link" @click="showForm = false">收起</text>
      </view>

      <view class="line-row">
        <text class="line-label">预算范围</text>
        <picker mode="selector" :range="scopeNames" :value="scopeIndex" @change="onScopeChange">
          <view class="picker-box">{{ scopeNames[scopeIndex] }} ›</view>
        </picker>
      </view>

      <view class="field" style="margin-top: 24rpx">
        <text class="field-label">金额（元）</text>
        <input class="input-box" type="digit" v-model="form.amount" placeholder="例如 3000" placeholder-class="ph" />
      </view>

      <view class="field">
        <text class="field-label">提醒阈值（%）：{{ form.alertPercent }}%</text>
        <slider :value="form.alertPercent" :min="10" :max="100" :step="5"
                activeColor="#c2703f" block-size="22"
                @change="onAlertChange" />
      </view>

      <view class="month-tip">当前月份：{{ monthText }}</view>

      <button class="btn-primary" :loading="saving" :disabled="saving" @click="save">保存预算</button>
    </view>

    <!-- 预算列表 -->
    <view class="card">
      <view class="card-head">
        <text class="card-title">本月预算进度</text>
      </view>
      <view v-if="loading" class="loading-box">加载中…</view>
      <view v-else-if="!budgets.length" class="empty">本月尚未设置预算</view>
      <view v-else>
        <view class="budget-item" v-for="b in budgets" :key="b.id">
          <view class="budget-head">
            <text class="budget-name">{{ b.categoryName || '月度总预算' }}</text>
            <text class="budget-status" :class="'st-' + statusClass(b.status)">{{ statusText(b.status) }}</text>
          </view>
          <view class="bar-track">
            <view class="bar-fill" :class="statusClass(b.status)"
                  :style="{ width: Math.min(b.percent, 100) + '%' }"></view>
          </view>
          <view class="budget-foot">
            <text>已用 {{ fmtCent(b.spentCent) }} / {{ fmtCent(b.limitCent) }}</text>
            <text class="budget-pct">{{ b.percent }}%</text>
          </view>
          <view class="budget-alert">提醒阈值 {{ b.alertPercent }}%</view>
        </view>
      </view>
    </view>

    <view class="tip">预算进度实时从账单聚合，补记或删除账单都会自动更新</view>
    <view class="bottom-space"></view>
  </view>
</template>

<script>
import { budgetApi, ledgerApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { fmtCent, currentMonth, monthLabel, shiftMonth, yuanToCent, toast } from '../../common/util.js'

export default {
  data() {
    return {
      month: currentMonth(),
      budgets: [],
      categories: [],
      loading: false,
      saving: false,
      showForm: false,
      scopeIndex: 0,
      form: {
        amount: '',
        alertPercent: 80
      }
    }
  },
  computed: {
    monthText() {
      return monthLabel(this.month)
    },
    expenseCategories() {
      return this.categories.filter(c => c.type === 'EXPENSE')
    },
    scopeNames() {
      return ['月度总预算', ...this.expenseCategories.map(c => c.name)]
    }
  },
  onLoad() {
    this.loadConfig()
    this.loadBudgets()
  },
  methods: {
    fmtCent,

    async loadConfig() {
      try {
        this.categories = (await ledgerApi.categories()) || []
      } catch (e) {
        // 忽略
      }
    },

    async loadBudgets() {
      this.loading = true
      try {
        this.budgets = (await budgetApi.list(this.month)) || []
      } catch (e) {
        showError(e)
      } finally {
        this.loading = false
      }
    },

    changeMonth(delta) {
      this.month = shiftMonth(this.month, delta)
      this.loadBudgets()
    },

    openForm() {
      this.showForm = true
      this.form.amount = ''
      this.form.alertPercent = 80
      this.scopeIndex = 0
    },

    onScopeChange(e) {
      this.scopeIndex = Number(e.detail.value)
    },

    onAlertChange(e) {
      this.form.alertPercent = e.detail.value
    },

    async save() {
      const yuan = Number(this.form.amount)
      if (!yuan || yuan <= 0) return uni.showToast({ title: '请输入有效金额', icon: 'none' })

      // 0 号是总预算（categoryId 传 null），其余对应支出分类
      let categoryId = null
      if (this.scopeIndex > 0) {
        const cat = this.expenseCategories[this.scopeIndex - 1]
        if (!cat) return uni.showToast({ title: '分类不存在', icon: 'none' })
        categoryId = cat.id
      }

      this.saving = true
      try {
        await budgetApi.set({
          month: this.month,
          categoryId,
          limitCent: yuanToCent(yuan),
          alertPercent: Number(this.form.alertPercent) || 80
        })
        toast('预算设置成功')
        this.showForm = false
        await this.loadBudgets()
      } catch (e) {
        showError(e)
      } finally {
        this.saving = false
      }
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
    }
  }
}
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding-top: 16rpx;
}

.month-bar {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 12rpx 0 24rpx;
}

.month-btn {
  width: 64rpx;
  height: 64rpx;
  line-height: 60rpx;
  text-align: center;
  border-radius: 50%;
  background: var(--card);
  color: var(--primary);
  font-size: 38rpx;
  font-weight: 700;
  box-shadow: 0 6rpx 18rpx rgba(61, 50, 41, 0.07);
}

.month-text {
  font-size: 32rpx;
  font-weight: 700;
  color: var(--text);
  margin: 0 44rpx;
  min-width: 220rpx;
  text-align: center;
}

.top-actions {
  padding: 0 24rpx 24rpx;
}

.btn-set {
  height: 88rpx;
  line-height: 88rpx;
  font-size: 28rpx;
}

.line-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 26rpx 4rpx;
  border-bottom: 1rpx solid var(--border);
}

.line-label {
  font-size: 27rpx;
  color: var(--text);
  font-weight: 500;
}

.picker-box {
  font-size: 27rpx;
  color: var(--primary);
  font-weight: 600;
}

.ph { color: var(--text-sub); }

.month-tip {
  font-size: 23rpx;
  color: var(--text-sub);
  margin: 4rpx 0 28rpx;
}

.bar-fill.normal { background: linear-gradient(90deg, #7fb078, #5c8a5a); }
.bar-fill.warning { background: linear-gradient(90deg, #d4b256, #c9a227); }
.bar-fill.exceeded { background: linear-gradient(90deg, #d98060, #c2703f); }

.budget-item {
  padding: 28rpx 0;
  border-bottom: 1rpx solid var(--border);
}

.budget-item:first-child { padding-top: 8rpx; }
.budget-item:last-child { border-bottom: none; padding-bottom: 8rpx; }

.budget-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.budget-name {
  font-size: 28rpx;
  font-weight: 600;
  color: var(--text);
}

.budget-status {
  font-size: 22rpx;
  padding: 6rpx 18rpx;
  border-radius: 100rpx;
  font-weight: 600;
}

.st-normal { background: #eaf3ea; color: #5c8a5a; }
.st-warning { background: var(--card)beb; color: #b07a45; }
.st-exceeded { background: #fdeee6; color: #a85a30; }

.budget-foot {
  display: flex;
  justify-content: space-between;
  font-size: 23rpx;
  color: var(--text-sub);
}

.budget-pct {
  font-weight: 700;
  color: var(--text);
}

.budget-alert {
  font-size: 21rpx;
  color: var(--text-sub);
  margin-top: 6rpx;
}

.bottom-space { height: 40rpx; }
</style>
