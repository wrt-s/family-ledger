<template>
  <view class="page" :class="themeClass">
    <AppHeader title="我的" />
    <!-- 用户卡片 -->
    <view class="user-card">
      <view class="avatar" @click="changeAvatar">
        <image v-if="avatarSrc" class="avatar-img" :src="avatarSrc" mode="aspectFill" />
        <text v-else>{{ avatarText }}</text>
        <view class="avatar-edit">换</view>
      </view>
      <view class="user-info">
        <view class="nickname">{{ user.nickname || user.username || '用户' }}</view>
        <view class="role-tag">{{ roleName }}</view>
      </view>
      <view class="family-name">{{ family.name || '我的家庭' }}</view>
    </view>

    <!-- 报表速览模块（原 tab 入口，点击进报表分析） -->
    <view class="report-card" @click="goReport">
      <view class="rc-top">
        <view class="rc-title"><text class="title-icon cat"></text> 报表分析</view>
        <text class="rc-more">查看明细 ›</text>
      </view>
      <view class="rc-stats">
        <view class="rc-stat">
          <text class="rc-label">本月支出</text>
          <text class="rc-num expense">¥{{ money(report.totalExpenseCent) }}</text>
        </view>
        <view class="rc-stat">
          <text class="rc-label">本月收入</text>
          <text class="rc-num income">¥{{ money(report.totalIncomeCent) }}</text>
        </view>
        <view class="rc-stat">
          <text class="rc-label">本月结余</text>
          <text class="rc-num">¥{{ money(report.balanceCent) }}</text>
        </view>
      </view>
    </view>

    <!-- 家庭信息 -->
    <view class="card">
      <view class="card-head">
        <text class="card-title"><text class="title-icon fam"></text> 家庭信息</text>
      </view>
      <view class="row-item" @click="renameFamily">
        <text class="row-label">家庭名称</text>
        <text class="row-value">{{ family.name || '—' }}<text v-if="isOwner" class="rename-tip"> 改名 ›</text></text>
      </view>
      <view class="row-item">
        <text class="row-label">家庭成员</text>
        <text class="row-value">{{ family.memberCount || members.length }} 人</text>
      </view>
      <view class="row-item" @click="copyInvite">
        <text class="row-label">邀请码</text>
        <text class="row-value code">{{ family.inviteCode || '—' }} <text class="copy-tip">复制</text></text>
      </view>
    </view>

    <!-- 成员 -->
    <view class="card">
      <view class="card-head">
        <text class="card-title"><text class="title-icon mem"></text> 家庭成员</text>
      </view>
      <view v-if="!members.length" class="empty">暂无成员</view>
      <view v-else>
        <view class="member-item" v-for="m in members" :key="m.userId">
          <view class="m-avatar">{{ (m.nickname || '成').slice(0, 1) }}</view>
          <view class="m-name">
            {{ m.nickname || '家庭成员' }}
            <text v-if="m.userId === user.userId" class="me-tag">（我）</text>
          </view>
          <text class="m-role" :class="{ owner: m.role === 'OWNER' }">{{ m.roleName || roleMap[m.role] }}</text>
        </view>
      </view>
    </view>

    <!-- 资金账户 -->
    <view class="card">
      <view class="card-head">
        <text class="card-title"><text class="title-icon acc"></text> 资金账户</text>
        <view class="head-actions">
          <text class="card-link" @click="toggleShowArchived">{{ showArchived ? '隐藏归档' : '含归档' }}</text>
          <text v-if="canManageLedger" class="card-link" @click="toggleAccountForm">{{ showAccountForm ? '收起' : '+ 添加' }}</text>
        </view>
      </view>

      <view v-if="showAccountForm" class="sub-form">
        <view class="field">
          <text class="field-label">账户名称</text>
          <input class="input-box" v-model="accForm.name" placeholder="例如：招商银行卡" placeholder-class="ph" />
        </view>
        <view class="line-row">
          <text class="line-label">账户类型</text>
          <picker mode="selector" :range="accTypeNames" :value="accTypeIndex" @change="onAccTypeChange">
            <view class="picker-box">{{ accTypeNames[accTypeIndex] }} ›</view>
          </picker>
        </view>
        <view class="field">
          <text class="field-label">图标（emoji）</text>
          <input class="input-box" v-model="accForm.icon" maxlength="4" placeholder="💳" placeholder-class="ph" />
        </view>
        <view v-if="!editingAccountId" class="field">
          <text class="field-label">初始余额（元）</text>
          <input class="input-box" type="digit" v-model="accForm.balance" placeholder="0" placeholder-class="ph" />
        </view>
        <button class="btn-primary" :loading="saving" :disabled="saving" @click="saveAccount">{{ editingAccountId ? '保存修改' : '保存账户' }}</button>
      </view>

      <view v-if="!accounts.length" class="empty">暂无账户</view>
      <view v-else>
        <view class="account-item" v-for="a in accounts" :key="a.id">
          <text class="a-icon">{{ a.icon || '💳' }}</text>
          <view class="a-main">
            <text class="a-name">{{ a.name }}<text v-if="a.archived" class="archived-tag">已归档</text></text>
            <text class="a-balance">{{ fmtCent(a.balanceCent) }}</text>
          </view>
          <view v-if="canManageLedger" class="row-ops">
            <text class="op" @click="editAccount(a)">改</text>
            <text class="op" @click="toggleArchiveAccount(a)">{{ a.archived ? '恢复' : '归档' }}</text>
            <text class="op danger" @click="removeAccount(a)">删</text>
          </view>
        </view>
      </view>
    </view>

    <!-- 收支分类 -->
    <view class="card">
      <view class="card-head">
        <text class="card-title"><text class="title-icon cat"></text> 收支分类</text>
        <text v-if="canManageLedger" class="card-link" @click="toggleCategoryForm">{{ showCategoryForm ? '收起' : '+ 添加' }}</text>
      </view>

      <view v-if="showCategoryForm" class="sub-form">
        <view class="field">
          <text class="field-label">分类名称</text>
          <input class="input-box" v-model="catForm.name" placeholder="例如：宠物" placeholder-class="ph" />
        </view>
        <view v-if="!editingCategoryId" class="line-row">
          <text class="line-label">类型</text>
          <picker mode="selector" :range="catTypeNames" :value="catTypeIndex" @change="onCatTypeChange">
            <view class="picker-box">{{ catTypeNames[catTypeIndex] }} ›</view>
          </picker>
        </view>
        <view class="field">
          <text class="field-label">图标（emoji）</text>
          <input class="input-box" v-model="catForm.icon" maxlength="4" placeholder="📦" placeholder-class="ph" />
        </view>
        <button class="btn-primary" :loading="saving" :disabled="saving" @click="saveCategory">{{ editingCategoryId ? '保存修改' : '保存分类' }}</button>
      </view>

      <view class="cat-group">
        <text class="group-label">支出分类</text>
        <view class="chips">
          <view class="chip-wrap" v-for="c in expenseCategories" :key="c.id">
            <text class="chip" :class="{ archived: c.archived }" @click="canManageLedger && editCategory(c)">{{ c.icon }} {{ c.name }}</text>
            <text v-if="canManageLedger" class="chip-x" @click="removeCategory(c)">×</text>
          </view>
          <text v-if="!expenseCategories.length" class="empty-inline">暂无</text>
        </view>
      </view>
      <view class="cat-group">
        <text class="group-label">收入分类</text>
        <view class="chips">
          <view class="chip-wrap" v-for="c in incomeCategories" :key="c.id">
            <text class="chip income" :class="{ archived: c.archived }" @click="canManageLedger && editCategory(c)">{{ c.icon }} {{ c.name }}</text>
            <text v-if="canManageLedger" class="chip-x" @click="removeCategory(c)">×</text>
          </view>
          <text v-if="!incomeCategories.length" class="empty-inline">暂无</text>
        </view>
      </view>
    </view>

    <!-- 快捷入口 -->
    <view class="card">
      <view class="menu-row" @click="goAA">
        <view class="menu-icon ic-aa"></view>
        <text class="menu-text">AA 结算</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="goManage">
        <view class="menu-icon ic-home"></view>
        <text class="menu-text">家庭与成员管理</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="goReport">
        <view class="menu-icon ic-chart"></view>
        <text class="menu-text">报表分析</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="goReconcile">
        <view class="menu-icon ic-receipt"></view>
        <text class="menu-text">账户对账 / 导出</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="goBudget">
        <view class="menu-icon ic-target"></view>
        <text class="menu-text">预算管理</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="goRecurring">
        <view class="menu-icon ic-repeat"></view>
        <text class="menu-text">周期记账</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="goNotify">
        <view class="menu-icon ic-bell"></view>
        <text class="menu-text">消息通知</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="exportBackup">
        <view class="menu-icon ic-save"></view>
        <text class="menu-text">备份数据</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="importBackup">
        <view class="menu-icon ic-download"></view>
        <text class="menu-text">恢复数据</text>
        <text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="toggleAppTheme">
        <view class="menu-icon" :class="isDark ? 'ic-sun' : 'ic-moon'"></view>
        <text class="menu-text">{{ isDark ? '切换浅色主题' : '切换深色主题' }}</text>
        <text class="menu-arrow">›</text>
      </view>
    </view>

    <button class="btn-ghost logout" @click="doLogout">退出登录</button>
    <view class="version">家庭账本 v1.0.0</view>
    <view class="bottom-space"></view>
  </view>
