<template>
  <view class="page" :class="themeClass">
    <AppHeader title="账单明细" />
    <!-- 月份：胶囊 -->
    <view class="month-bar">
      <view class="month-pill">
        <view class="month-btn" @click="changeMonth(-1)">‹</view>
        <view class="month-text">{{ monthText }}</view>
        <view class="month-btn" @click="changeMonth(1)">›</view>
      </view>
    </view>

    <!-- 筛选 -->
    <view class="filter-bar">
      <picker class="filter-item" mode="selector" :range="typeNames" :value="typeIndex" @change="onTypeChange">
        <view class="filter-box">{{ typeNames[typeIndex] }}</view>
      </picker>
      <picker class="filter-item" mode="selector" :range="accNames" :value="accIndex" @change="onAccChange">
        <view class="filter-box">{{ accNames[accIndex] }}</view>
      </picker>
      <picker class="filter-item" mode="selector" :range="catNames" :value="catIndex" @change="onCatChange">
        <view class="filter-box">{{ catNames[catIndex] }}</view>
      </picker>
    </view>

    <!-- 搜索 -->
    <view class="search-bar">
      <input class="search-input" v-model="keyword" placeholder="搜索备注或分类名" confirm-type="search" @confirm="reload" />
      <view class="search-btn" @click="reload">搜索</view>
      <view v-if="keyword" class="search-clear" @click="clearSearch">✕</view>
    </view>

    <!-- 汇总：三色数据卡 -->
    <view class="summary">
      <view class="sum-card count">
        <view class="sum-label">笔数</view>
        <view class="sum-val">{{ total }}</view>
      </view>
      <view class="sum-card expense">
        <view class="sum-label">支出</view>
        <view class="sum-val">{{ fmtCent(sumExpense) }}</view>
      </view>
      <view class="sum-card income">
        <view class="sum-label">收入</view>
        <view class="sum-val">{{ fmtCent(sumIncome) }}</view>
      </view>
    </view>

    <!-- 列表 -->
    <view class="card list-card">
      <view v-if="loading && !records.length" class="loading-box">加载中…</view>
      <view v-else-if="!records.length" class="empty">本月暂无账单</view>
      <view v-else>
        <view class="tx-item" v-for="r in records" :key="r.id" @longpress="removeOne(r)">
          <view class="tx-icon">{{ catIcon(r.categoryId, r.type) }}</view>
          <view class="tx-info">
            <view class="tx-name">{{ r.categoryName || typeName(r.type) }}</view>
            <view class="tx-meta">
              {{ r.occurredDate }} · {{ r.accountName || '' }}
              <text v-if="r.remark"> · {{ r.remark }}</text>
              <text v-if="r.memberName"> · {{ r.memberName }}</text>
            </view>
          </view>
          <view class="tx-right">
            <view class="tx-amt" :class="amountClass(r.type)">{{ amountText(r) }}</view>
            <view class="tx-ops">
              <view v-if="r.type === 'EXPENSE'" class="tx-edit" @click.stop="openShares(r)">AA</view>
              <view class="tx-edit" @click.stop="openEdit(r)">编辑</view>
              <view class="tx-del" @click.stop="removeOne(r)">删除</view>
            </view>
          </view>
        </view>

        <view class="load-more">
          <text v-if="loading">加载中…</text>
          <text v-else-if="page >= pages">— 已加载全部 —</text>
          <text v-else @click="loadMore">上拉或点击加载更多</text>
        </view>
      </view>
    </view>

    <view class="tip">点击「编辑」可修改账单，账户余额自动同步调整</view>

    <FormSheet v-model="editOpen" title="编辑账单" @confirm="saveEdit">
      <view class="field">
        <text class="field-label">金额（人民币元）</text>
        <input class="input-box" v-model="editForm.amount" type="digit" placeholder="0.00" placeholder-class="ph" />
      </view>
      <view class="field">
        <text class="field-label">类型</text>
        <picker mode="selector" :range="typeNames.slice(1)" :value="editTypeIndex" @change="e => onEditTypeChange(Number(e.detail.value))">
          <view class="input-box">{{ typeNames.slice(1)[editTypeIndex] }} ›</view>
        </picker>
      </view>
      <view class="field">
        <text class="field-label">分类</text>
        <picker mode="selector" :range="editCatNames" :value="editCatIndex" @change="e => editCatIndex = Number(e.detail.value)">
          <view class="input-box">{{ editCatNames[editCatIndex] || '请选择' }} ›</view>
        </picker>
      </view>
      <view class="field">
        <text class="field-label">账户</text>
        <picker mode="selector" :range="accNames.slice(1)" :value="editAccIndex" @change="e => editAccIndex = Number(e.detail.value)">
          <view class="input-box">{{ accNames.slice(1)[editAccIndex] || '请选择' }} ›</view>
        </picker>
      </view>
      <view v-if="editForm.type === 'TRANSFER'" class="field">
        <text class="field-label">转入账户</text>
        <picker mode="selector" :range="accNames.slice(1)" :value="editToIndex" @change="e => editToIndex = Number(e.detail.value)">
          <view class="input-box">{{ accNames.slice(1)[editToIndex] || '请选择' }} ›</view>
        </picker>
      </view>
      <view class="field">
        <text class="field-label">日期</text>
        <picker mode="date" :value="editForm.occurredDate" @change="e => editForm.occurredDate = e.detail.value">
          <view class="input-box">{{ editForm.occurredDate }} ›</view>
        </picker>
      </view>
      <view class="field">
        <text class="field-label">备注</text>
        <input class="input-box" v-model="editForm.remark" placeholder="选填" placeholder-class="ph" />
      </view>
      <view class="fx-box">
        <view class="aa-switch-row">
          <text>外币记账（可选）</text>
          <switch :checked="editFxEnabled" color="#c2703f" @change="e => editFxEnabled = e.detail.value" />
        </view>
        <view v-if="editFxEnabled">
          <view class="field">
            <text class="field-label">币种</text>
            <picker mode="selector" :range="currencyNames" :value="editCurrencyIndex" @change="e => editCurrencyIndex = Number(e.detail.value)">
              <view class="input-box">{{ currencyNames[editCurrencyIndex] }} ›</view>
            </picker>
          </view>
          <view class="field">
            <text class="field-label">原币金额</text>
            <input class="input-box" v-model="editForm.originalAmount" type="digit" placeholder="原币金额" placeholder-class="ph" />
          </view>
          <view class="field">
            <text class="field-label">汇率（原币→人民币）</text>
            <input class="input-box" v-model="editForm.exchangeRate" type="digit" placeholder="例如 7.2" placeholder-class="ph" />
          </view>
        </view>
      </view>
      <view v-if="editForm.type === 'EXPENSE'" class="fx-box">
        <view class="aa-switch-row">
          <text>AA 分摊</text>
          <switch :checked="editAaEnabled" color="#c2703f" @change="onEditAaChange" />
        </view>
        <view v-if="editAaEnabled" class="aa-chips">
          <view v-for="m in members" :key="m.userId"
                class="aa-chip" :class="{ selected: isEditSelected(m.userId) }"
                @click="toggleEditMember(m.userId)">
            {{ (m.nickname || '成员').slice(0, 4) }}
          </view>
        </view>
      </view>
    </FormSheet>

    <FormSheet v-model="sharesOpen" title="AA 分摊明细" :showConfirm="false">
      <view v-if="sharesLoading" class="empty">加载中…</view>
      <view v-else-if="!shareRows.length" class="empty">这笔账单没有 AA 分摊</view>
      <view v-else>
        <view v-for="s in shareRows" :key="s.userId" class="share-row">
          <text class="share-name">{{ s.nickname }}</text>
          <text class="share-amt">{{ fmtCent(s.shareCent) }}</text>
          <text class="share-state">{{ s.settled ? '已结' : '未结' }}</text>
        </view>
      </view>
    </FormSheet>

    <view class="bottom-space"></view>
  </view>
