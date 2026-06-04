<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">员工完成情况</text>
        <text class="app-subtitle">按日或按月查看各员工的分配件数和完成件数，也支持按分组、床号、款号继续筛选。</text>
      </view>

      <view class="app-panel filter-panel">
        <view class="panel-head">
          <view>
            <text class="app-section-title">统计条件</text>
            <text class="app-section-desc">先选统计周期，再叠加分组、床号和款号过滤。</text>
          </view>
        </view>

        <view class="period-row">
          <view :class="['period-chip', periodType === 'day' ? 'period-chip-active' : '']" @tap="switchPeriod('day')">按日</view>
          <view :class="['period-chip', periodType === 'month' ? 'period-chip-active' : '']" @tap="switchPeriod('month')">按月</view>
        </view>

        <view class="filter-grid">
          <view class="field-card">
            <text class="field-label">{{ periodType === 'day' ? '统计日期' : '统计月份' }}</text>
            <picker v-if="periodType === 'day'" mode="date" :value="dayValue" fields="day" @change="onDayChange">
              <view class="picker-box">
                <text class="picker-value picker-value-filled">{{ dayValue }}</text>
              </view>
            </picker>
            <picker v-else mode="date" fields="month" :value="monthValue + '-01'" @change="onMonthChange">
              <view class="picker-box">
                <text class="picker-value picker-value-filled">{{ monthValue }}</text>
              </view>
            </picker>
          </view>

          <view class="field-card">
            <text class="field-label">分组</text>
            <picker :range="groupOptions" range-key="label" :value="groupIndex" @change="onGroupChange">
              <view class="picker-box">
                <text class="picker-value picker-value-filled">{{ currentGroupLabel }}</text>
              </view>
            </picker>
          </view>

          <view class="field-card">
            <text class="field-label">床号</text>
            <input class="app-input" type="number" v-model="bedNumber" placeholder="可选" />
          </view>

          <view class="field-card">
            <text class="field-label">款号</text>
            <input class="app-input" v-model="variantNumber" placeholder="可选" />
          </view>
        </view>

        <view class="filter-actions">
          <button class="app-btn-primary filter-btn" @tap="onSearch">搜索结果</button>
          <button class="app-btn-secondary filter-btn" @tap="onClear">清空条件</button>
        </view>
      </view>

      <view class="summary-grid">
        <view class="app-panel app-panel-soft sum-card">
          <text class="sum-label">分配总件数</text>
          <text class="sum-value">{{ totalAssignedPieces }}</text>
        </view>
        <view class="app-panel app-panel-soft sum-card">
          <text class="sum-label">完成总件数</text>
          <text class="sum-value">{{ totalCompletedPieces }}</text>
        </view>
        <view class="app-panel app-panel-soft sum-card">
          <text class="sum-label">完成率</text>
          <text class="sum-value">{{ completionRate }}</text>
        </view>
      </view>

      <view class="list-summary" v-if="rows.length">
        <text class="summary-main">当前共 {{ rows.length }} 名员工</text>
        <text class="summary-sub">点击某个员工可进入床货明细</text>
      </view>

      <view class="row-list" v-if="rows.length">
        <view class="app-card row-card" v-for="row in rows" :key="row.staffId" @tap="goDetail(row)">
          <view class="row-head">
            <view class="row-main">
              <text class="row-title">工号{{ row.workNum || '-' }}</text>
              <text class="row-sub">分组 {{ row.groupNum || '-' }}</text>
            </view>
            <view class="detail-entry">查看明细</view>
          </view>

          <view class="row-meta">
            <view class="meta-pill">
              <text class="meta-key">分配</text>
              <text class="meta-value">{{ row.assignedTotalPieces || 0 }}件</text>
            </view>
            <view class="meta-pill">
              <text class="meta-key">完成</text>
              <text class="meta-value">{{ row.completedTotalPieces || 0 }}件</text>
            </view>
          </view>
        </view>
      </view>

      <view v-else-if="!loading" class="app-panel empty-panel">
        <text class="empty-title">暂无数据</text>
        <text class="empty-desc">当前筛选条件下没有员工完成情况记录，试试切换时间或清空过滤条件。</text>
      </view>
    </view>
  </view>
