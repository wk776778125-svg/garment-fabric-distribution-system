<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">裁床分配系统</text>
        <text class="app-subtitle">正在进入登录页。</text>
      </view>
    </view>
  </view>
</template>

<script>
export default {
  onLoad() {
    uni.reLaunch({ url: '/pages/login/index' })
  },
  methods: {},
}
</script>
