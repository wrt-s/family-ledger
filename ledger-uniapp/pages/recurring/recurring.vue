<template>
  <view class="page" :class="themeClass">
    <view class="tip-bar">房租、工资、订阅这类固定收支，设一次每月自动生成，不用再手动记。</view>

    <view class="card">
      <view class="card-head">
        <text class="card-title">我的周期规则</text>
        <text class="card-link" @click="openAdd">+ 添加规则</text>
      </view>
      <view v-if="!rules.length" class="empty">暂无周期规则</view>
      <view v-else>
        <view class="rule-item" v-for="r in rules" :key="r.id">
          <view class="rule-main">
            <view class="rule-head">
              <text class="rule-name">{{ r.name }}</text>
              <text class="rule-amt" :class="r.type === 'INCOME' ? 'c-income' : 'c-expense'">
                {{ r.type === 'INCOME' ? '+' : '-' }}{{ fmtCent(r.amountCent) }}
              </text>
            </view>
            <view class="rule-meta">
              每月 {{ r.dayOfMonth }} 号 · {{ r.accountName || '账户' }}<text v-if="r.categoryName"> · {{ r.categoryName }}</text>
            </view>
            <view class="rule-meta">上次生成：{{ r.lastRunMonth || '尚未生成' }}</view>
          </view>
          <view class="rule-ops">
            <text class="op" @click="toggle(r)">{{ r.enabled ? '暂停' : '启用' }}</text>
            <text class="op" @click="edit(r)">编辑</text>
            <text class="op danger" @click="remove(r)">删除</text>
          </view>
        </view>
      </view>
    </view>

    <view class="card">
      <view class="card-head"><text class="card-title">手动生成</text></view>
      <view class="gen-row">
        <text class="gen-label">立即生成本月账单</text>
        <text class="gen-btn" @click="generate">生成</text>
      </view>
      <view class="gen-tip">定时任务每月 1 号自动执行，这里可手动补生成。</view>
    </view>

    <FormSheet v-model="formOpen" :title="editing ? '编辑规则' : '添加规则'" @confirm="save">
      <view class="field">
        <text class="field-label">规则名称</text>
        <input class="input-box" v-model="form.name" placeholder="例如：房租" placeholder-class="ph" />
      </view>
      <view class="field">
        <text class="field-label">金额（元）</text>
        <input class="input-box" v-model="form.amount" type="digit" placeholder="0.00" placeholder-class="ph" />
      </view>
      <view class="field">
        <text class="field-label">类型</text>
        <picker mode="selector" :range="typeNames" :value="form.typeIndex" @change="e => form.typeIndex = Number(e.detail.value)">
          <view class="input-box">{{ typeNames[form.typeIndex] }} ›</view>
        </picker>
      </view>
      <view class="field">
        <text class="field-label">账户</text>
        <picker mode="selector" :range="accountNames" :value="form.accountIndex" @change="e => form.accountIndex = Number(e.detail.value)">
          <view class="input-box">{{ accountNames[form.accountIndex] || '请选择' }} ›</view>
        </picker>
      </view>
      <view class="field">
        <text class="field-label">分类</text>
        <picker mode="selector" :range="categoryNames" :value="form.categoryIndex" @change="e => form.categoryIndex = Number(e.detail.value)">
          <view class="input-box">{{ categoryNames[form.categoryIndex] || '请选择' }} ›</view>
        </picker>
      </view>
      <view class="field">
        <text class="field-label">每月几号（1-28）</text>
        <input class="input-box" v-model="form.day" type="number" placeholder="1" placeholder-class="ph" />
      </view>
      <view class="field">
        <text class="field-label">备注</text>
        <input class="input-box" v-model="form.remark" placeholder="选填" placeholder-class="ph" />
      </view>
    </FormSheet>

    <view class="bottom-space"></view>
  </view>
</template>