</template>

<script>
import { getErrorMessage, request } from '@/utils/request.js'

function todayStr() {
  const d = new Date()
  const yyyy = d.getFullYear()
  const mm = String(d.getMonth() + 1).padStart(2, '0')
  const dd = String(d.getDate()).padStart(2, '0')
  return `${yyyy}-${mm}-${dd}`
}

export default {
  data() {
    const today = todayStr()
    return {
      loading: false,
      rows: [],
      totalAssignedPieces: 0,
      totalCompletedPieces: 0,
      periodType: 'month',
      dayValue: today,
      monthValue: today.slice(0, 7),
      groupOptions: [{ label: '全部分组', value: '' }],
      groupIndex: 0,
      bedNumber: '',
      variantNumber: '',
    }
  },
  computed: {
    currentGroupLabel() {
      const g = this.groupOptions[this.groupIndex]
      return g ? g.label : '全部分组'
    },
    completionRate() {
      const assigned = Number(this.totalAssignedPieces || 0)
      const completed = Number(this.totalCompletedPieces || 0)
      if (assigned <= 0) return '0.0%'
      return (completed * 100 / assigned).toFixed(1) + '%'
    },
  },
  onLoad() {
    this.loadGroupOptions()
    this.loadSummary()
  },
  onPullDownRefresh() {
    this.loadSummary().finally(() => uni.stopPullDownRefresh())
  },
  methods: {
    async loadGroupOptions() {
      try {
        const res = await request({ url: '/api/staff?page=1&size=1000', method: 'GET' })
        if (res.code !== 200 || !res.data) return
        const records = res.data.records || []
        const groups = Array.from(new Set(records.map((r) => r.groupNum).filter((v) => v != null && String(v).trim() !== '')))
          .map((g) => String(g).trim())
          .sort((a, b) => a.localeCompare(b, 'zh-Hans-CN', { numeric: true }))
        this.groupOptions = [{ label: '全部分组', value: '' }].concat(groups.map((g) => ({ label: '分组 ' + g, value: g })))
        if (this.groupIndex >= this.groupOptions.length) this.groupIndex = 0
      } catch (e) {
        // ignore
      }
    },
    switchPeriod(type) {
      if (this.periodType === type) return
      this.periodType = type
      this.loadSummary()
    },
    onDayChange(e) {
      this.dayValue = e.detail.value
      this.loadSummary()
    },
    onMonthChange(e) {
      this.monthValue = (e.detail.value || '').slice(0, 7)
      this.loadSummary()
    },
    onGroupChange(e) {
      this.groupIndex = Number(e.detail.value) || 0
      this.loadSummary()
    },
    onSearch() {
      this.loadSummary()
    },
    onClear() {
      this.groupIndex = 0
      this.bedNumber = ''
      this.variantNumber = ''
      this.loadSummary()
    },
    buildQuery() {
      const query = []
      query.push('periodType=' + encodeURIComponent(this.periodType))
      query.push('periodValue=' + encodeURIComponent(this.periodType === 'day' ? this.dayValue : this.monthValue))
      const group = this.groupOptions[this.groupIndex] ? this.groupOptions[this.groupIndex].value : ''
      if (group) query.push('groupNum=' + encodeURIComponent(group))
      if (this.bedNumber !== '' && this.bedNumber != null) query.push('bedNumber=' + encodeURIComponent(String(this.bedNumber)))
      if (this.variantNumber && this.variantNumber.trim()) query.push('variantNumber=' + encodeURIComponent(this.variantNumber.trim()))
      return query.join('&')
    },
    async loadSummary() {
      this.loading = true
      try {
        const url = '/api/staff/admin-completion/summary?' + this.buildQuery()
        const res = await request({ url, method: 'GET' })
        if (res.code === 200) {
          this.rows = res.data || []
          this.totalAssignedPieces = Number(res.totalAssignedPieces || 0)
          this.totalCompletedPieces = Number(res.totalCompletedPieces || 0)
        } else {
          uni.showToast({ title: res.message || '加载失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载失败'), icon: 'none' })
      } finally {
        this.loading = false
      }
    },
    goDetail(row) {
      const params = [
        'staffId=' + encodeURIComponent(row.staffId),
        'workNum=' + encodeURIComponent(row.workNum || ''),
        'groupNum=' + encodeURIComponent(row.groupNum || ''),
        'periodType=' + encodeURIComponent(this.periodType),
        'periodValue=' + encodeURIComponent(this.periodType === 'day' ? this.dayValue : this.monthValue),
      ]
      if (this.bedNumber !== '' && this.bedNumber != null) params.push('bedNumber=' + encodeURIComponent(String(this.bedNumber)))
      if (this.variantNumber && this.variantNumber.trim()) params.push('variantNumber=' + encodeURIComponent(this.variantNumber.trim()))
      uni.navigateTo({ url: '/pages/staffCompletionDetail/index?' + params.join('&') })
    },
  },
}
</script>

