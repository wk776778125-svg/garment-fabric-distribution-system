<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">工号{{ workNum || '-' }} 明细</text>
        <text class="app-subtitle">按床货单位查看该员工的分配件数与完成状态。</text>
      </view>

      <view class="app-panel meta-panel">
        <view class="meta-item">
          <text class="meta-label">分组</text>
          <text class="meta-value">{{ groupNum || '-' }}</text>
        </view>
        <view class="meta-item">
          <text class="meta-label">{{ periodType === 'day' ? '统计日期' : '统计月份' }}</text>
          <text class="meta-value">{{ periodValue || '-' }}</text>
        </view>
      </view>

      <view class="summary-grid">
        <view class="app-panel app-panel-soft summary-card">
          <text class="summary-label">分配总件数</text>
          <text class="summary-value">{{ totalAssignedPieces }}</text>
          <text class="summary-unit">件</text>
        </view>
        <view class="app-panel app-panel-soft summary-card">
          <text class="summary-label">完成总件数</text>
          <text class="summary-value">{{ totalCompletedPieces }}</text>
          <text class="summary-unit">件</text>
        </view>
      </view>

      <view class="list-head" v-if="rows.length">
        <text class="list-title">床货明细</text>
        <text class="list-desc">共 {{ rows.length }} 条</text>
      </view>

      <view class="list" v-if="rows.length">
      <view class="app-card detail-card" v-for="(row, idx) in rows" :key="row.cutSheetId + '-' + idx">
        <view class="card-top">
          <view>
            <text class="card-title">款号 {{ row.variantNumber || '-' }} · 床号 {{ row.bedNumber || '-' }}</text>
            <text class="card-sub">完成时间 {{ formatTime(row.completedAt) }}</text>
          </view>
          <text :class="['status-badge', 'status-badge-' + Number(row.status || 0)]">{{ statusText(row.status) }}</text>
        </view>
        <view class="card-meta">
          <view class="pill">
            <text class="pill-label">分配</text>
            <text class="pill-value">{{ row.assignedPieces || 0 }}件</text>
          </view>
        </view>
      </view>
    </view>
      <view v-else-if="!loading" class="app-panel empty-panel">
        <text class="empty-title">暂无明细</text>
        <text class="empty-desc">当前筛选条件下没有该员工的床货记录。</text>
      </view>
    </view>
  </view>
</template>

<script>
import { getErrorMessage, request } from '@/utils/request.js'

export default {
  data() {
    return {
      loading: false,
      staffId: '',
      workNum: '',
      groupNum: '',
      periodType: 'day',
      periodValue: '',
      bedNumber: '',
      variantNumber: '',
      rows: [],
      totalAssignedPieces: 0,
      totalCompletedPieces: 0,
    }
  },
  onLoad(options) {
    this.staffId = options.staffId || ''
    this.workNum = options.workNum || ''
    this.groupNum = options.groupNum || ''
    this.periodType = options.periodType === 'month' ? 'month' : 'day'
    this.periodValue = options.periodValue || ''
    this.bedNumber = options.bedNumber || ''
    this.variantNumber = options.variantNumber || ''
    this.loadDetail()
  },
  onPullDownRefresh() {
    this.loadDetail().finally(() => uni.stopPullDownRefresh())
  },
  methods: {
    statusText(s) {
      if (s === 2) return '已完成'
      if (s === 1) return '进行中'
      return '未完成'
    },
    formatTime(t) {
      if (!t) return '-'
      const s = typeof t === 'string' ? t : String(t)
      return s.replace('T', ' ').substring(0, 16)
    },
    buildQuery() {
      const q = []
      q.push('periodType=' + encodeURIComponent(this.periodType))
      q.push('periodValue=' + encodeURIComponent(this.periodValue))
      if (this.bedNumber !== '' && this.bedNumber != null) q.push('bedNumber=' + encodeURIComponent(String(this.bedNumber)))
      if (this.variantNumber && this.variantNumber.trim()) q.push('variantNumber=' + encodeURIComponent(this.variantNumber.trim()))
      return q.join('&')
    },
    async loadDetail() {
      if (!this.staffId) return
      this.loading = true
      try {
        const url = '/api/staff/admin-completion/staff/' + encodeURIComponent(this.staffId) + '/details?' + this.buildQuery()
        const res = await request({ url, method: 'GET' })
        if (res.code === 200) {
          this.workNum = res.workNum || this.workNum
          this.groupNum = res.groupNum || this.groupNum
          this.rows = res.data || []
          this.totalAssignedPieces = this.rows.reduce((sum, r) => sum + (Number(r.assignedPieces || 0)), 0)
          this.totalCompletedPieces = this.rows
            .filter((r) => Number(r.status) === 2)
            .reduce((sum, r) => sum + (Number(r.assignedPieces || 0)), 0)
        } else {
          uni.showToast({ title: res.message || '加载失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载失败'), icon: 'none' })
      } finally {
        this.loading = false
      }
    },
  },
}
</script>

<style>
.meta-panel {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14rpx;
  padding: 18rpx;
}

.meta-item {
  padding: 16rpx;
  border-radius: var(--app-radius-md);
  background: var(--app-surface-soft);
}

.meta-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.meta-value {
  display: block;
  margin-top: 8rpx;
  font-size: 26rpx;
  font-weight: 600;
  color: var(--app-text);
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14rpx;
}

.summary-card {
  padding: 22rpx;
}

.summary-label {
  display: block;
  font-size: 23rpx;
  color: var(--app-text-3);
}

.summary-value {
  display: inline-block;
  margin-top: 12rpx;
  font-size: 40rpx;
  line-height: 1;
  font-weight: 700;
  color: var(--app-primary);
}

.summary-unit {
  margin-left: 6rpx;
  font-size: 23rpx;
  color: var(--app-text-3);
}

.list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 2rpx 4rpx;
}

.list-title {
  font-size: 29rpx;
  font-weight: 700;
  color: var(--app-text);
}

.list-desc {
  font-size: 23rpx;
  color: var(--app-text-3);
}

.list {
  display: flex;
  flex-direction: column;
  gap: 14rpx;
}

.detail-card {
  padding: 22rpx;
}

.card-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16rpx;
}

.card-title {
  display: block;
  font-size: 28rpx;
  font-weight: 700;
  color: var(--app-text);
}

.card-sub {
  display: block;
  margin-top: 8rpx;
  font-size: 23rpx;
  color: var(--app-text-3);
}

.status-badge {
  flex-shrink: 0;
  min-height: 44rpx;
  line-height: 44rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  font-size: 22rpx;
  font-weight: 600;
  color: var(--app-warning);
  background: #fff7ed;
}

.status-badge-1 {
  color: var(--app-primary);
  background: var(--app-primary-soft);
}

.status-badge-2 {
  color: var(--app-success);
  background: #ecfdf3;
}

.card-meta {
  display: flex;
  gap: 12rpx;
  margin-top: 18rpx;
}

.pill {
  display: inline-flex;
  align-items: center;
  gap: 8rpx;
  min-height: 44rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  background: var(--app-surface-soft);
}

.pill-label {
  font-size: 22rpx;
  color: var(--app-text-3);
}

.pill-value {
  font-size: 24rpx;
  font-weight: 700;
  color: var(--app-text);
}

.empty-panel {
  padding: 60rpx 28rpx;
  text-align: center;
}

.empty-title {
  display: block;
  font-size: 28rpx;
  font-weight: 700;
  color: var(--app-text);
}

.empty-desc {
  display: block;
  margin-top: 10rpx;
  font-size: 24rpx;
  line-height: 1.55;
  color: var(--app-text-3);
}
</style>
