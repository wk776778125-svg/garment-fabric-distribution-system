<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">数据统计</text>
        <text class="app-subtitle">总览本月生产情况，并按总体、客户或款号查看变化趋势与排行结果。</text>
      </view>

      <view class="kpi-grid">
        <view class="app-panel app-panel-soft kpi-card">
          <text class="kpi-label">上月已裁</text>
          <text class="kpi-value">{{ overview.lastMonthCutPieces || 0 }}</text>
          <text class="kpi-unit">件</text>
        </view>
        <view class="app-panel app-panel-soft kpi-card">
          <text class="kpi-label">本月已裁</text>
          <text class="kpi-value">{{ overview.currentMonthCutPieces || 0 }}</text>
          <text class="kpi-unit">件</text>
        </view>
        <view class="app-panel app-panel-soft kpi-card kpi-ok">
          <text class="kpi-label">本月完成</text>
          <text class="kpi-value">{{ overview.currentMonthCompletedPieces || 0 }}</text>
          <text class="kpi-unit">件</text>
        </view>
        <view class="app-panel app-panel-soft kpi-card kpi-warn">
          <text class="kpi-label">本月未完成</text>
          <text class="kpi-value">{{ overview.currentMonthUncompletedPieces || 0 }}</text>
          <text class="kpi-unit">件</text>
        </view>
      </view>

      <view class="app-panel rate-panel">
        <view class="rate-row">
          <view>
            <text class="rate-title">本月完成率</text>
            <text class="rate-value">{{ completionRateText }}</text>
          </view>
          <view class="rate-badge">{{ overview.month || '-' }}</view>
        </view>
      </view>

      <view class="app-panel filter-panel">
        <view class="panel-head">
          <view>
            <text class="app-section-title">统计维度</text>
            <text class="app-section-desc">先决定看总体、客户还是款号，再切时间范围和图表视角。</text>
          </view>
        </view>

        <view class="filter-group">
          <text class="filter-label">维度</text>
          <view class="chip-row">
            <view
              v-for="item in dimensionOptions"
              :key="item.value"
              :class="['filter-chip', dimension === item.value ? 'filter-chip-active' : '']"
              @tap="onDimensionChange(item.value)"
            >{{ item.label }}</view>
          </view>
        </view>

        <view class="filter-group">
          <text class="filter-label">时间范围</text>
          <view class="chip-row">
            <view
              v-for="item in periodOptions"
              :key="item.value"
              :class="['filter-chip', period === item.value ? 'filter-chip-active' : '']"
              @tap="onPeriodChange(item.value)"
            >{{ item.label }}</view>
          </view>
        </view>

        <view class="filter-group">
          <text class="filter-label">查看方式</text>
          <view class="chip-row">
            <view
              v-for="item in viewOptions"
              :key="item.value"
              :class="['filter-chip', view === item.value ? 'filter-chip-active' : '', totalOnlyViewDisabled ? 'filter-chip-disabled' : '']"
              @tap="onViewChange(item.value)"
            >{{ item.label }}</view>
          </view>
        </view>
      </view>

      <view class="app-panel chart-panel" v-if="rows.length">
        <view class="panel-head">
          <view>
            <text class="app-section-title">统计结果</text>
            <text class="app-section-desc">下方按当前维度与时间范围展示件数分布。</text>
          </view>
        </view>

        <view class="chart-list">
          <view class="chart-row" v-for="(row, idx) in rows" :key="idx">
            <view class="chart-head">
              <text class="chart-label">{{ row.label }}</text>
              <text class="chart-value">{{ row.value }}件</text>
            </view>
            <view class="bar-wrap">
              <view class="bar-fill" :style="{ width: row.width + '%' }"></view>
            </view>
          </view>
        </view>
      </view>

      <view v-else-if="!loading" class="app-panel empty-panel">
        <text class="empty-title">暂无统计数据</text>
        <text class="empty-desc">当前维度和时间范围下没有结果，可以换个时间范围或切换到总体查看。</text>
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
      overview: {
        month: '',
        lastMonthCutPieces: 0,
        currentMonthCutPieces: 0,
        currentMonthCompletedPieces: 0,
        currentMonthUncompletedPieces: 0,
        completionRate: 0,
      },
      dimension: 'total',
      period: '7d',
      view: 'trend',
      labels: [],
      values: [],
      dimensionOptions: [
        { label: '总体', value: 'total' },
        { label: '客户', value: 'customer' },
        { label: '款号', value: 'variant' },
      ],
      periodOptions: [
        { label: '近7天', value: '7d' },
        { label: '近1月', value: '1m' },
        { label: '近3月', value: '3m' },
        { label: '近6月', value: '6m' },
      ],
      viewOptions: [
        { label: '变化', value: 'trend' },
        { label: '排行', value: 'rank' },
      ],
    }
  },
  computed: {
    completionRateText() {
      const n = Number(this.overview.completionRate || 0)
      return n.toFixed(1) + '%'
    },
    totalOnlyViewDisabled() {
      return this.dimension !== 'total'
    },
    rows() {
      const max = this.values.length ? Math.max(...this.values) : 0
      return this.labels.map((label, i) => {
        const value = Number(this.values[i] || 0)
        const width = max > 0 ? Math.max(4, Math.round((value / max) * 100)) : 0
        return { label, value, width }
      })
    },
  },
  onLoad() {
    this.loadAll()
  },
  onPullDownRefresh() {
    this.loadAll().finally(() => uni.stopPullDownRefresh())
  },
  methods: {
    onDimensionChange(value) {
      if (this.dimension === value) return
      this.dimension = value
      if (value !== 'total') this.view = 'rank'
      this.loadTrend()
    },
    onPeriodChange(value) {
      if (this.period === value) return
      this.period = value
      this.loadTrend()
    },
    onViewChange(value) {
      if (this.dimension !== 'total') return
      if (this.view === value) return
      this.view = value
      this.loadTrend()
    },
    async loadAll() {
      this.loading = true
      try {
        await Promise.all([this.loadOverview(), this.loadTrend()])
      } finally {
        this.loading = false
      }
    },
    async loadOverview() {
      try {
        const res = await request({ url: '/api/staff/admin-stats/overview', method: 'GET' })
        if (res.code === 200 && res.data) {
          this.overview = {
            ...this.overview,
            ...res.data,
          }
        } else {
          uni.showToast({ title: res.message || '加载概览失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载概览失败'), icon: 'none' })
      }
    },
    async loadTrend() {
      try {
        const query = [
          'dimension=' + encodeURIComponent(this.dimension),
          'period=' + encodeURIComponent(this.period),
          'view=' + encodeURIComponent(this.view),
        ].join('&')
        const res = await request({ url: '/api/staff/admin-stats/trend?' + query, method: 'GET' })
        if (res.code === 200 && res.data) {
          this.labels = res.data.labels || []
          this.values = (res.data.values || []).map((v) => Number(v || 0))
        } else {
          uni.showToast({ title: res.message || '加载趋势失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载趋势失败'), icon: 'none' })
      }
    },
  },
}
</script>

