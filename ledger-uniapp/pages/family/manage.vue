<template>
  <view class="page" :class="themeClass">
    <view class="card">
      <view class="card-head">
        <text class="card-title">我的家庭</text>
        <text class="card-link" @click="loadFamilies">刷新</text>
      </view>
      <view v-if="!families.length" class="empty">暂无家庭</view>
      <view v-for="f in families" :key="f.id" class="fam-row" :class="{ current: f.current }">
        <view class="fam-main">
          <text class="fam-name">{{ f.name }}</text>
          <text class="fam-sub">{{ f.memberCount || 0 }} 人 · {{ f.roleName }}</text>
        </view>
        <text v-if="f.current" class="tag">当前</text>
        <text v-else class="switch-btn" @click="doSwitch(f)">切换</text>
      </view>
    </view>

    <view class="card">
      <view class="card-head"><text class="card-title">成员管理</text></view>
      <view v-for="m in members" :key="m.userId" class="member-row">
        <view class="m-avatar">{{ (m.nickname || '成').slice(0, 1) }}</view>
        <view class="m-main">
          <text class="m-name">{{ m.nickname || '家庭成员' }}<text v-if="sameId(m.userId, myId)" class="me">（我）</text></text>
          <text class="m-role">{{ m.roleName || roleName(m.role) }}</text>
        </view>
        <view v-if="isOwner" class="m-actions">
          <text v-if="m.role !== 'OWNER'" class="action" @click="doRole(m)">{{ m.role === 'ADMIN' ? '撤管理员' : '设管理员' }}</text>
          <text v-if="m.role !== 'OWNER'" class="action danger" @click="doRemove(m)">移出</text>
        </view>
      </view>
    </view>

    <view v-if="isOwner" class="card">
      <view class="card-head"><text class="card-title">户主操作</text></view>
      <view class="menu-row" @click="openTransfer">
        <view class="menu-icon ic-crown"></view><text class="menu-text">转让户主</text><text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="doResetInvite">
        <view class="menu-icon ic-key"></view><text class="menu-text">重置邀请码</text><text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="doDissolve">
        <view class="menu-icon ic-warn"></view><text class="menu-text" style="color:var(--expense)">解散家庭</text><text class="menu-arrow">›</text>
      </view>
    </view>

    <view class="card">
      <view class="menu-row" @click="openNickname">
        <view class="menu-icon ic-edit"></view><text class="menu-text">修改我的昵称</text><text class="menu-arrow">›</text>
      </view>
      <view class="menu-row" @click="doLeave">
        <view class="menu-icon ic-exit"></view><text class="menu-text">退出当前家庭</text><text class="menu-arrow">›</text>
      </view>
    </view>

    <FormSheet v-model="nicknameOpen" title="修改昵称" @confirm="doNickname">
      <view class="field">
        <text class="field-label">我的昵称</text>
        <input class="input-box" v-model="nicknameForm" placeholder="输入新昵称" placeholder-class="ph" />
      </view>
    </FormSheet>

    <FormSheet v-model="transferOpen" title="转让户主" @confirm="doTransfer">
      <view class="tip-left">转让后你将变为普通成员，需新户主重新任命才能管理家庭。</view>
      <view class="field">
        <text class="field-label">新户主</text>
        <picker mode="selector" :range="transferNames" :value="transferIndex" @change="e => transferIndex = Number(e.detail.value)">
          <view class="input-box">{{ transferNames[transferIndex] || '请选择' }} ›</view>
        </picker>
      </view>
    </FormSheet>

    <view class="bottom-space"></view>
  </view>
</template>