</template>

<script>
import { familyApi, ledgerApi, backupApi, reportApi, userApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { BASE_URL } from '../../common/config.js'
import { compressThenRead } from '../../common/read-image.js'
import {
  fmtCent, currentMonth, getUser, getFamily, setFamily, setUser, clearSession,
  confirmModal, toast, yuanToCent, isDarkTheme
} from '../../common/util.js'

export default {
  data() {
    return {
      user: {},
      family: {},
      avatarUploading: false,
      members: [],
      accounts: [],
      categories: [],
      saving: false,
      report: {},
      showArchived: false,

      showAccountForm: false,
      editingAccountId: null,
      accTypeNames: ['现金', '银行卡', '信用卡', '微信', '支付宝'],
      accTypeValues: ['CASH', 'DEBIT', 'CREDIT', 'WECHAT', 'ALIPAY'],
      accTypeIndex: 0,
      accForm: { name: '', icon: '💳', balance: '', archived: false },

      showCategoryForm: false,
      editingCategoryId: null,
      catTypeNames: ['支出', '收入'],
      catTypeValues: ['EXPENSE', 'INCOME'],
      catTypeIndex: 0,
      catForm: { name: '', icon: '📦', archived: false },

      roleMap: { OWNER: '户主', ADMIN: '管理员', MEMBER: '成员' }
    }
  },
  computed: {
    isDark() {
      return this.themeTick >= 0 && isDarkTheme()
    },
    avatarText() {
      const n = this.user.nickname || this.user.username || '用'
      return n.slice(0, 1)
    },
    avatarSrc() {
      const a = this.user && this.user.avatar
      if (!a) return ''
      if (/^(https?:|data:|file:|blob:)/i.test(a)) return a
      if (a.indexOf('//') === 0) return 'https:' + a
      if (a.charAt(0) === '/') return BASE_URL + a
      return BASE_URL + '/' + a
    },
    roleName() {
      return this.roleMap[this.user.role] || '成员'
    },
    isOwner() {
      return this.user.role === 'OWNER'
    },
    canManageLedger() {
      return this.user.role === 'OWNER' || this.user.role === 'ADMIN'
    },
    expenseCategories() {
      return this.categories.filter(c => c.type === 'EXPENSE')
    },
    incomeCategories() {
      return this.categories.filter(c => c.type === 'INCOME')
    }
  },
  onShow() {
    uni.$emit('ledger-unread-refresh')
    this.user = getUser() || {}
    this.family = getFamily() || {}
    this.loadAll()
  },
  methods: {
    changeAvatar() {
      if (this.avatarUploading) return
      uni.chooseImage({
        count: 1,
        sizeType: ['compressed'],
        sourceType: ['album', 'camera'],
        success: async (res) => {
          const path = res.tempFilePaths && res.tempFilePaths[0]
          if (!path) return
          this.avatarUploading = true
          uni.showLoading({ title: '正在更新头像', mask: true })
          try {
            const base64 = await compressThenRead(path)
            const data = await userApi.updateAvatar(base64)
            const u = Object.assign({}, getUser() || this.user || {}, { avatar: data && data.avatar })
            setUser(u)
            this.user = u
            toast('头像已更新', 'success')
          } catch (e) {
            showError(e && e.message ? e : e)
          } finally {
            this.avatarUploading = false
            uni.hideLoading()
          }
        }
      })
    },

    fmtCent,

    /** 分 → 带千分位的金额数字（不含 ¥） */
    money(cent) {
      const n = Number(cent || 0) / 100
      return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    },

    async loadAll() {
      try {
        const [info, members, accounts, categories, overview] = await Promise.all([
          familyApi.info(),
          familyApi.members(),
          ledgerApi.accounts(this.showArchived),
          ledgerApi.categories(null, this.showArchived),
          reportApi.overview(currentMonth()).catch(() => ({}))
        ])
        this.family = info || {}
        setFamily(info)
        this.members = members || []
        this.accounts = accounts || []
        this.categories = categories || []
        this.report = overview || {}
      } catch (e) {
        showError(e)
      }
    },

    async exportBackup() {
      try {
        uni.showLoading({ title: '导出中', mask: true })
        const path = await backupApi.exportData()
        // #ifndef H5
        if (path) {
          uni.saveFile({
            tempFilePath: path,
            success: saved => toast('备份已保存到：' + saved.savedFilePath),
            fail: () => toast('备份已下载到临时文件')
          })
        } else {
          toast('备份文件已开始下载')
        }
        // #endif
        // #ifdef H5
        toast('备份文件已开始下载')
        // #endif
      } catch (e) {
        showError(e)
      } finally {
        uni.hideLoading()
      }
    },

    importBackup() {
      const doImport = (content) => {
        let data
        try { data = JSON.parse(content.replace(/^\uFEFF/, '')) } catch (e) {
          toast('备份文件解析失败'); return
        }
        if (!data || !Array.isArray(data.accounts) || !Array.isArray(data.transactions)) {
          toast('这不是有效的账本备份文件'); return
        }
        confirmModal('恢复数据', '将备份数据合并到当前家庭，不覆盖现有数据，重复导入不会产生重复账单。确定继续？', '恢复').then(async ok => {
          if (!ok) return
          try {
            const r = await backupApi.importData(data)
            toast(`恢复完成：新增账单 ${r.transactions || 0} 笔`, 'success')
            await this.loadAll()
          } catch (e) { showError(e) }
        })
      }
      // #ifdef H5
      const input = document.createElement('input')
      input.type = 'file'
      input.accept = '.json,application/json'
      input.onchange = () => {
        const file = input.files[0]
        if (file) file.text().then(doImport)
      }
      input.click()
      // #endif
      // #ifndef H5
      uni.chooseMessageFile({
        count: 1,
        type: 'file',
        extension: ['json'],
        success: res => {
          const path = res.tempFiles[0].path
          uni.getFileSystemManager().readFile({
            filePath: path,
            encoding: 'utf8',
            success: r => doImport(r.data),
            fail: () => toast('读取备份文件失败')
          })
        }
      })
      // #endif
    },

    renameFamily() {
      if (!this.isOwner) return
      uni.showModal({
        title: '修改家庭名称',
        editable: true,
        placeholderText: '请输入新的家庭名称',
        content: this.family.name || '',
        success: async (res) => {
          if (!res.confirm) return
          const name = (res.content || '').trim()
          if (!name) { toast('家庭名称不能为空'); return }
          try {
            await familyApi.updateName(name)
            toast('家庭名称已更新', 'success')
            await this.loadAll()
          } catch (e) { showError(e) }
        }
      })
    },

    copyInvite() {
      if (!this.family.inviteCode) return
      uni.setClipboardData({
        data: this.family.inviteCode,
        success: () => toast('邀请码已复制：' + this.family.inviteCode)
      })
    },

    toggleShowArchived() {
      this.showArchived = !this.showArchived
      this.loadAll()
    },

    toggleAccountForm() {
      this.showAccountForm = !this.showAccountForm
      if (this.showAccountForm) {
        this.showCategoryForm = false
        this.editingAccountId = null
        this.accForm = { name: '', icon: '💳', balance: '', archived: false }
        this.accTypeIndex = 0
      }
    },

    toggleCategoryForm() {
      this.showCategoryForm = !this.showCategoryForm
      if (this.showCategoryForm) {
        this.showAccountForm = false
        this.editingCategoryId = null
        this.catForm = { name: '', icon: '📦', archived: false }
        this.catTypeIndex = 0
      }
    },

    onAccTypeChange(e) {
      this.accTypeIndex = Number(e.detail.value)
    },
    onCatTypeChange(e) {
      this.catTypeIndex = Number(e.detail.value)
    },

    editAccount(a) {
      this.showAccountForm = true
      this.showCategoryForm = false
      this.editingAccountId = a.id
      this.accForm = { name: a.name || '', icon: a.icon || '💳', balance: '', archived: !!a.archived }
      const ti = this.accTypeValues.indexOf(a.type)
      this.accTypeIndex = ti >= 0 ? ti : 0
    },

    editCategory(c) {
      this.showCategoryForm = true
      this.showAccountForm = false
      this.editingCategoryId = c.id
      this.catForm = { name: c.name || '', icon: c.icon || '📦', archived: !!c.archived }
      this.catTypeIndex = c.type === 'INCOME' ? 1 : 0
    },

    async saveAccount() {
      const name = (this.accForm.name || '').trim()
      if (!name) return uni.showToast({ title: '请输入账户名称', icon: 'none' })

      this.saving = true
      try {
        if (this.editingAccountId) {
          await ledgerApi.updateAccount(this.editingAccountId, {
            name,
            type: this.accTypeValues[this.accTypeIndex],
            icon: (this.accForm.icon || '💳').trim() || '💳'
          })
          toast('账户已更新')
        } else {
          await ledgerApi.addAccount({
            name,
            type: this.accTypeValues[this.accTypeIndex],
            icon: (this.accForm.icon || '💳').trim() || '💳',
            initialBalanceCent: yuanToCent(this.accForm.balance || 0)
          })
          toast('账户已添加')
        }
        this.showAccountForm = false
        this.editingAccountId = null
        await this.loadAll()
      } catch (e) {
        showError(e)
      } finally {
        this.saving = false
      }
    },

    async toggleArchiveAccount(a) {
      const next = !a.archived
      const ok = await confirmModal(next ? '归档账户' : '恢复账户', next ? `归档后记账时默认不再显示「${a.name}」` : `恢复「${a.name}」到可用列表`, next ? '归档' : '恢复')
      if (!ok) return
      try {
        await ledgerApi.updateAccount(a.id, { name: a.name, icon: a.icon, type: a.type, archived: next })
        toast(next ? '已归档' : '已恢复', 'success')
        await this.loadAll()
      } catch (e) {
        showError(e)
      }
    },

    async removeAccount(a) {
      const ok = await confirmModal('删除账户', `删除「${a.name}」？余额不为 0 或已有流水的账户请先归档。`, '删除')
      if (!ok) return
      try {
        await ledgerApi.deleteAccount(a.id)
        toast('账户已删除', 'success')
        await this.loadAll()
      } catch (e) {
        showError(e)
      }
    },

    async saveCategory() {
      const name = (this.catForm.name || '').trim()
      if (!name) return uni.showToast({ title: '请输入分类名称', icon: 'none' })

      this.saving = true
      try {
        if (this.editingCategoryId) {
          await ledgerApi.updateCategory(this.editingCategoryId, {
            name,
            icon: (this.catForm.icon || '📦').trim() || '📦'
          })
          toast('分类已更新')
        } else {
          await ledgerApi.addCategory({
            name,
            type: this.catTypeValues[this.catTypeIndex],
            icon: (this.catForm.icon || '📦').trim() || '📦',
            sort: 99
          })
          toast('分类已添加')
        }
        this.showCategoryForm = false
        this.editingCategoryId = null
        await this.loadAll()
      } catch (e) {
        showError(e)
      } finally {
        this.saving = false
      }
    },

    async removeCategory(c) {
      const archived = !!c.archived
      if (!archived) {
        const ok = await confirmModal('归档分类', `「${c.name}」有账单引用时不能删除，先归档？`, '归档')
        if (!ok) return
        try {
          await ledgerApi.updateCategory(c.id, { name: c.name, icon: c.icon, archived: true })
          toast('已归档', 'success')
          await this.loadAll()
        } catch (e) {
          showError(e)
        }
        return
      }
      const ok = await confirmModal('删除分类', `确定删除「${c.name}」？预置或仍被引用的分类无法删除。`, '删除')
      if (!ok) return
      try {
        await ledgerApi.deleteCategory(c.id)
        toast('分类已删除', 'success')
        await this.loadAll()
      } catch (e) {
        showError(e)
      }
    },

    goReport() {
      uni.navigateTo({ url: '/pages/report/report' })
    },
    goBudget() {
      uni.navigateTo({ url: '/pages/budget/budget' })
    },
    goRecurring() {
      uni.navigateTo({ url: '/pages/recurring/recurring' })
    },
    goNotify() {
      uni.navigateTo({ url: '/pages/notification/notification' })
    },
    goAA() {
      uni.navigateTo({ url: '/pages/aa/aa' })
    },
    goManage() {
      uni.navigateTo({ url: '/pages/family/manage' })
    },
    async goReconcile() {
      uni.navigateTo({ url: '/pages/report/reconcile' })
    },

    async doLogout() {
      const ok = await confirmModal('退出登录', '退出后需要重新登录才能查看家庭账本', '退出')
      if (!ok) return
      clearSession()
      uni.reLaunch({ url: '/pages/login/login' })
    }
  }
}
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding-top: 24rpx;
}

