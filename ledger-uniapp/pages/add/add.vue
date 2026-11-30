<template>
  <view class="page" :class="themeClass">
    <AppHeader title="记一笔" />
    <!-- AI 入口 -->
    <view class="ai-entry" @click="goAi">
      <view class="ai-icon"></view>
      <view class="ai-text">
        <view class="ai-title">说句话 / 拍小票，自动记账</view>
        <view class="ai-sub">打字描述，或拍张小票，都能自动记账</view>
      </view>
      <view class="ai-arrow">›</view>
    </view>

    <view class="card form-card">
      <!-- 类型切换 -->
      <view class="type-switch">
        <view v-for="t in types" :key="t.value"
              class="type-btn" :class="{ active: type === t.value }"
              @click="switchType(t.value)">
          {{ t.label }}
        </view>
      </view>

      <!-- 金额 -->
      <view class="amount-row">
        <text class="currency">¥</text>
        <input class="amount-input" type="digit" v-model="amount" placeholder="0.00" placeholder-class="amount-ph" />
      </view>

      <!-- 日期 -->
      <view class="line-row">
        <text class="line-label">日期</text>
        <picker mode="date" :value="occurredDate" @change="onDateChange">
          <view class="picker-box">{{ occurredDate }} ›</view>
        </picker>
      </view>

      <!-- 分类 -->
      <view class="section-label">分类</view>
      <view class="cat-grid">
        <view v-for="c in filteredCategories" :key="c.id"
              class="cat-cell" :class="{ selected: selectedCategoryId === c.id }"
              @click="selectedCategoryId = c.id">
          <text class="cat-emoji">{{ c.icon || '📦' }}</text>
          <text class="cat-text">{{ c.name }}</text>
        </view>
        <view v-if="!filteredCategories.length" class="empty" style="grid-column: span 4">暂无分类，请到「我的」添加</view>
      </view>

      <!-- 转入账户（转账才显示） -->
      <view class="line-row" v-if="type === 'TRANSFER'">
        <text class="line-label">转入账户</text>
        <picker mode="selector" :range="accountNames" :value="toIndex" @change="onToChange">
          <view class="picker-box">{{ accountNames[toIndex] || '请选择' }} ›</view>
        </picker>
      </view>

      <!-- 账户 -->
      <view class="line-row">
        <text class="line-label">账户</text>
        <picker mode="selector" :range="accountNames" :value="accountIndex" @change="onAccountChange">
          <view class="picker-box">{{ accountNames[accountIndex] || '请选择' }} ›</view>
        </picker>
      </view>

      <!-- 备注 -->
      <view class="section-label">备注</view>
      <input class="input-box" v-model="remark" placeholder="选填，例如：午餐、超市采购" placeholder-class="ph" />

      <!-- 外币（可选） -->
      <view class="section-label aa-label">外币记账 <text class="aa-hint">选填</text></view>
      <view class="aa-box">
        <view class="aa-switch-row">
          <text class="aa-switch-text">按原币 + 汇率折算人民币</text>
          <switch :checked="fxEnabled" color="#c2703f" @change="e => fxEnabled = e.detail.value" />
        </view>
        <view v-if="fxEnabled" class="aa-members">
          <view class="line-row" style="border-bottom: none; padding: 12rpx 0">
            <text class="line-label">币种</text>
            <picker mode="selector" :range="currencyNames" :value="currencyIndex" @change="e => currencyIndex = Number(e.detail.value)">
              <view class="picker-box">{{ currencyNames[currencyIndex] }} ›</view>
            </picker>
          </view>
          <view class="line-row" style="border-bottom: none; padding: 12rpx 0">
            <text class="line-label">原币金额</text>
            <input class="fx-input" type="digit" v-model="originalAmount" placeholder="原币金额" placeholder-class="ph" @input="syncFxAmount" />
          </view>
          <view class="line-row" style="border-bottom: none; padding: 12rpx 0">
            <text class="line-label">汇率→人民币</text>
            <input class="fx-input" type="digit" v-model="exchangeRate" placeholder="例如 7.2" placeholder-class="ph" @input="syncFxAmount" />
          </view>
          <text class="aa-tip">上方金额栏会自动填入折算后的人民币</text>
        </view>
      </view>

      <!-- AA 分摊（仅支出） -->
      <view v-if="type === 'EXPENSE'" class="section-label aa-label">AA 分摊 <text class="aa-hint">选填</text></view>
      <view v-if="type === 'EXPENSE'" class="aa-box">
        <view class="aa-switch-row">
          <text class="aa-switch-text">这笔支出参与 AA 分摊</text>
          <switch :checked="aaEnabled" color="#c2703f" @change="onAaChange" />
        </view>
        <view v-if="aaEnabled" class="aa-members">
          <text class="aa-tip">选择参与分摊的成员（含你自己），按人数均分</text>
          <view class="aa-chips">
            <view v-for="m in members" :key="m.userId"
                  class="aa-chip" :class="{ selected: isSelected(m.userId) }"
                  @click="toggleMember(m.userId)">
              {{ (m.nickname || '成员').slice(0, 4) }}
            </view>
          </view>
        </view>
      </view>

      <button class="btn-primary submit-btn" :loading="submitting" :disabled="submitting" @click="submit">
        保存账单
      </button>
    </view>

    <view class="bottom-space"></view>
  </view>
