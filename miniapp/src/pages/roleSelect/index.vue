<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">账号登录</text>
        <text class="app-subtitle">系统已改为账号登录，角色会根据账号自动进入对应工作台。</text>
      </view>
      <view class="app-panel app-panel-soft entry-panel">
        <text class="entry-title">请使用账号密码进入系统</text>
        <text class="entry-desc">这个页面只保留为旧入口兼容，不再支持手动切换角色。</text>
        <button class="app-btn-primary btn-login" @tap="goLogin">前往登录</button>
      </view>
    </view>
  </view>
</template>

<script>
export default {
  onLoad() {
    setTimeout(() => {
      this.goLogin()
    }, 500)
  },
  methods: {
    goLogin() {
      uni.reLaunch({
        url: '/pages/login/index',
      })
    },
  },
}
</script>

<style>
.entry-panel {
  padding: 28rpx;
}

.entry-title {
  display: block;
  font-size: 30rpx;
  font-weight: 700;
  color: var(--app-text);
}

.entry-desc {
  display: block;
  margin-top: 10rpx;
  margin-bottom: 24rpx;
  font-size: 24rpx;
  line-height: 1.55;
  color: var(--app-text-3);
}
</style>