/* 分区标题图标（与首页/报表同款） */
.title-icon {
  display: inline-block;
  width: 40rpx;
  height: 40rpx;
  border-radius: 12rpx;
  margin-right: 8rpx;
  vertical-align: middle;
  background-repeat: no-repeat;
  background-position: center;
  background-size: 26rpx 26rpx;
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
.title-icon.fam { background: #fdeee6; }
.title-icon.mem { background: #fdeee6; }
.title-icon.acc { background: #eaf3ea; }
.title-icon.cat { background: #fff7e6; }
.theme-dark .title-icon.fam { background: #3a1f2c; }
.theme-dark .title-icon.mem { background: #3a2a22; }
.theme-dark .title-icon.acc { background: #12332a; }
.theme-dark .title-icon.cat { background: #3a3020; }
.title-icon.fam::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z'/%3E%3Cpolyline points='9 22 9 12 15 12 15 22'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z'/%3E%3Cpolyline points='9 22 9 12 15 12 15 22'/%3E%3C/svg%3E"); }
.title-icon.mem::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2'/%3E%3Ccircle cx='9' cy='7' r='4'/%3E%3Cpath d='M23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2'/%3E%3Ccircle cx='9' cy='7' r='4'/%3E%3Cpath d='M23 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75'/%3E%3C/svg%3E"); }
.title-icon.acc::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Crect x='1' y='4' width='22' height='16' rx='3'/%3E%3Cline x1='1' y1='10' x2='23' y2='10'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Crect x='1' y='4' width='22' height='16' rx='3'/%3E%3Cline x1='1' y1='10' x2='23' y2='10'/%3E%3C/svg%3E"); }
.title-icon.cat::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Crect x='3' y='3' width='7' height='7' rx='1'/%3E%3Crect x='14' y='3' width='7' height='7' rx='1'/%3E%3Crect x='3' y='14' width='7' height='7' rx='1'/%3E%3Crect x='14' y='14' width='7' height='7' rx='1'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Crect x='3' y='3' width='7' height='7' rx='1'/%3E%3Crect x='14' y='3' width='7' height='7' rx='1'/%3E%3Crect x='3' y='14' width='7' height='7' rx='1'/%3E%3Crect x='14' y='14' width='7' height='7' rx='1'/%3E%3C/svg%3E"); }

/* 用户卡片 */
.user-card {
  display: flex;
  align-items: center;
  margin: 0 24rpx 24rpx;
  padding: 40rpx 32rpx;
  border-radius: 28rpx;
  background: linear-gradient(135deg, #c2703f 0%, #c2703f 60%, #e59a68 100%);
  box-shadow: 0 16rpx 40rpx rgba(194, 112, 63, 0.28);
  position: relative;
  overflow: hidden;
}

.user-card::after {
  content: '';
  position: absolute;
  right: -50rpx;
  bottom: -80rpx;
  width: 240rpx;
  height: 240rpx;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.08);
}

/* 报表速览模块 */
.report-card {
  margin: 0 24rpx 24rpx;
  padding: 28rpx 32rpx 32rpx;
  border-radius: 28rpx;
  background: var(--card);
  box-shadow: var(--shadow-sm);
}
.rc-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 24rpx;
}
.rc-title {
  font-size: 30rpx;
  font-weight: 800;
  color: var(--text);
}
.rc-more {
  font-size: 24rpx;
  color: var(--primary);
  font-weight: 600;
}
.rc-stats {
  display: flex;
}
.rc-stat {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10rpx;
}
.rc-label {
  font-size: 22rpx;
  color: var(--text-sub);
}
.rc-num {
  font-size: 32rpx;
  font-weight: 800;
  color: var(--text);
}
.rc-num.expense { color: var(--expense); }
.rc-num.income { color: var(--income); }

.avatar {
  width: 104rpx;
  height: 104rpx;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.25);
  border: 2rpx solid rgba(255, 255, 255, 0.4);
  color: var(--card);
  font-size: 44rpx;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 22rpx;
  flex-shrink: 0;
  position: relative;
  z-index: 1;
  overflow: hidden;
}
.avatar-img {
  width: 100%;
  height: 100%;
  border-radius: 50%;
}
.avatar-edit {
  position: absolute;
  right: 0;
  bottom: 0;
  min-width: 36rpx;
  height: 28rpx;
  padding: 0 6rpx;
  border-radius: 12rpx 0 0 0;
  background: rgba(0, 0, 0, 0.45);
  color: #fff;
  font-size: 16rpx;
  line-height: 28rpx;
  text-align: center;
}

.user-info {
  flex: 1;
  min-width: 0;
  position: relative;
  z-index: 1;
}

.nickname {
  font-size: 36rpx;
  font-weight: 700;
  color: var(--card);
}

.role-tag {
  display: inline-block;
  font-size: 21rpx;
  color: var(--card);
  background: rgba(255, 255, 255, 0.24);
  padding: 4rpx 16rpx;
  border-radius: 100rpx;
  margin-top: 10rpx;
}

.family-name {
  font-size: 24rpx;
  color: rgba(255, 255, 255, 0.9);
  max-width: 200rpx;
  text-align: right;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  position: relative;
  z-index: 1;
}

/* 行 */
.row-label {
  font-size: 27rpx;
  color: var(--text-sub);
}

.row-value {
  font-size: 27rpx;
  color: var(--text);
  font-weight: 500;
}

.rename-tip {
  font-size: 24rpx;
  color: var(--primary);
  font-weight: 400;
}

.code {
  color: var(--primary);
  font-weight: 700;
  letter-spacing: 3rpx;
}

.copy-tip {
  font-size: 21rpx;
  color: var(--text-sub);
  font-weight: 400;
  margin-left: 8rpx;
}

/* 成员 */
.member-item {
  display: flex;
  align-items: center;
  padding: 20rpx 0;
  border-bottom: 1rpx solid var(--border);
}

.member-item:last-child { border-bottom: none; }

.m-avatar {
  width: 72rpx;
  height: 72rpx;
  border-radius: 22rpx;
  background: linear-gradient(135deg, #fdeee6, #f6f1e0);
  color: var(--primary);
  font-size: 30rpx;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 18rpx;
  flex-shrink: 0;
}

.m-name {
  flex: 1;
  font-size: 27rpx;
  color: var(--text);
  font-weight: 500;
}

.me-tag {
  font-size: 22rpx;
  color: var(--text-sub);
  font-weight: 400;
}

.m-role {
  font-size: 21rpx;
  color: var(--text-sub);
  background: var(--track);
  padding: 4rpx 16rpx;
  border-radius: 100rpx;
}

.m-role.owner {
  background: var(--primary-light);
  color: var(--primary);
  font-weight: 600;
}

/* 账户 */
.sub-form {
  background: var(--card-soft);
  border: 1rpx solid var(--border);
  border-radius: 18rpx;
  padding: 26rpx;
  margin-bottom: 24rpx;
}

.line-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 24rpx 4rpx;
  border-bottom: 1rpx solid var(--border);
  margin-bottom: 20rpx;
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

.account-item {
  display: flex;
  align-items: center;
  padding: 20rpx 0;
  border-bottom: 1rpx solid var(--border);
}

.account-item:last-child { border-bottom: none; }

.a-icon {
  width: 68rpx;
  height: 68rpx;
  border-radius: 20rpx;
  background: var(--primary-light);
  font-size: 34rpx;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 18rpx;
  flex-shrink: 0;
}

.a-main {
  flex: 1;
  min-width: 0;
}
.a-name {
  display: block;
  font-size: 27rpx;
  color: var(--text);
  font-weight: 500;
}
.a-balance {
  display: block;
  margin-top: 4rpx;
  font-size: 26rpx;
  font-weight: 700;
  color: var(--text);
}
.head-actions { display: flex; gap: 16rpx; align-items: center; }
.row-ops { display: flex; gap: 10rpx; flex-shrink: 0; }
.op {
  font-size: 22rpx;
  color: var(--primary);
  background: var(--primary-light);
  padding: 6rpx 14rpx;
  border-radius: 999rpx;
}
.op.danger { color: var(--expense); background: #fdeee6; }
.archived-tag {
  margin-left: 10rpx;
  font-size: 20rpx;
  color: var(--text-sub);
  background: var(--track);
  padding: 2rpx 10rpx;
  border-radius: 999rpx;
}
.chip-wrap { display: inline-flex; align-items: center; margin: 0 14rpx 14rpx 0; }
.chip-x {
  margin-left: 4rpx;
  width: 36rpx;
  height: 36rpx;
  line-height: 36rpx;
  text-align: center;
  border-radius: 50%;
  background: var(--track);
  color: var(--text-sub);
  font-size: 24rpx;
}
.chip.archived { opacity: 0.55; text-decoration: line-through; }

/* 分类 */
.cat-group {
  margin-bottom: 24rpx;
}

.cat-group:last-child { margin-bottom: 0; }

.group-label {
  font-size: 23rpx;
  color: var(--text-sub);
  display: block;
  margin-bottom: 14rpx;
}

.chips {
  display: flex;
  flex-wrap: wrap;
}

.chip {
  font-size: 23rpx;
  color: #7a6a58;
  background: var(--track);
  padding: 10rpx 22rpx;
  border-radius: 100rpx;
  margin: 0 14rpx 14rpx 0;
}

.chip.income {
  background: #eaf3ea;
  color: #5c8a5a;
}

.empty-inline {
  font-size: 23rpx;
  color: var(--text-sub);
}

/* 菜单 */
.menu-row {
  display: flex;
  align-items: center;
  padding: 24rpx 0;
  border-bottom: 1rpx solid var(--border);
}

.menu-row:last-child { border-bottom: none; }

.menu-icon {
  width: 56rpx;
  height: 56rpx;
  border-radius: 16rpx;
  background: var(--primary-light);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 18rpx;
  flex-shrink: 0;
}
/* 统一线性图标（珊瑚橙），用 mask 由背景色着色 */
.menu-icon::after {
  content: '';
  width: 34rpx;
  height: 34rpx;
  background-color: var(--primary);
  -webkit-mask-position: center;
  -webkit-mask-repeat: no-repeat;
  -webkit-mask-size: contain;
  mask-position: center;
  mask-repeat: no-repeat;
  mask-size: contain;
}
.ic-aa::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M12 3v18'/%3E%3Cpath d='M8 7l4-4 4 4'/%3E%3Cpath d='M16 17l-4 4-4-4'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M12 3v18'/%3E%3Cpath d='M8 7l4-4 4 4'/%3E%3Cpath d='M16 17l-4 4-4-4'/%3E%3C/svg%3E"); }
.ic-home::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z'/%3E%3Cpolyline points='9 22 9 12 15 12 15 22'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M3 9l9-7 9 7v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z'/%3E%3Cpolyline points='9 22 9 12 15 12 15 22'/%3E%3C/svg%3E"); }
.ic-chart::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cline x1='18' y1='20' x2='18' y2='10'/%3E%3Cline x1='12' y1='20' x2='12' y2='4'/%3E%3Cline x1='6' y1='20' x2='6' y2='14'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cline x1='18' y1='20' x2='18' y2='10'/%3E%3Cline x1='12' y1='20' x2='12' y2='4'/%3E%3Cline x1='6' y1='20' x2='6' y2='14'/%3E%3C/svg%3E"); }
.ic-receipt::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M4 3v18l3-2 3 2 2-2 2 2 3-2 3 2V3z'/%3E%3Cline x1='8' y1='8' x2='16' y2='8'/%3E%3Cline x1='8' y1='12' x2='16' y2='12'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M4 3v18l3-2 3 2 2-2 2 2 3-2 3 2V3z'/%3E%3Cline x1='8' y1='8' x2='16' y2='8'/%3E%3Cline x1='8' y1='12' x2='16' y2='12'/%3E%3C/svg%3E"); }
.ic-target::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Ccircle cx='12' cy='12' r='9'/%3E%3Ccircle cx='12' cy='12' r='5'/%3E%3Ccircle cx='12' cy='12' r='1.5' fill='black'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Ccircle cx='12' cy='12' r='9'/%3E%3Ccircle cx='12' cy='12' r='5'/%3E%3Ccircle cx='12' cy='12' r='1.5' fill='black'/%3E%3C/svg%3E"); }
.ic-repeat::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpolyline points='17 2 21 6 17 10'/%3E%3Cpath d='M3 11V9a3 3 0 0 1 3-3h15'/%3E%3Cpolyline points='7 22 3 18 7 14'/%3E%3Cpath d='M21 13v2a3 3 0 0 1-3 3H3'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpolyline points='17 2 21 6 17 10'/%3E%3Cpath d='M3 11V9a3 3 0 0 1 3-3h15'/%3E%3Cpolyline points='7 22 3 18 7 14'/%3E%3Cpath d='M21 13v2a3 3 0 0 1-3 3H3'/%3E%3C/svg%3E"); }
.ic-bell::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9'/%3E%3Cpath d='M13.73 21a2 2 0 0 1-3.46 0'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9'/%3E%3Cpath d='M13.73 21a2 2 0 0 1-3.46 0'/%3E%3C/svg%3E"); }
.ic-save::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M19 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11l5 5v11a2 2 0 0 1-2 2z'/%3E%3Cpolyline points='17 21 17 13 7 13 7 21'/%3E%3Cpolyline points='7 3 7 8 15 8'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M19 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11l5 5v11a2 2 0 0 1-2 2z'/%3E%3Cpolyline points='17 21 17 13 7 13 7 21'/%3E%3Cpolyline points='7 3 7 8 15 8'/%3E%3C/svg%3E"); }
.ic-download::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4'/%3E%3Cpolyline points='7 10 12 15 17 10'/%3E%3Cline x1='12' y1='15' x2='12' y2='3'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4'/%3E%3Cpolyline points='7 10 12 15 17 10'/%3E%3Cline x1='12' y1='15' x2='12' y2='3'/%3E%3C/svg%3E"); }
.ic-moon::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z'/%3E%3C/svg%3E"); }
.ic-sun::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Ccircle cx='12' cy='12' r='4'/%3E%3Cline x1='12' y1='2' x2='12' y2='4'/%3E%3Cline x1='12' y1='20' x2='12' y2='22'/%3E%3Cline x1='4.93' y1='4.93' x2='6.34' y2='6.34'/%3E%3Cline x1='17.66' y1='17.66' x2='19.07' y2='19.07'/%3E%3Cline x1='2' y1='12' x2='4' y2='12'/%3E%3Cline x1='20' y1='12' x2='22' y2='12'/%3E%3Cline x1='4.93' y1='19.07' x2='6.34' y2='17.66'/%3E%3Cline x1='17.66' y1='6.34' x2='19.07' y2='4.93'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Ccircle cx='12' cy='12' r='4'/%3E%3Cline x1='12' y1='2' x2='12' y2='4'/%3E%3Cline x1='12' y1='20' x2='12' y2='22'/%3E%3Cline x1='4.93' y1='4.93' x2='6.34' y2='6.34'/%3E%3Cline x1='17.66' y1='17.66' x2='19.07' y2='19.07'/%3E%3Cline x1='2' y1='12' x2='4' y2='12'/%3E%3Cline x1='20' y1='12' x2='22' y2='12'/%3E%3Cline x1='4.93' y1='19.07' x2='6.34' y2='17.66'/%3E%3Cline x1='17.66' y1='6.34' x2='19.07' y2='4.93'/%3E%3C/svg%3E"); }
.menu-text {
  flex: 1;
  font-size: 28rpx;
  color: var(--text);
  font-weight: 500;
}
.menu-arrow {
  font-size: 34rpx;
  color: #d1d5db;
}

.logout {
  margin: 8rpx 24rpx 0;
}

.version {
  text-align: center;
  font-size: 21rpx;
  color: var(--text-sub);
  margin-top: 28rpx;
}

.bottom-space { height: 40rpx; }
</style>