</template>

<script>
import { ledgerApi, txApi, familyApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { today, yuanToCent, toast, getUser } from '../../common/util.js'

const CURRENCIES = [
  { code: 'USD', name: '美元 USD' },
  { code: 'HKD', name: '港币 HKD' },
  { code: 'JPY', name: '日元 JPY' },
  { code: 'EUR', name: '欧元 EUR' },
  { code: 'GBP', name: '英镑 GBP' },
  { code: 'TWD', name: '新台币 TWD' }
]

export default {
  data() {
    return {
      types: [
        { value: 'EXPENSE', label: '支出' },
        { value: 'INCOME', label: '收入' },
        { value: 'TRANSFER', label: '转账' }
      ],
      type: 'EXPENSE',
      amount: '',
      occurredDate: today(),
      remark: '',
      accounts: [],
      categories: [],
      selectedCategoryId: null,
      accountIndex: 0,
      toIndex: 0,
      submitting: false,

      fxEnabled: false,
      currencyIndex: 0,
      originalAmount: '',
      exchangeRate: '',

      // AA 分摊
      members: [],
      aaEnabled: false,
      shareUserIds: []
    }
  },
  computed: {
    /** 转账借用支出分类（后端要求 categoryId 必填） */
    filteredCategories() {
      const target = this.type === 'INCOME' ? 'INCOME' : 'EXPENSE'
      return this.categories.filter(c => c.type === target)
    },
    accountNames() {
      return this.accounts.map(a => (a.icon ? a.icon + ' ' : '') + a.name)
    },
    selectedAccount() {
      return this.accounts[this.accountIndex] || null
    },
    currencyNames() {
      return CURRENCIES.map(c => c.name)
    }
  },
  watch: {
    type() {
      // 切换类型后分类列表变化，重置选中项
      const list = this.filteredCategories
      this.selectedCategoryId = list.length ? list[0].id : null
      this.toIndex = 0
    }
  },
  onShow() {
    uni.$emit('ledger-unread-refresh')
    this.loadConfig()
  },
  methods: {
    async loadConfig() {
      try {
        const [accounts, categories, members] = await Promise.all([
          ledgerApi.accounts(),
          ledgerApi.categories(),
          familyApi.members()
        ])
        this.accounts = accounts || []
        this.categories = categories || []
        this.members = members || []
        if (!this.shareUserIds.length && this.members.length) {
          const me = (getUser() || {}).userId
          this.shareUserIds = me ? [me] : []
        }
        if (!this.selectedCategoryId) {
          const list = this.filteredCategories
          this.selectedCategoryId = list.length ? list[0].id : null
        }
        if (this.accountIndex >= this.accounts.length) this.accountIndex = 0
      } catch (e) {
        showError(e)
      }
    },

    switchType(value) {
      this.type = value
    },

    onDateChange(e) {
      this.occurredDate = e.detail.value
    },

    onAccountChange(e) {
      this.accountIndex = Number(e.detail.value)
    },

    onToChange(e) {
      this.toIndex = Number(e.detail.value)
    },

    onAaChange(e) {
      this.aaEnabled = e.detail.value
      if (this.aaEnabled && !this.shareUserIds.length) {
        const me = (getUser() || {}).userId
        if (me) this.shareUserIds = [me]
      }
    },
    isSelected(userId) {
      return this.shareUserIds.some(id => String(id) === String(userId))
    },
    toggleMember(userId) {
      const i = this.shareUserIds.findIndex(id => String(id) === String(userId))
      if (i >= 0) this.shareUserIds.splice(i, 1)
      else this.shareUserIds.push(userId)
    },

    syncFxAmount() {
      const orig = Number(this.originalAmount)
      const rate = Number(this.exchangeRate)
      if (orig > 0 && rate > 0) {
        this.amount = (orig * rate).toFixed(2)
      }
    },

    goAi() {
      uni.navigateTo({ url: '/pages/add/ai' })
    },

    async submit() {
      if (!this.selectedCategoryId) {
        return uni.showToast({ title: '请选择分类', icon: 'none' })
      }
      const account = this.selectedAccount
      if (!account) {
        return uni.showToast({ title: '请先添加资金账户', icon: 'none' })
      }

      const payload = {
        accountId: account.id,
        categoryId: this.selectedCategoryId,
        type: this.type,
        occurredDate: this.occurredDate,
        remark: (this.remark || '').trim()
      }

      if (this.fxEnabled) {
        const orig = Number(this.originalAmount)
        const rate = Number(this.exchangeRate)
        if (!orig || orig <= 0) return uni.showToast({ title: '请输入原币金额', icon: 'none' })
        if (!rate || rate <= 0) return uni.showToast({ title: '请输入有效汇率', icon: 'none' })
        const originalAmountCent = yuanToCent(orig)
        payload.currency = CURRENCIES[this.currencyIndex].code
        payload.originalAmountCent = originalAmountCent
        payload.exchangeRate = rate
        payload.amountCent = Math.round(originalAmountCent * rate)
      } else {
        const yuan = Number(this.amount)
        if (!yuan || yuan <= 0) {
          return uni.showToast({ title: '请输入有效金额', icon: 'none' })
        }
        payload.amountCent = yuanToCent(yuan)
      }

      if (this.type === 'TRANSFER') {
        const to = this.accounts[this.toIndex]
        if (!to) return uni.showToast({ title: '请选择转入账户', icon: 'none' })
        if (to.id === account.id) return uni.showToast({ title: '转入转出账户不能相同', icon: 'none' })
        payload.toAccountId = to.id
      }

      if (this.type === 'EXPENSE' && this.aaEnabled) {
        if (this.shareUserIds.length < 2) {
          return uni.showToast({ title: 'AA 至少选择 2 位成员', icon: 'none' })
        }
        payload.shareUserIds = this.shareUserIds
      }

      this.submitting = true
      try {
        await txApi.create(payload)
        toast('记账成功')
        this.amount = ''
        this.remark = ''
        this.originalAmount = ''
        this.exchangeRate = ''
        this.fxEnabled = false
        await this.loadConfig()
        setTimeout(() => {
          uni.switchTab({ url: '/pages/index/index' })
        }, 600)
      } catch (e) {
        showError(e)
      } finally {
        this.submitting = false
      }
    }
  }
}
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding-top: 24rpx;
}

