<template>
  <view class="page" :class="themeClass">
    <!-- 第一步：输入 -->
    <view v-if="step === 'input'">
      <view class="mode-tabs">
        <view class="mode-tab" :class="{ active: mode === 'text' }" @click="switchMode('text')">说一句话</view>
        <view class="mode-tab" :class="{ active: mode === 'image' }" @click="switchMode('image')">拍小票</view>
      </view>

      <view v-if="mode === 'text'" class="card">
        <view class="tip-title">你想记什么？</view>
        <textarea class="textarea-box" v-model="text" maxlength="200"
                  placeholder="例如：中午和同事吃了35块火锅，微信付的&#10;例如：昨天打车花了28块5&#10;例如：这个月工资到账8000"
                  placeholder-class="ph" />
        <view class="examples">
          <view class="ex-chip" @click="fill('中午吃了35块火锅，微信付的')">午饭 35</view>
          <view class="ex-chip" @click="fill('昨天打车花了28块5')">打车 28.5</view>
          <view class="ex-chip" @click="fill('工资到账8000元')">工资 8000</view>
        </view>

        <button class="btn-primary parse-btn" :loading="parsing" :disabled="parsing" @click="parse">
          {{ parsing ? '正在理解…' : '智能解析' }}
        </button>
      </view>

      <view v-else class="card">
        <view class="tip-title">拍张小票，自动识别</view>
        <view class="receipt-pick" @click="chooseImage">
          <image v-if="imagePath" class="receipt-preview" :src="imagePath" mode="aspectFit" />
          <view v-else class="receipt-empty">
            <text class="receipt-plus">＋</text>
            <text class="receipt-hint">点击拍照 / 从相册选小票</text>
          </view>
        </view>
        <view class="field">
          <text class="field-label">补充说明（选填）</text>
          <input class="input-box" v-model="imageRemark" placeholder="例如：昨天永辉超市" placeholder-class="ph" />
        </view>
        <button class="btn-primary parse-btn" :loading="parsing" :disabled="parsing || !imageBase64" @click="parseImage">
          {{ parsing ? '正在识别小票…' : '识别小票' }}
        </button>
      </view>

      <view class="note">
        解析结果会先变成「草稿」，你核对金额和分类后才会真正记账。小票识别需要联网并配置大模型密钥。
      </view>
    </view>

    <!-- 第二步：确认草稿 -->
    <view v-else>
      <view class="card">
        <view class="draft-head">
          <text class="draft-title">解析结果 · 请核对</text>
          <text v-if="source === 'AI'" class="source-tag">✦ 小布助手生成</text>
          <text v-else-if="source === 'LOCAL'" class="source-tag local">本地规则解析</text>
          <text class="conf-tag" :class="{ low: confidence != null && confidence < 70 }">
            置信度 {{ confidence == null ? '—' : confidence + '%' }}
          </text>
        </view>

        <view v-if="warnings.length" class="warn-box">
          <view class="warn-item" v-for="(w, i) in warnings" :key="i">⚠ {{ w }}</view>
        </view>

        <view class="field">
          <text class="field-label">金额（元）</text>
          <input class="input-box amount-edit" type="digit" v-model="editAmount" placeholder="0.00" />
        </view>

        <view class="line-row">
          <text class="line-label">类型</text>
          <picker mode="selector" :range="typeNames" :value="typeIndex" @change="onTypeChange">
            <view class="picker-box">{{ typeNames[typeIndex] }} ›</view>
          </picker>
        </view>

        <view class="line-row">
          <text class="line-label">分类</text>
          <picker mode="selector" :range="catNames" :value="catIndex" @change="onCatChange">
            <view class="picker-box">{{ catNames[catIndex] || '请选择' }} ›</view>
          </picker>
        </view>

        <view class="line-row">
          <text class="line-label">账户</text>
          <picker mode="selector" :range="accNames" :value="accIndex" @change="onAccChange">
            <view class="picker-box">{{ accNames[accIndex] || '请选择' }} ›</view>
          </picker>
        </view>

        <view class="line-row">
          <text class="line-label">日期</text>
          <picker mode="date" :value="editDate" @change="onDateChange">
            <view class="picker-box">{{ editDate }} ›</view>
          </picker>
        </view>

        <view class="section-label">备注</view>
        <input class="input-box" v-model="editRemark" placeholder="选填" placeholder-class="ph" />

        <view class="raw-box" v-if="draft && draft.rawText">
          <text class="raw-label">原句</text>
          <text class="raw-text">{{ draft.rawText }}</text>
        </view>

        <button class="btn-primary save-btn" :loading="saving" :disabled="saving" @click="save">
          保存这笔账
        </button>
        <button class="btn-ghost back-btn" @click="backToInput">返回重新输入</button>
      </view>
    </view>
  </view>
</template>