</template>

<script>
import { txApi, ledgerApi, familyApi, aaApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { fmtCent, currentMonth, monthLabel, shiftMonth, confirmModal, toast, today, yuanToCent, getUser } from '../../common/util.js'
import FormSheet from '../../components/FormSheet.vue'

const CURRENCIES = [
  { code: 'USD', name: '美元 USD' },
  { code: 'HKD', name: '港币 HKD' },
  { code: 'JPY', name: '日元 JPY' },
  { code: 'EUR', name: '欧元 EUR' },
  { code: 'GBP', name: '英镑 GBP' },
  { code: 'TWD', name: '新台币 TWD' }
]

export default {
  components: { FormSheet },
  data() {
    return {
      month: currentMonth(),
      page: 1,
      size: 15,
      total: 0,
      pages: 1,
      records: [],
      loading: false,
      typeNames: ['全部类型', '支出', '收入', '转账'],
      typeValues: ['', 'EXPENSE', 'INCOME', 'TRANSFER'],
      typeIndex: 0,
      accounts: [],
      accIndex: 0,
      categories: [],
      catIndex: 0,
      keyword: '',
      members: [],

      editOpen: false,
      editingId: null,
      editForm: {
        amount: '', type: 'EXPENSE', occurredDate: today(), remark: '',
        originalAmount: '', exchangeRate: ''
      },
      editTypeIndex: 0,
      editCatIndex: 0,
      editAccIndex: 0,
      editToIndex: 0,
      editFxEnabled: false,
      editCurrencyIndex: 0,
      editAaEnabled: false,
      editShareUserIds: [],

      sharesOpen: false,
      sharesLoading: false,
      shareRows: []
    }
  },
  computed: {
    monthText() {
      return monthLabel(this.month)
    },
    accNames() {
      return ['全部账户', ...this.accounts.map(a => a.name)]
    },
    catNames() {
      return ['全部分类', ...this.categories.map(c => c.name)]
    },
    editCats() {
      const t = this.editForm.type
      return this.categories.filter(c => c.type === (t === 'INCOME' ? 'INCOME' : 'EXPENSE'))
    },
    editCatNames() {
      return this.editCats.map(c => c.name)
    },
    currencyNames() {
      return CURRENCIES.map(c => c.name)
    },
    sumExpense() {
      return this.records.filter(r => r.type === 'EXPENSE').reduce((s, r) => s + Number(r.amountCent || 0), 0)
    },
    sumIncome() {
      return this.records.filter(r => r.type === 'INCOME').reduce((s, r) => s + Number(r.amountCent || 0), 0)
    }
  },
  onShow() {
    uni.$emit('ledger-unread-refresh')
    this.loadConfig()
    this.reload()
  },
  onPullDownRefresh() {
    this.reload().then(() => uni.stopPullDownRefresh())
  },
  onReachBottom() {
    if (this.page < this.pages && !this.loading) {
      this.loadMore()
    }
  },
  methods: {
    fmtCent,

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
      } catch (e) {
        // 静默失败，不打断列表展示
      }
    },

    changeMonth(delta) {
      this.month = shiftMonth(this.month, delta)
      this.reload()
    },

    onTypeChange(e) {
      this.typeIndex = Number(e.detail.value)
      this.reload()
    },
    onAccChange(e) {
      this.accIndex = Number(e.detail.value)
      this.reload()
    },
    onCatChange(e) {
      this.catIndex = Number(e.detail.value)
      this.reload()
    },

    buildQuery(page) {
      const q = { month: this.month, page, size: this.size }
      const t = this.typeValues[this.typeIndex]
      if (t) q.type = t
      if (this.accIndex > 0) q.accountId = this.accounts[this.accIndex - 1].id
      if (this.catIndex > 0) q.categoryId = this.categories[this.catIndex - 1].id
      if (this.keyword) q.keyword = this.keyword
      return q
    },

    clearSearch() {
      this.keyword = ''
      this.reload()
    },

    async reload() {
      this.page = 1
      this.loading = true
      try {
        const data = await txApi.list(this.buildQuery(1))
        this.records = (data && data.records) || []
        this.total = (data && data.total) || 0
        this.pages = (data && data.pages) || 1
      } catch (e) {
        showError(e)
      } finally {
        this.loading = false
      }
    },

    async loadMore() {
      if (this.loading) return
      this.loading = true
      try {
        const next = this.page + 1
        const data = await txApi.list(this.buildQuery(next))
        this.page = next
        this.records = this.records.concat((data && data.records) || [])
        this.total = (data && data.total) || this.total
        this.pages = (data && data.pages) || this.pages
      } catch (e) {
        showError(e)
      } finally {
        this.loading = false
      }
    },

    openEdit(r) {
      this.editingId = r.id
      const hasFx = !!(r.currency && r.currency !== 'CNY')
      this.editForm = {
        amount: (Number(r.amountCent || 0) / 100).toFixed(2),
        type: r.type || 'EXPENSE',
        occurredDate: String(r.occurredDate || today()).slice(0, 10),
        remark: r.remark || '',
        originalAmount: hasFx && r.originalAmountCent != null
          ? (Number(r.originalAmountCent) / 100).toFixed(2) : '',
        exchangeRate: hasFx && r.exchangeRate != null ? String(r.exchangeRate) : ''
      }
      this.editFxEnabled = hasFx
      const ciFx = CURRENCIES.findIndex(c => c.code === (r.currency || '').toUpperCase())
      this.editCurrencyIndex = ciFx >= 0 ? ciFx : 0
      this.editTypeIndex = Math.max(0, ['EXPENSE', 'INCOME', 'TRANSFER'].indexOf(this.editForm.type))
      const ai = this.accounts.findIndex(a => String(a.id) === String(r.accountId))
      this.editAccIndex = ai >= 0 ? ai : 0
      const ti = this.accounts.findIndex(a => String(a.id) === String(r.toAccountId))
      this.editToIndex = ti >= 0 ? ti : 0
      this.$nextTick(() => {
        const ci = this.editCats.findIndex(c => String(c.id) === String(r.categoryId))
        this.editCatIndex = ci >= 0 ? ci : 0
      })
      this.editAaEnabled = false
      this.editShareUserIds = []
      this.editOpen = true
      if (r.type === 'EXPENSE') this.prefetchEditShares(r.id)
    },
    async prefetchEditShares(txId) {
      try {
        const list = await aaApi.shares(txId)
        if (list && list.length) {
          this.editAaEnabled = true
          this.editShareUserIds = list.map(s => s.userId)
        }
      } catch (e) { /* 忽略 */ }
    },
    onEditTypeChange(index) {
      this.editTypeIndex = index
      this.editForm.type = ['EXPENSE', 'INCOME', 'TRANSFER'][index]
      this.editCatIndex = 0
      if (this.editForm.type !== 'EXPENSE') {
        this.editAaEnabled = false
        this.editShareUserIds = []
      }
    },
    onEditAaChange(e) {
      this.editAaEnabled = e.detail.value
      if (this.editAaEnabled && !this.editShareUserIds.length) {
        const me = (getUser() || {}).userId
        if (me) this.editShareUserIds = [me]
      }
    },
    isEditSelected(userId) {
      return this.editShareUserIds.some(id => String(id) === String(userId))
    },
    toggleEditMember(userId) {
      const i = this.editShareUserIds.findIndex(id => String(id) === String(userId))
      if (i >= 0) this.editShareUserIds.splice(i, 1)
      else this.editShareUserIds.push(userId)
    },

    async saveEdit() {
      const account = this.accounts[this.editAccIndex]
      if (!account) return toast('请选择账户')

      const payload = {
        type: this.editForm.type,
        accountId: account.id,
        categoryId: this.editForm.type === 'TRANSFER' ? null : (this.editCats[this.editCatIndex] || {}).id,
        occurredDate: this.editForm.occurredDate,
        remark: (this.editForm.remark || '').trim()
      }
      if (this.editForm.type !== 'TRANSFER' && !payload.categoryId) return toast('请选择分类')

      if (this.editForm.type === 'TRANSFER') {
        const to = this.accounts[this.editToIndex]
        if (!to) return toast('请选择转入账户')
        if (String(to.id) === String(account.id)) return toast('转入转出账户不能相同')
        payload.toAccountId = to.id
      }

      if (this.editFxEnabled) {
        const orig = Number(this.editForm.originalAmount)
        const rate = Number(this.editForm.exchangeRate)
        if (!orig || orig <= 0) return toast('请输入原币金额')
        if (!rate || rate <= 0) return toast('请输入有效汇率')
        const currency = CURRENCIES[this.editCurrencyIndex].code
        const originalAmountCent = yuanToCent(orig)
        payload.currency = currency
        payload.originalAmountCent = originalAmountCent
        payload.exchangeRate = rate
        payload.amountCent = Math.round(originalAmountCent * rate)
      } else {
        const yuan = Number(this.editForm.amount)
        if (!yuan || yuan <= 0) return toast('请输入有效金额')
        payload.amountCent = yuanToCent(yuan)
        payload.currency = 'CNY'
      }

      if (this.editForm.type === 'EXPENSE') {
        if (this.editAaEnabled) {
          if (this.editShareUserIds.length < 2) return toast('AA 至少选择 2 位成员')
          payload.shareUserIds = this.editShareUserIds
        } else {
          payload.shareUserIds = []
        }
      }

      try {
        await txApi.update(this.editingId, payload)
        this.editOpen = false
        toast('已更新')
        await this.reload()
      } catch (e) {
        showError(e)
      }
    },

    async openShares(r) {
      this.sharesOpen = true
      this.sharesLoading = true
      this.shareRows = []
      try {
        const list = await aaApi.shares(r.id)
        const nameMap = {}
        this.members.forEach(m => { nameMap[String(m.userId)] = m.nickname || '成员' })
        this.shareRows = (list || []).map(s => ({
          userId: s.userId,
          nickname: nameMap[String(s.userId)] || ('用户' + s.userId),
          shareCent: s.shareCent,
          settled: Number(s.settled) === 1
        }))
      } catch (e) {
        showError(e)
        this.sharesOpen = false
      } finally {
        this.sharesLoading = false
      }
    },

    async removeOne(r) {
      const ok = await confirmModal('删除账单', '删除后账户余额会自动回滚，确定删除这笔账单？', '删除')
      if (!ok) return
      try {
        await txApi.remove(r.id)
        toast('已删除')
        await this.reload()
      } catch (e) {
        showError(e)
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
      return sign + fmtCent(r.amountCent)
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

.filter-bar {
  display: flex;
  padding: 0 24rpx 16rpx;
}

.search-bar {
  display: flex;
  align-items: center;
  padding: 0 24rpx 24rpx;
  gap: 14rpx;
}

.search-input {
  flex: 1;
  min-height: 72rpx;
  background: var(--card);
  border-radius: 100rpx;
  padding: 24rpx 32rpx;
  font-size: 30rpx;
  color: var(--text);
}

.search-btn {
  padding: 24rpx 34rpx;
  background: var(--primary);
  color: var(--card);
  font-size: 30rpx;
  font-weight: 600;
  border-radius: 100rpx;
}

.search-clear {
  width: 56rpx;
  height: 56rpx;
  line-height: 56rpx;
  text-align: center;
  background: var(--border);
  color: var(--text-sub);
  border-radius: 50%;
  font-size: 26rpx;
}

.filter-item {
  flex: 1;
}

.filter-item:nth-child(2) {
  margin: 0 12rpx;
}

.filter-box {
  background: var(--card);
  border-radius: 14rpx;
  padding: 18rpx 12rpx;
  font-size: 24rpx;
  color: #7a6a58;
  text-align: center;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  box-shadow: 0 4rpx 16rpx rgba(61, 50, 41, 0.05);
}

.summary {
  display: flex;
  gap: 14rpx;
  padding: 4rpx 24rpx 22rpx;
}
.sum-card {
  flex: 1;
  border-radius: 18rpx;
  padding: 18rpx 8rpx 16rpx;
  text-align: center;
  position: relative;
  overflow: hidden;
}
.sum-card::before {
  content: '';
  position: absolute;
  left: 0; top: 0; right: 0; height: 5rpx;
}
.sum-card.count::before  { background: linear-gradient(90deg, #c9a227, #d4b256); }
.sum-card.expense::before { background: linear-gradient(90deg, #c2703f, #e59a68); }
.sum-card.income::before  { background: linear-gradient(90deg, #5c8a5a, #7fb078); }
.sum-card.count  { background: var(--primary-light); }
.sum-card.expense { background: rgba(240, 67, 95, 0.08); }
.sum-card.income  { background: rgba(92, 138, 90, 0.09); }
.sum-label { font-size: 22rpx; color: var(--text-sub); margin-bottom: 8rpx; }
.sum-val { font-size: 30rpx; font-weight: 800; letter-spacing: -0.5rpx; }
.sum-card.count .sum-val  { color: var(--primary); }
.sum-card.expense .sum-val { color: var(--expense); }
.sum-card.income .sum-val  { color: var(--income); }

.strong {
  font-weight: 700;
  color: var(--text);
}

.list-card {
  padding-top: 10rpx;
  padding-bottom: 10rpx;
}

.tx-item {
  display: flex;
  align-items: center;
  padding: 22rpx 0;
  border-bottom: 1rpx solid var(--border);
}

.tx-item:last-child { border-bottom: none; }

.tx-icon {
  width: 76rpx;
  height: 76rpx;
  border-radius: 22rpx;
  background: var(--primary-light);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 36rpx;
  margin-right: 20rpx;
  flex-shrink: 0;
}

.tx-info {
  flex: 1;
  min-width: 0;
}

.tx-name {
  font-size: 28rpx;
  font-weight: 600;
  color: var(--text);
}

.tx-meta {
  font-size: 22rpx;
  color: var(--text-sub);
  margin-top: 6rpx;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.tx-right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  margin-left: 16rpx;
  flex-shrink: 0;
}

.tx-amt {
  font-size: 30rpx;
  font-weight: 700;
}

.tx-ops {
  display: flex;
  gap: 10rpx;
  margin-top: 8rpx;
}

.tx-del, .tx-edit {
  font-size: 21rpx;
  color: var(--text-sub);
  padding: 4rpx 10rpx;
  border: 1rpx solid var(--track);
  border-radius: 100rpx;
}

.tx-edit { color: var(--primary); border-color: var(--primary-light); background: var(--card-soft); }

.load-more {
  text-align: center;
  font-size: 23rpx;
  color: var(--text-sub);
  padding: 26rpx 0;
}

.tip {
  text-align: center;
  font-size: 21rpx;
  color: var(--text-sub);
  padding: 8rpx 0;
}

.bottom-space { height: 40rpx; }

.field { margin-bottom: 22rpx; }
.field-label { display: block; font-size: 24rpx; color: var(--text-sub); margin-bottom: 10rpx; }
.input-box {
  background: var(--card-soft);
  border: 1rpx solid var(--border);
  border-radius: 14rpx;
  padding: 20rpx 22rpx;
  font-size: 28rpx;
  color: var(--text);
}
.ph { color: var(--text-sub); }
.fx-box {
  background: var(--card-soft);
  border: 1rpx solid var(--primary-light);
  border-radius: 18rpx;
  padding: 18rpx 20rpx;
  margin-bottom: 18rpx;
}
.aa-switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 26rpx;
  color: var(--text);
  font-weight: 600;
  margin-bottom: 8rpx;
}
.aa-chips { display: flex; flex-wrap: wrap; gap: 14rpx; margin-top: 12rpx; }
.aa-chip {
  padding: 12rpx 22rpx; border-radius: 999rpx;
  background: var(--card); border: 1rpx solid var(--border);
  font-size: 24rpx; color: var(--text-sub);
}
.aa-chip.selected {
  background: var(--primary); border-color: var(--primary); color: var(--card); font-weight: 700;
}
.share-row {
  display: flex; align-items: center; padding: 18rpx 0;
  border-bottom: 1rpx solid var(--border); font-size: 27rpx;
}
.share-name { flex: 1; color: var(--text); font-weight: 600; }
.share-amt { color: var(--primary); font-weight: 700; margin-right: 16rpx; }
.share-state { font-size: 22rpx; color: var(--text-sub); }
.empty { text-align: center; color: var(--text-sub); padding: 40rpx 0; font-size: 26rpx; }
</style>
