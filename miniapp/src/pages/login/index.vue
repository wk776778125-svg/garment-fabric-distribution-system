<template>
  <view class="app-page login-page">
    <view class="app-shell">
      <view class="app-hero login-hero">
        <view class="hero-top">
          <text class="app-badge">生产协同</text>
        </view>
        <text class="app-title">裁床分配系统</text>
        <text class="app-subtitle">用一个账号进入对应工作台，完成录单、分配、执行和统计。</text>
      </view>

      <view class="app-panel app-panel-soft login-panel">
        <view class="panel-header">
          <text class="app-section-title">账号登录</text>
          <text class="app-section-desc">登录后会自动进入对应角色页面。</text>
        </view>

        <view class="form">
          <view class="form-item">
            <text class="label">用户名</text>
            <input
              class="app-input"
              v-model="form.username"
              placeholder="请输入用户名"
              maxlength="32"
            />
          </view>
          <view class="form-item">
            <text class="label">密码</text>
            <input
              class="app-input"
              type="password"
              v-model="form.password"
              placeholder="请输入密码"
              maxlength="32"
            />
          </view>
          <button class="app-btn-primary submit-btn" :disabled="submitting" @tap="submitLogin">
            {{ submitting ? '登录中...' : '进入系统' }}
          </button>
        </view>

        <view class="app-divider"></view>

        <view class="tips">
          <text class="tips-title">登录说明</text>
          <text class="tips-text">管理员、员工管理员、裁货员工、普通员工都使用账号密码登录，不再手动切换角色。</text>
        </view>
      </view>
    </view>
  </view>
</template>

<script>
import { getErrorMessage, request } from '@/utils/request.js'

export default {
  data() {
    return {
      form: {
        username: '',
        password: '',
      },
      submitting: false,
    }
  },
  onLoad() {
    const user = uni.getStorageSync('user') || {}
    if (user.userId && user.token) {
      uni.reLaunch({ url: '/pages/home/index' })
    }
  },
  methods: {
    async submitLogin() {
      if (this.submitting) return
      const username = (this.form.username || '').trim()
      const password = this.form.password || ''
      if (!username || !password) {
        uni.showToast({ title: '请输入用户名和密码', icon: 'none' })
        return
      }
      this.submitting = true
      try {
        const res = await request({
          url: '/api/auth/login',
          method: 'POST',
          data: { username, password },
        })
        if (res.code === 200 && res.data) {
          uni.setStorageSync('user', {
            userId: res.data.userId,
            username: res.data.username,
            role: res.data.role || 'WORKER',
            token: res.data.token || '',
          })
          uni.showToast({ title: '登录成功' })
          setTimeout(() => {
            uni.reLaunch({ url: '/pages/home/index' })
          }, 220)
        } else {
          uni.showToast({ title: res.message || '登录失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '登录失败'), icon: 'none' })
      } finally {
        this.submitting = false
      }
    },
  },
}
</script>

<style>
.login-page {
  display: flex;
  align-items: stretch;
}

.login-hero {
  padding-top: 28rpx;
  padding-bottom: 10rpx;
}

.hero-top {
  margin-bottom: 18rpx;
}

.login-panel {
  padding: 34rpx 28rpx 30rpx;
}

.panel-header {
  margin-bottom: 28rpx;
}

.form {
  display: flex;
  flex-direction: column;
  gap: 22rpx;
}

.form-item {
  display: flex;
  flex-direction: column;
  gap: 12rpx;
}

.label {
  font-size: 24rpx;
  color: var(--app-text-2);
  font-weight: 500;
}

.submit-btn {
  margin-top: 8rpx;
}

.tips {
  padding-top: 24rpx;
}

.tips-title {
  display: block;
  font-size: 24rpx;
  font-weight: 600;
  color: var(--app-text);
}

.tips-text {
  display: block;
  margin-top: 10rpx;
  font-size: 24rpx;
  line-height: 1.7;
  color: var(--app-text-3);
}
</style>