<script>
import { aiApi, ledgerApi, txApi } from '../../common/api.js'
import { showError } from '../../common/request.js'
import { today, yuanToCent, centToYuan, toast } from '../../common/util.js'

export default {
  data() {
    return {
      step: 'input',
      mode: 'text', // text=说一句话 / image=拍小票
      text: '',
      imagePath: '',
      imageBase64: '',
      imageRemark: '',
      parsing: false,
      saving: false,

      draft: null,
      confidence: null,
      source: '',
      warnings: [],

      // 可编辑字段
      editAmount: '',
      editType: 'EXPENSE',
      editDate: today(),
      editRemark: '',
      typeIndex: 0,
      catIndex: 0,
      accIndex: 0,

      typeNames: ['支出', '收入'],
      typeValues: ['EXPENSE', 'INCOME'],
      accounts: [],
      categories: []
    }
  },
  computed: {
    catList() {
      return this.categories.filter(c => c.type === this.editType)
    },
    catNames() {
      return this.catList.map(c => (c.icon ? c.icon + ' ' : '') + c.name)
    },
    accNames() {
      return this.accounts.map(a => (a.icon ? a.icon + ' ' : '') + a.name)
    }
  },
  onLoad() {
    this.loadConfig()
  },
  methods: {
    async loadConfig() {
      try {
        const [accounts, categories] = await Promise.all([
          ledgerApi.accounts(),
          ledgerApi.categories()
        ])
        this.accounts = accounts || []
        this.categories = categories || []
      } catch (e) {
        showError(e)
      }
    },

    fill(txt) {
      this.text = txt
    },

    switchMode(mode) {
      this.mode = mode
    },

    // 拍照 / 相册选图，压缩后转 base64（跨端）
    chooseImage() {
      uni.chooseImage({
        count: 1,
        sizeType: ['compressed'],
        sourceType: ['camera', 'album'],
        success: (res) => {
          const path = res.tempFilePaths && res.tempFilePaths[0]
          if (!path) return
          this.imagePath = path
          this.imageBase64 = ''
          // #ifdef APP-PLUS || MP-WEIXIN
          let settled = false
          const go = (p, fallback) => {
            if (settled) return
            settled = true
            this.readAsBase64(p, fallback)
          }
          uni.compressImage({
            src: path,
            quality: 70,
            success: (c) => go(c.tempFilePath || path, path),
            fail: () => go(path)
          })
          // 个别真机 compressImage 不回调，超时后改读原图
          setTimeout(() => go(path), 3000)
          // #endif
          // #ifndef APP-PLUS || MP-WEIXIN
          this.readAsBase64(path)
          // #endif
        }
      })
    },

    applyImageBase64(data) {
      if (!data) return false
      const s = String(data)
      const comma = s.indexOf(',')
      const raw = comma >= 0 ? s.substring(comma + 1) : s
      if (!raw) return false
      this.imageBase64 = raw
      return true
    },

    appImagePathCandidates(path) {
      const list = []
      const add = (p) => { if (p && list.indexOf(p) < 0) list.push(p) }
      add(path)
      if (!path) return list
      if (path.indexOf('file://') === 0) {
        add(path.substring(7))
      } else if (path.indexOf('content://') !== 0 && path.charAt(0) === '/') {
        add('file://' + path)
      }
      try {
        if (typeof plus !== 'undefined' && plus.io && plus.io.convertLocalFileSystemURL) {
          const conv = plus.io.convertLocalFileSystemURL(path)
          add(conv)
          if (conv && conv.charAt(0) === '/') add('file://' + conv)
        }
      } catch (e) { /* 忽略路径转换失败，继续试其他候选 */ }
      return list
    },

    tryReadAppImagePath(path, onOk, onFail) {
      const tryFs = () => {
        if (typeof uni.getFileSystemManager !== 'function') return onFail()
        try {
          uni.getFileSystemManager().readFile({
            filePath: path,
            encoding: 'base64',
            success: (r) => (r && r.data) ? onOk(r.data) : onFail(),
            fail: onFail
          })
        } catch (e) {
          onFail()
        }
      }
      const tryPlusIo = () => {
        if (typeof plus === 'undefined' || !plus.io || !plus.io.resolveLocalFileSystemURL) return tryFs()
        try {
          plus.io.resolveLocalFileSystemURL(path, (entry) => {
            entry.file((file) => {
              const reader = new plus.io.FileReader()
              reader.onloadend = (e) => {
                const res = e.target && e.target.result
                res ? onOk(res) : tryFs()
              }
              reader.onerror = tryFs
              reader.readAsDataURL(file)
            }, tryFs)
          }, tryFs)
        } catch (e) {
          tryFs()
        }
      }
      if (typeof plus !== 'undefined' && plus.nativeObj && plus.nativeObj.Bitmap) {
        try {
          const bitmap = new plus.nativeObj.Bitmap('fl-receipt-' + Date.now() + '-' + Math.random().toString(16).slice(2))
          bitmap.load(path, () => {
            try {
              const data = bitmap.toBase64()
              bitmap.clear()
              data ? onOk(data) : tryPlusIo()
            } catch (e) {
              try { bitmap.clear() } catch (e2) {}
              tryPlusIo()
            }
          }, () => {
            try { bitmap.clear() } catch (e) {}
            tryPlusIo()
          })
          return
        } catch (e) {
          tryPlusIo()
          return
        }
      }
      tryPlusIo()
    },

    readAsBase64(path, fallbackPath) {
      const failToast = () => uni.showToast({ title: '图片读取失败，请重选', icon: 'none' })
      const done = (data) => {
        if (!this.applyImageBase64(data)) failToast()
      }

      // #ifdef H5
      fetch(path).then(r => r.blob()).then(blob => {
        const reader = new FileReader()
        reader.onloadend = () => done(reader.result)
        reader.readAsDataURL(blob)
      }).catch(failToast)
      // #endif

      // #ifdef MP-WEIXIN
      uni.getFileSystemManager().readFile({
        filePath: path,
        encoding: 'base64',
        success: (r) => done(r.data),
        fail: failToast
      })
      // #endif

      // #ifdef APP-PLUS
      const tryFallback = () => {
        if (fallbackPath && fallbackPath !== path) {
          this.readAsBase64(fallbackPath)
        } else {
          failToast()
        }
      }
      const candidates = this.appImagePathCandidates(path)
      const tryAt = (i) => {
        if (i >= candidates.length) return tryFallback()
        this.tryReadAppImagePath(candidates[i], (data) => {
          if (!this.applyImageBase64(data)) tryAt(i + 1)
        }, () => tryAt(i + 1))
      }
      tryAt(0)
      // #endif
    },

    async parseImage() {
      if (!this.imageBase64) return uni.showToast({ title: '请先选择小票图片', icon: 'none' })
      this.parsing = true
      try {
        const draft = await aiApi.parseImage(this.imageBase64, this.imageRemark.trim())
        this.applyDraft(draft)
        this.step = 'confirm'
      } catch (e) {
        showError(e)
      } finally {
        this.parsing = false
      }
    },

    async parse() {
      const txt = (this.text || '').trim()
      if (!txt) return uni.showToast({ title: '先写一句要记的账', icon: 'none' })

      this.parsing = true
      try {
        const draft = await aiApi.parseText(txt)
        this.applyDraft(draft)
        this.step = 'confirm'
      } catch (e) {
        showError(e)
      } finally {
        this.parsing = false
      }
    },

    applyDraft(d) {
      this.draft = d || {}
      this.confidence = d.confidence
      this.source = d.source || ''
      this.warnings = d.warnings || []
      this.editAmount = d.amountCent ? centToYuan(d.amountCent) : ''
      this.editType = d.type === 'INCOME' ? 'INCOME' : 'EXPENSE'
      this.typeIndex = this.editType === 'INCOME' ? 1 : 0
      this.editDate = d.occurredDate || today()
      this.editRemark = d.remark || ''

      // 分类：优先用模型给的 ID，找不到就退回第一个并提示
      const list = this.catList
      let idx = list.findIndex(c => c.id === d.categoryId)
      if (idx < 0) {
        idx = 0
        if (list.length && d.categoryId) {
          this.warnings = [...this.warnings, '模型给的分类不在你的分类表中，已改为默认分类']
        }
      }
      this.catIndex = idx < 0 ? 0 : idx

      let aIdx = this.accounts.findIndex(a => a.id === d.accountId)
      this.accIndex = aIdx < 0 ? 0 : aIdx
    },

    onTypeChange(e) {
      const i = Number(e.detail.value)
      this.typeIndex = i
      this.editType = this.typeValues[i]
      this.catIndex = 0
    },
    onCatChange(e) {
      this.catIndex = Number(e.detail.value)
    },
    onAccChange(e) {
      this.accIndex = Number(e.detail.value)
    },
    onDateChange(e) {
      this.editDate = e.detail.value
    },

    backToInput() {
      this.step = 'input'
    },

    async save() {
      const yuan = Number(this.editAmount)
      if (!yuan || yuan <= 0) return uni.showToast({ title: '请输入有效金额', icon: 'none' })

      const cat = this.catList[this.catIndex]
      if (!cat) return uni.showToast({ title: '请选择分类', icon: 'none' })
      const acc = this.accounts[this.accIndex]
      if (!acc) return uni.showToast({ title: '请选择账户', icon: 'none' })

      this.saving = true
      try {
        await txApi.create({
          amountCent: yuanToCent(yuan),
          accountId: acc.id,
          categoryId: cat.id,
          type: this.editType,
          occurredDate: this.editDate,
          remark: (this.editRemark || '').trim()
        })
        toast('记账成功')
        setTimeout(() => {
          uni.switchTab({ url: '/pages/index/index' })
        }, 600)
      } catch (e) {
        showError(e)
      } finally {
        this.saving = false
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

.tip-title {
  font-size: 30rpx;
  font-weight: 700;
  color: var(--text);
  margin-bottom: 24rpx;
  position: relative;
  padding-left: 20rpx;
}

.tip-title::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 8rpx;
  height: 32rpx;
  border-radius: 8rpx;
  background: linear-gradient(180deg, #c2703f, #c2703f);
}

.ph { color: var(--text-sub); }

.mode-tabs {
  display: flex;
  background: var(--border);
  border-radius: 16rpx;
  padding: 6rpx;
  margin-bottom: 24rpx;
}

.mode-tab {
  flex: 1;
  text-align: center;
  font-size: 26rpx;
  color: var(--text-sub);
  padding: 16rpx 0;
  border-radius: 12rpx;
}

.mode-tab.active {
  color: var(--primary);
  background: var(--card);
  font-weight: 700;
  box-shadow: 0 2rpx 8rpx rgba(194, 112, 63, 0.1);
}

.receipt-pick {
  width: 100%;
  min-height: 360rpx;
  border: 2rpx dashed #c7cbd8;
  border-radius: 16rpx;
  background: var(--card-soft);
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  margin-bottom: 24rpx;
}

.receipt-preview {
  width: 100%;
  max-height: 520rpx;
}

.receipt-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 60rpx 0;
}

.receipt-plus {
  font-size: 80rpx;
  color: #c0a99f;
  line-height: 1;
  margin-bottom: 20rpx;
}

.receipt-hint {
  font-size: 25rpx;
  color: var(--text-sub);
}

.field {
  margin-bottom: 8rpx;
}

.field-label {
  display: block;
  font-size: 24rpx;
  color: var(--text-sub);
  font-weight: 600;
  margin-bottom: 12rpx;
}

.input-box {
  width: 100%;
  box-sizing: border-box;
  height: 88rpx;
  padding: 0 24rpx;
  font-size: 27rpx;
  color: var(--text);
  background: var(--card-soft);
  border: 1rpx solid var(--border);
  border-radius: 14rpx;
}

.examples {
  display: flex;
  flex-wrap: wrap;
  margin-top: 24rpx;
}

.ex-chip {
  font-size: 23rpx;
  color: var(--primary);
  background: var(--primary-light);
  border: 1rpx solid var(--primary-light);
  padding: 10rpx 24rpx;
  border-radius: 100rpx;
  margin: 0 14rpx 14rpx 0;
}

.parse-btn {
  margin-top: 36rpx;
}

.note {
  text-align: center;
  font-size: 23rpx;
  color: var(--text-sub);
  padding: 28rpx 60rpx;
  line-height: 1.6;
}

/* 草稿 */
.draft-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 28rpx;
}

.draft-title {
  font-size: 28rpx;
  font-weight: 700;
  color: var(--text);
}

.conf-tag {
  font-size: 22rpx;
  padding: 8rpx 20rpx;
  border-radius: 100rpx;
  background: #eaf3ea;
  color: #5c8a5a;
  font-weight: 600;
}

.conf-tag.low {
  background: #f6f1e0;
  color: #b07a45;
}

.source-tag {
  font-size: 22rpx;
  padding: 8rpx 20rpx;
  border-radius: 100rpx;
  background: linear-gradient(135deg, #c2703f, #c2703f);
  color: var(--card);
  font-weight: 600;
  white-space: nowrap;
}

.source-tag.local {
  background: var(--border);
  color: var(--text-sub);
}

.warn-box {
  margin-bottom: 20rpx;
}

.warn-item {
  font-size: 23rpx;
  color: #a9714b;
  background: #f6f1e0;
  border: 1rpx solid #fde68a;
  border-radius: 14rpx;
  padding: 14rpx 20rpx;
  margin-bottom: 10rpx;
  line-height: 1.5;
}

.amount-edit {
  font-size: 44rpx;
  font-weight: 700;
  height: 104rpx;
  line-height: 104rpx;
  color: var(--primary);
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
  margin: 30rpx 0 16rpx;
}

.raw-box {
  margin-top: 28rpx;
  padding: 22rpx;
  background: var(--card-soft);
  border: 1rpx solid var(--border);
  border-radius: 14rpx;
}

.raw-label {
  font-size: 22rpx;
  color: var(--text-sub);
  margin-right: 12rpx;
}

.raw-text {
  font-size: 24rpx;
  color: var(--text-sub);
}

.save-btn {
  margin-top: 44rpx;
}

.back-btn {
  margin-top: 20rpx;
}
</style>
