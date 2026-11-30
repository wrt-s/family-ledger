<template>
  <view v-if="modelValue" class="sheet-mask" @click="close">
    <view class="sheet" @click.stop>
      <view class="sheet-head">
        <text class="sheet-title">{{ title }}</text>
        <text class="sheet-close" @click="close">✕</text>
      </view>
      <scroll-view scroll-y class="sheet-body">
        <slot />
      </scroll-view>
      <view class="row-btns">
        <button class="btn-ghost" hover-class="none" @click="close">{{ showConfirm ? '取消' : '关闭' }}</button>
        <button v-if="showConfirm" class="btn-primary" hover-class="none" @click="$emit('confirm')">确定</button>
      </view>
    </view>
  </view>
</template>

<script setup>
defineProps({
  modelValue: Boolean,
  title: { type: String, default: '' },
  showConfirm: { type: Boolean, default: true }
})
const emit = defineEmits(['update:modelValue', 'confirm'])
function close() {
  emit('update:modelValue', false)
}
</script>

<style scoped>
.sheet-mask {
  position: fixed; inset: 0; z-index: 999;
  background: rgba(61, 50, 41, 0.5);
  display: flex; align-items: flex-end;
}
.sheet {
  width: 100%; max-height: 82vh;
  background: #fffdf9;
  border-radius: 36rpx 36rpx 0 0;
  padding: 32rpx 30rpx calc(32rpx + env(safe-area-inset-bottom));
  box-shadow: 0 -12rpx 40rpx rgba(61, 50, 41, 0.15);
}
.sheet-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 24rpx; }
.sheet-title { font-size: 32rpx; font-weight: 800; color: #3d3229; }
.sheet-close { font-size: 30rpx; color: #a3947e; padding: 8rpx; }
.sheet-body { max-height: 58vh; }
.row-btns { display: flex; gap: 20rpx; margin-top: 28rpx; }
.row-btns button { flex: 1; margin: 0; }
</style>