<script>
import { familyApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { applySession, getUser, clearSession, confirmModal, toastSmart, roleName, sameId } from '../../common/util.js'
import FormSheet from '../../components/FormSheet.vue'

export default {
  components: { FormSheet },
  data() {
    return {
      families: [],
      members: [],
      transferOpen: false,
      transferIndex: 0,
      nicknameOpen: false,
      nicknameForm: ''
    }
  },
  computed: {
    myId() {
      const u = getUser()
      return u && u.userId
    },
    isOwner() {
      const u = getUser()
      return u && u.role === 'OWNER'
    },
    transferCandidates() {
      return this.members.filter(m => m.role !== 'OWNER')
    },
    transferNames() {
      return this.transferCandidates.map(m => m.nickname || m.username || '成员')
    }
  },
  onShow() {
    this.loadFamilies()
    this.loadMembers()
  },
  methods: {
    roleName, sameId,
    async loadFamilies() {
      try {
        this.families = await familyApi.list() || []
      } catch (e) {
        showError(e)
      }
    },
    async loadMembers() {
      try {
        this.members = await familyApi.members() || []
      } catch (e) {
        showError(e)
      }
    },
    async doSwitch(f) {
      const ok = await confirmModal('切换家庭', `切换到「${f.name}」？当前账本数据不会丢失。`, '切换')
      if (!ok) return
      try {
        const data = await familyApi.switch(f.id)
        applySession(data)
        toastSmart('已切换到 ' + f.name, 'success')
        uni.switchTab({ url: '/pages/index/index' })
      } catch (e) {
        showError(e)
      }
    },
    async doRole(m) {
      const next = m.role === 'ADMIN' ? 'MEMBER' : 'ADMIN'
      const label = next === 'ADMIN' ? '任命为管理员' : '撤销管理员'
      const ok = await confirmModal(label, `确定将 ${m.nickname || '该成员'} ${label}？`, '确定')
      if (!ok) return
      try {
        await familyApi.updateRole(m.userId, next)
        toastSmart(label + '成功', 'success')
        await this.loadMembers()
      } catch (e) {
        showError(e)
      }
    },
    async doRemove(m) {
      const ok = await confirmModal('移出家庭', `将 ${m.nickname || '该成员'} 移出家庭？其历史账单会保留。`, '移出')
      if (!ok) return
      try {
        await familyApi.removeMember(m.userId)
        toastSmart('已移出家庭', 'success')
        await this.loadMembers()
      } catch (e) {
        showError(e)
      }
    },
    openNickname() {
      const me = this.members.find(m => sameId(m.userId, this.myId))
      this.nicknameForm = (me && me.nickname) || (getUser() || {}).nickname || ''
      this.nicknameOpen = true
    },
    async doNickname() {
      const name = (this.nicknameForm || '').trim()
      if (!name) return toastSmart('请输入昵称', 'error')
      try {
        await familyApi.updateMyNickname(name)
        this.nicknameOpen = false
        toastSmart('昵称已更新', 'success')
        await this.loadMembers()
      } catch (e) { showError(e) }
    },
    async doResetInvite() {
      const ok = await confirmModal('重置邀请码', '重置后旧邀请码立即失效，需重新分享新邀请码给家人。确定重置？', '重置')
      if (!ok) return
      try {
        const code = await familyApi.resetInviteCode()
        toastSmart('新邀请码：' + code, 'success')
        await this.loadFamilies()
      } catch (e) { showError(e) }
    },
    async doDissolve() {
      const ok = await confirmModal('解散家庭', '⚠️ 解散后所有成员将失去该家庭访问权限，账本数据会保留但无法访问。此操作不可撤销，确定解散？', '解散')
      if (!ok) return
      try {
        await familyApi.dissolve()
        toastSmart('家庭已解散', 'success')
        clearSession()
        uni.reLaunch({ url: '/pages/login/login' })
      } catch (e) { showError(e) }
    },
    openTransfer() {
      this.transferIndex = 0
      this.transferOpen = true
    },
    async doTransfer() {
      const target = this.transferCandidates[this.transferIndex]
      if (!target) return toastSmart('没有可转让的成员')
      const ok = await confirmModal('转让户主', `将户主转让给 ${target.nickname || '该成员'}？转让后你将变为普通成员。`, '转让')
      if (!ok) return
      try {
        const data = await familyApi.transferOwner(target.userId)
        applySession(data)
        this.transferOpen = false
        toastSmart('户主已转让', 'success')
        await Promise.all([this.loadMembers(), this.loadFamilies()])
      } catch (e) {
        showError(e)
      }
    },
    async doLeave() {
      const ok = await confirmModal('退出家庭', '退出后你将无法查看该家庭的账本，需要重新加入。', '退出')
      if (!ok) return
      try {
        const data = await familyApi.leave()
        applySession(data)
        toastSmart('已退出家庭')
        uni.reLaunch({ url: '/pages/family/family' })
      } catch (e) {
        showError(e)
      }
    }
  }
}
</script>

<style scoped>
.fam-row, .member-row, .menu-row {
  display: flex; align-items: center; gap: 16rpx;
  padding: 20rpx 0; border-bottom: 1rpx solid var(--border);
}
.fam-row:last-child, .member-row:last-child, .menu-row:last-child { border-bottom: none; }
.fam-row.current { background: var(--card-soft); margin: 0 -16rpx; padding: 20rpx 16rpx; border-radius: 16rpx; }
.fam-main, .m-main { flex: 1; min-width: 0; }
.fam-name, .m-name { display: block; font-size: 28rpx; font-weight: 700; color: var(--text); }
.fam-sub, .m-role { display: block; margin-top: 6rpx; font-size: 22rpx; color: var(--text-sub); }
.switch-btn { font-size: 24rpx; color: var(--primary); background: var(--primary-light); padding: 8rpx 18rpx; border-radius: 999rpx; }
.m-avatar { width: 64rpx; height: 64rpx; line-height: 64rpx; text-align: center; border-radius: 50%; background: var(--primary-light); color: var(--primary-dark); font-weight: 800; }
.me { color: var(--text-sub); font-weight: 400; font-size: 22rpx; }
.m-actions { display: flex; gap: 12rpx; flex-wrap: wrap; justify-content: flex-end; }
.action { font-size: 22rpx; color: var(--primary); background: var(--primary-light); padding: 8rpx 14rpx; border-radius: 999rpx; }
.action.danger { color: var(--expense); background: #fdeee6; }
.menu-icon {
  width: 48rpx; height: 48rpx; border-radius: 14rpx;
  background: var(--primary-light); flex-shrink: 0;
  display: flex; align-items: center; justify-content: center;
}
.menu-icon::after {
  content: ''; width: 28rpx; height: 28rpx;
  background-color: var(--primary);
  -webkit-mask-position: center; -webkit-mask-repeat: no-repeat; -webkit-mask-size: contain;
  mask-position: center; mask-repeat: no-repeat; mask-size: contain;
}
.ic-crown::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpolygon points='2 7 7 12 12 4 17 12 22 7 20 19 4 19'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpolygon points='2 7 7 12 12 4 17 12 22 7 20 19 4 19'/%3E%3C/svg%3E"); }
.ic-key::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Ccircle cx='8' cy='15' r='4'/%3E%3Cpath d='M10.85 12.15L21 2M17 6l3 3M15 8l3 3'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Ccircle cx='8' cy='15' r='4'/%3E%3Cpath d='M10.85 12.15L21 2M17 6l3 3M15 8l3 3'/%3E%3C/svg%3E"); }
.ic-warn::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z'/%3E%3Cline x1='12' y1='9' x2='12' y2='13'/%3E%3Cline x1='12' y1='17' x2='12.01' y2='17'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z'/%3E%3Cline x1='12' y1='9' x2='12' y2='13'/%3E%3Cline x1='12' y1='17' x2='12.01' y2='17'/%3E%3C/svg%3E"); }
.ic-edit::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7'/%3E%3Cpath d='M18.5 2.5a2.12 2.12 0 0 1 3 3L12 15l-4 1 1-4z'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7'/%3E%3Cpath d='M18.5 2.5a2.12 2.12 0 0 1 3 3L12 15l-4 1 1-4z'/%3E%3C/svg%3E"); }
.ic-exit::after { -webkit-mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4'/%3E%3Cpolyline points='16 17 21 12 16 7'/%3E%3Cline x1='21' y1='12' x2='9' y2='12'/%3E%3C/svg%3E"); mask-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='24' height='24' fill='none' stroke='black' stroke-width='2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4'/%3E%3Cpolyline points='16 17 21 12 16 7'/%3E%3Cline x1='21' y1='12' x2='9' y2='12'/%3E%3C/svg%3E"); }
.menu-text { flex: 1; font-size: 28rpx; font-weight: 600; color: var(--text); }
.menu-arrow { color: var(--text-sub); font-size: 32rpx; }
.tip-left { font-size: 23rpx; color: var(--text-sub); line-height: 1.6; margin-bottom: 20rpx; }
.bottom-space { height: 40rpx; }
</style>