<style>
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14rpx;
}

.kpi-card {
  padding: 24rpx 22rpx;
}

.kpi-ok {
  border-color: rgba(56, 158, 13, 0.12);
}

.kpi-warn {
  border-color: rgba(212, 107, 8, 0.12);
}

.kpi-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.kpi-value {
  display: block;
  margin-top: 12rpx;
  font-size: 34rpx;
  font-weight: 700;
  color: var(--app-text);
}

.kpi-unit {
  display: block;
  margin-top: 6rpx;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.rate-panel,
.filter-panel,
.chart-panel {
  padding: 28rpx;
}

.rate-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16rpx;
}

.rate-title {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.rate-value {
  display: block;
  margin-top: 10rpx;
  font-size: 34rpx;
  font-weight: 700;
  color: var(--app-primary);
}

.rate-badge {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 52rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  background: var(--app-primary-soft);
  color: var(--app-primary);
  font-size: 23rpx;
  font-weight: 700;
}

.panel-head {
  margin-bottom: 20rpx;
}

.filter-group + .filter-group {
  margin-top: 18rpx;
}

.filter-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 12rpx;
}

.filter-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 58rpx;
  padding: 0 20rpx;
  border-radius: 999rpx;
  background: #f2f5f9;
  color: var(--app-text-2);
  font-size: 24rpx;
  font-weight: 600;
}

.filter-chip-active {
  background: var(--app-primary-soft);
  color: var(--app-primary);
}

.filter-chip-disabled {
  color: #b9c0cb;
}

.chart-list {
  display: flex;
  flex-direction: column;
  gap: 14rpx;
}

.chart-row {
  padding: 16rpx 0;
  border-bottom: 1rpx solid var(--app-border);
}

.chart-row:last-child {
  border-bottom: none;
}

.chart-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16rpx;
  margin-bottom: 10rpx;
}

.chart-label {
  flex: 1;
  font-size: 24rpx;
  color: var(--app-text);
}

.chart-value {
  flex-shrink: 0;
  font-size: 24rpx;
  color: var(--app-text-2);
}

.bar-wrap {
  width: 100%;
  height: 12rpx;
  border-radius: 999rpx;
  background: #edf2f8;
  overflow: hidden;
}

.bar-fill {
  height: 100%;
  border-radius: 999rpx;
  background: linear-gradient(135deg, var(--app-primary) 0%, var(--app-primary-strong) 100%);
}

.empty-panel {
  padding: 56rpx 36rpx;
  text-align: center;
}

.empty-title {
  display: block;
  font-size: 30rpx;
  font-weight: 600;
  color: var(--app-text);
}

.empty-desc {
  display: block;
  margin-top: 12rpx;
  font-size: 24rpx;
  line-height: 1.6;
  color: var(--app-text-3);
}
</style>
