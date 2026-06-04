<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">完成件数明细</text>
        <text class="app-subtitle">查看本月和上月完成量，方便对账结算。</text>
      </view>

      <template v-if="userId">
      <view class="summary-grid">
        <view class="app-panel app-panel-soft summary-card">
          <text class="summary-label">本月完成</text>
          <text class="summary-value">{{ thisMonth.totalPieces || 0 }}</text>
          <text class="summary-unit">件</text>
        </view>
        <view class="app-panel app-panel-soft summary-card">
          <text class="summary-label">上月完成</text>
          <text class="summary-value">{{ lastMonth.totalPieces || 0 }}</text>
          <text class="summary-unit">件</text>
        </view>
      </view>

      <view class="app-panel month-panel">
        <view class="panel-head">
          <view>
            <text class="app-section-title">本月完成</text>
            <text class="app-section-desc">按完成时间展示本月已完成床货。</text>
          </view>
          <text class="panel-total">{{ thisMonth.totalPieces || 0 }}件</text>
        </view>
        <view class="detail-list" v-if="thisMonth.detail && thisMonth.detail.length">
          <view class="detail-row" v-for="(d, i) in thisMonth.detail" :key="i">
            <view class="detail-main">
              <text class="d-title">款号 {{ d.variantNumber }} · 床号 {{ d.bedNumber }}</text>
              <text class="d-sub">布号 {{ d.clothNumber || '-' }} · {{ formatTime(d.completedAt) }}</text>
            </view>
            <text class="d-pieces">{{ d.account }}件</text>
          </view>
        </view>
        <view v-else class="empty-inline">本月暂无完成记录</view>
      </view>

      <view class="app-panel month-panel">
        <view class="panel-head">
          <view>
            <text class="app-section-title">上月完成</text>
            <text class="app-section-desc">用于和本月完成量做简单对比。</text>
          </view>
          <text class="panel-total">{{ lastMonth.totalPieces || 0 }}件</text>
        </view>
        <view class="detail-list" v-if="lastMonth.detail && lastMonth.detail.length">
          <view class="detail-row" v-for="(d, i) in lastMonth.detail" :key="i">
            <view class="detail-main">
              <text class="d-title">款号 {{ d.variantNumber }} · 床号 {{ d.bedNumber }}</text>
              <text class="d-sub">布号 {{ d.clothNumber || '-' }} · {{ formatTime(d.completedAt) }}</text>
            </view>
            <text class="d-pieces">{{ d.account }}件</text>
          </view>
        </view>
        <view v-else class="empty-inline">上月暂无完成记录</view>
      </view>
    </template>
    </view>
  </view>
</template>

<script>
import { getErrorMessage, request } from '@/utils/request.js'

export default {
  data() {
    return {
      userId: '',
      thisMonth: { totalPieces: 0, detail: [] },
      lastMonth: { totalPieces: 0, detail: [] },
    }
  },
  onLoad() {
    const user = uni.getStorageSync('user') || {}
    this.userId = user.userId || user.id || ''
    if (this.userId) this.loadStats()
    else uni.reLaunch({ url: '/pages/login/index' })
  },
  onPullDownRefresh() {
    if (this.userId) this.loadStats().finally(() => uni.stopPullDownRefresh())
    else uni.stopPullDownRefresh()
  },
  methods: {
    formatTime(t) {
      if (!t) return '-'
      const s = typeof t === 'string' ? t : String(t)
      return s.replace('T', ' ').substring(0, 16)
    },
    async loadStats() {
      if (!this.userId) return
      try {
        const res = await request({ url: '/api/staff/my-stats?userId=' + encodeURIComponent(this.userId), method: 'GET' })
        if (res.code === 200) {
          this.thisMonth = res.thisMonth || { totalPieces: 0, detail: [] }
          this.lastMonth = res.lastMonth || { totalPieces: 0, detail: [] }
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载失败'), icon: 'none' })
      }
    },
  },
}
</script>

<style>
.summary-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14rpx;
}

.summary-card {
  padding: 24rpx;
}

.summary-label {
  display: block;
  font-size: 23rpx;
  color: var(--app-text-3);
}

.summary-value {
  display: inline-block;
  margin-top: 12rpx;
  font-size: 42rpx;
  line-height: 1;
  font-weight: 700;
  color: var(--app-primary);
}

.summary-unit {
  margin-left: 6rpx;
  font-size: 23rpx;
  color: var(--app-text-3);
}

.month-panel {
  padding: 24rpx;
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16rpx;
  margin-bottom: 18rpx;
}

.panel-total {
  flex-shrink: 0;
  min-height: 44rpx;
  line-height: 44rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  font-size: 23rpx;
  font-weight: 600;
  color: var(--app-primary);
  background: var(--app-primary-soft);
}

.detail-list {
  border-top: 1rpx solid var(--app-border);
}

.detail-row {
  display: flex;
  align-items: center;
  gap: 16rpx;
  padding: 18rpx 0;
  border-bottom: 1rpx solid var(--app-border);
}

.detail-row:last-child {
  border-bottom: none;
  padding-bottom: 0;
}

.detail-main {
  flex: 1;
  min-width: 0;
}

.d-title {
  display: block;
  font-size: 26rpx;
  font-weight: 600;
  color: var(--app-text);
}

.d-sub {
  display: block;
  margin-top: 6rpx;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.d-pieces {
  flex-shrink: 0;
  font-size: 26rpx;
  font-weight: 700;
  color: var(--app-primary);
}

.empty-inline {
  padding: 30rpx 0 6rpx;
  text-align: center;
  color: var(--app-text-3);
  font-size: 25rpx;
}
</style>