<style>
.filter-panel {
  padding: 28rpx;
}

.panel-head {
  margin-bottom: 20rpx;
}

.period-row {
  display: flex;
  gap: 12rpx;
  margin-bottom: 18rpx;
}

.period-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 60rpx;
  padding: 0 22rpx;
  border-radius: 999rpx;
  background: #f2f5f9;
  color: var(--app-text-2);
  font-size: 24rpx;
  font-weight: 600;
}

.period-chip-active {
  background: var(--app-primary-soft);
  color: var(--app-primary);
}

.filter-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16rpx;
}

.field-card {
  padding: 20rpx;
  border-radius: 20rpx;
  background: var(--app-surface-soft);
}

.field-label {
  display: block;
  margin-bottom: 10rpx;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.picker-box {
  min-height: 88rpx;
  padding: 0 24rpx;
  border-radius: 18rpx;
  background: #ffffff;
  display: flex;
  align-items: center;
}

.picker-value {
  font-size: 27rpx;
  color: #a4acb9;
}

.picker-value-filled {
  color: var(--app-text);
  font-weight: 600;
}

.filter-actions {
  display: flex;
  gap: 16rpx;
  margin-top: 20rpx;
}

.filter-btn {
  flex: 1;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14rpx;
}

.sum-card {
  padding: 24rpx 22rpx;
}

.sum-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.sum-value {
  display: block;
  margin-top: 12rpx;
  font-size: 34rpx;
  font-weight: 700;
  color: var(--app-primary);
}

.list-summary {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8rpx 4rpx 0;
}

.summary-main {
  font-size: 27rpx;
  font-weight: 600;
  color: var(--app-text);
}

.summary-sub {
  font-size: 24rpx;
  color: var(--app-text-3);
}

.row-list {
  display: flex;
  flex-direction: column;
  gap: 18rpx;
}

.row-card {
  padding: 24rpx 26rpx;
}

.row-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16rpx;
}

.row-main {
  display: flex;
  flex-direction: column;
  gap: 10rpx;
}

.row-title {
  display: block;
  font-size: 31rpx;
  font-weight: 700;
  color: var(--app-text);
}

.row-sub {
  display: block;
  font-size: 24rpx;
  color: var(--app-text-3);
}

.detail-entry {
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

.row-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 18rpx;
}

.meta-pill {
  display: inline-flex;
  align-items: center;
  gap: 10rpx;
  min-height: 54rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  background: #f7f9fc;
}

.meta-key {
  font-size: 22rpx;
  color: var(--app-text-3);
}

.meta-value {
  font-size: 24rpx;
  font-weight: 600;
  color: var(--app-text);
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