/* AI 入口 */
.ai-entry {
  display: flex;
  align-items: center;
  margin: 0 24rpx 24rpx;
  padding: 26rpx 28rpx;
  border-radius: 24rpx;
  background: linear-gradient(120deg, #fdeee6 0%, #fdeee6 100%);
  border: 1rpx solid var(--primary-light);
  box-shadow: 0 6rpx 20rpx rgba(194, 112, 63, 0.06);
}

.ai-icon {
  width: 80rpx;
  height: 80rpx;
  border-radius: 22rpx;
  background: var(--card);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 20rpx;
  flex-shrink: 0;
  box-shadow: 0 4rpx 14rpx rgba(194, 112, 63, 0.1);
  position: relative;
}
.ai-icon::after {
  content: '';
  width: 44rpx;
  height: 44rpx;
  background-color: var(--primary);
  -webkit-mask-position: center; -webkit-mask-repeat: no-repeat; -webkit-mask-size: contain;
  mask-position: center; mask-repeat: no-repeat; mask-size: contain;
  -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M12 2l1.9 5.6L19.5 9.5l-5.6 1.9L12 17l-1.9-5.6L4.5 9.5l5.6-1.9z'/%3E%3Cpath d='M19 15l.9 2.6 2.6.9-2.6.9L19 22l-.9-2.6-2.6-.9 2.6-.9z'/%3E%3C/svg%3E");
  mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M12 2l1.9 5.6L19.5 9.5l-5.6 1.9L12 17l-1.9-5.6L4.5 9.5l5.6-1.9z'/%3E%3Cpath d='M19 15l.9 2.6 2.6.9-2.6.9L19 22l-.9-2.6-2.6-.9 2.6-.9z'/%3E%3C/svg%3E");
}

.ai-text { flex: 1; }

.ai-title {
  font-size: 29rpx;
  font-weight: 700;
  color: var(--primary-dark);
}

.ai-sub {
  font-size: 23rpx;
  color: var(--text-sub);
  margin-top: 6rpx;
}

.ai-arrow {
  font-size: 40rpx;
  color: var(--primary);
}

/* 表单 */
.form-card {
  padding-top: 32rpx;
}

.type-switch {
  display: flex;
  background: var(--track);
  border-radius: 100rpx;
  padding: 6rpx;
  margin-bottom: 36rpx;
}

.type-btn {
  flex: 1;
  text-align: center;
  padding: 18rpx 0;
  font-size: 27rpx;
  color: var(--text-sub);
  border-radius: 100rpx;
  transition: all 0.15s;
}

.type-btn.active {
  background: var(--card);
  color: var(--primary);
  font-weight: 700;
  box-shadow: 0 4rpx 14rpx rgba(194, 112, 63, 0.16);
}

/* 金额区：赤陶橙渐变强调卡，视觉焦点 */
.amount-row {
  display: flex;
  align-items: flex-end;
  padding: 30rpx 28rpx 34rpx;
  background: linear-gradient(120deg, #c2703f 0%, #c2703f 55%, #d98a5a 100%);
  border-radius: 24rpx;
  margin-bottom: 20rpx;
  box-shadow: 0 14rpx 34rpx rgba(194, 112, 63, 0.28);
  position: relative;
  overflow: hidden;
}
.amount-row::after {
  content: '';
  position: absolute;
  right: -40rpx;
  top: -60rpx;
  width: 200rpx;
  height: 200rpx;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.08);
  pointer-events: none;
}

.currency {
  font-size: 48rpx;
  font-weight: 700;
  color: rgba(255, 255, 255, 0.9);
  margin-right: 12rpx;
  line-height: 1.2;
}

.amount-input {
  flex: 1;
  font-size: 80rpx;
  font-weight: 800;
  color: #fff;
  background: transparent;
  height: 96rpx;
  line-height: 96rpx;
  letter-spacing: -2rpx;
  border: none;
  outline: none;
}

.amount-ph {
  color: rgba(255, 255, 255, 0.5);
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

.section-label {
  font-size: 24rpx;
  color: var(--text-sub);
  font-weight: 600;
  margin: 30rpx 0 18rpx;
}

.cat-grid {
  display: flex;
  flex-wrap: wrap;
  margin: 0 -8rpx;
}

.cat-cell {
  width: 25%;
  padding: 6rpx 8rpx;
  box-sizing: border-box;
}

.cat-cell > text {
  display: block;
}

.cat-emoji {
  font-size: 40rpx;
  text-align: center;
  padding: 18rpx 0 8rpx;
  background: var(--bg);
  border-radius: 18rpx 18rpx 0 0;
  transition: all 0.15s;
}

.cat-text {
  font-size: 22rpx;
  color: var(--text-sub);
  text-align: center;
  padding: 8rpx 0 14rpx;
  background: var(--bg);
  border-radius: 0 0 18rpx 18rpx;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  transition: all 0.15s;
}

.cat-cell.selected .cat-emoji {
  background: var(--primary-light);
  transform: translateY(-2rpx);
}

.cat-cell.selected .cat-text {
  background: var(--primary-light);
  color: var(--primary);
  font-weight: 700;
}

.ph { color: var(--text-sub); }

.submit-btn {
  margin-top: 48rpx;
}

/* AA 分摊 */
.aa-label { display: flex; align-items: center; gap: 12rpx; }
.aa-hint { font-size: 21rpx; color: var(--text-sub); font-weight: 400; }
.aa-box {
  background: var(--card-soft);
  border: 1rpx solid var(--primary-light);
  border-radius: 18rpx;
  padding: 20rpx 24rpx;
}
.aa-switch-row { display: flex; align-items: center; justify-content: space-between; }
.aa-switch-text { font-size: 26rpx; color: var(--text); font-weight: 600; }
.aa-members { margin-top: 16rpx; padding-top: 16rpx; border-top: 1rpx solid var(--primary-light); }
.aa-tip { display: block; font-size: 21rpx; color: var(--text-sub); margin-bottom: 14rpx; }
.aa-chips { display: flex; flex-wrap: wrap; gap: 14rpx; }
.aa-chip {
  padding: 12rpx 22rpx; border-radius: 999rpx;
  background: var(--card); border: 1rpx solid var(--border);
  font-size: 24rpx; color: var(--text-sub);
}
.aa-chip.selected {
  background: var(--primary); border-color: var(--primary); color: var(--card); font-weight: 700;
}
.fx-input {
  text-align: right;
  font-size: 27rpx;
  color: var(--primary);
  font-weight: 600;
  min-width: 200rpx;
}

.bottom-space { height: 60rpx; }
</style>