<script>
import { recurringApi, ledgerApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { fmtCent, confirmModal, toast, yuanToCent, sameId } from '../../common/util.js'
import FormSheet from '../../components/FormSheet.vue'

export default {
  components: { FormSheet },
  data() {
    return {
      rules: [],
      accounts: [],
      categories: [],
      formOpen: false,
      editing: false,
      editId: null,
      typeNames: ['支出', '收入'],
      form: { name: '', amount: '', typeIndex: 0, accountIndex: 0, categoryIndex: 0, day: '1', remark: '' }
    }
  },
  computed: {
    accountNames() { return this.accounts.map(a => a.name) },
    categoryNames() { return ['无分类', ...this.categories.map(c => c.name)] }
  },
  onShow() { this.loadAll() },
  methods: {
    fmtCent, sameId,
    async loadAll() {
      try {
        const [rules, accounts, categories] = await Promise.all([
          recurringApi.list(), ledgerApi.accounts(), ledgerApi.categories()
        ])
        this.rules = rules || []
        this.accounts = accounts || []
        this.categories = categories || []
      } catch (e) { showError(e) }
    },
    resetForm() {
      this.form = { name: '', amount: '', typeIndex: 0, accountIndex: 0, categoryIndex: 0, day: '1', remark: '' }
    },
    openAdd() {
      this.editing = false
      this.editId = null
      this.resetForm()
      this.formOpen = true
    },
    edit(r) {
      this.editing = true
      this.editId = r.id
      const accIdx = this.accounts.findIndex(a => sameId(a.id, r.accountId))
      const catIdx = r.categoryId ? this.categories.findIndex(c => sameId(c.id, r.categoryId)) + 1 : 0
      this.form = {
        name: r.name,
        amount: (Number(r.amountCent) / 100).toFixed(2),
        typeIndex: r.type === 'INCOME' ? 1 : 0,
        accountIndex: accIdx < 0 ? 0 : accIdx,
        categoryIndex: catIdx < 0 ? 0 : catIdx,
        day: String(r.dayOfMonth || 1),
        remark: r.remark || ''
      }
      this.formOpen = true
    },
    async save() {
      const name = (this.form.name || '').trim()
      const amount = yuanToCent(this.form.amount)
      if (!name) { toast('请输入规则名称'); return }
      if (!amount || amount <= 0) { toast('请输入有效金额'); return }
      const acc = this.accounts[this.form.accountIndex]
      if (!acc) { toast('请选择账户'); return }
      const cat = this.form.categoryIndex > 0 ? this.categories[this.form.categoryIndex - 1] : null
      const day = Number(this.form.day) || 1
      const payload = {
        name, amountCent: amount,
        type: ['EXPENSE', 'INCOME'][this.form.typeIndex],
        accountId: acc.id,
        categoryId: cat ? cat.id : null,
        dayOfMonth: Math.max(1, Math.min(28, day)),
        remark: this.form.remark || '',
        enabled: 1
      }
      try {
        if (this.editing) await recurringApi.update(this.editId, payload)
        else await recurringApi.create(payload)
        this.formOpen = false
        toast(this.editing ? '规则已更新' : '规则已添加', 'success')
        await this.loadAll()
      } catch (e) { showError(e) }
    },
    async toggle(r) {
      try { await recurringApi.toggle(r.id); await this.loadAll() } catch (e) { showError(e) }
    },
    async remove(r) {
      const ok = await confirmModal('删除规则', `确定删除「${r.name}」吗？已生成的账单不受影响。`, '删除')
      if (!ok) return
      try { await recurringApi.remove(r.id); toast('已删除', 'success'); await this.loadAll() } catch (e) { showError(e) }
    },
    async generate() {
      const ok = await confirmModal('手动生成', '立即为所有启用的规则生成本月账单？', '生成')
      if (!ok) return
      try {
        const r = await recurringApi.generate()
        toast(`已生成 ${r.generated || 0} 笔账单`, 'success')
        await this.loadAll()
      } catch (e) { showError(e) }
    }
  }
}
</script>

<style scoped>
.page { min-height: 100vh; padding-top: 20rpx; }
.tip-bar { margin: 0 24rpx 20rpx; padding: 20rpx 24rpx; background: var(--primary-light); color: var(--primary); font-size: 24rpx; border-radius: 16rpx; line-height: 1.6; }
.rule-item { display: flex; align-items: flex-start; padding: 20rpx 0; border-bottom: 1rpx solid var(--track); }
.rule-item:last-child { border-bottom: none; }
.rule-main { flex: 1; min-width: 0; }
.rule-head { display: flex; justify-content: space-between; align-items: center; }
.rule-name { font-size: 28rpx; font-weight: 600; color: var(--text); }
.rule-amt { font-size: 28rpx; font-weight: 700; }
.rule-meta { font-size: 22rpx; color: var(--text-sub); margin-top: 8rpx; }
.rule-ops { display: flex; flex-direction: column; margin-left: 16rpx; gap: 8rpx; }
.op { font-size: 22rpx; color: var(--primary); text-align: right; }
.op.danger { color: var(--expense); }
.gen-row { display: flex; justify-content: space-between; align-items: center; }
.gen-label { font-size: 27rpx; color: var(--text); }
.gen-btn { padding: 12rpx 32rpx; background: var(--primary); color: var(--card); font-size: 24rpx; border-radius: 100rpx; }
.gen-tip { font-size: 22rpx; color: var(--text-sub); margin-top: 14rpx; }
.field { margin-bottom: 20rpx; }
.field-label { display: block; font-size: 24rpx; color: var(--text-sub); margin-bottom: 10rpx; }
.input-box { background: #f7f1e8; border-radius: 12rpx; padding: 18rpx 20rpx; font-size: 26rpx; color: var(--text); }
.bottom-space { height: 40rpx; }
</style>
