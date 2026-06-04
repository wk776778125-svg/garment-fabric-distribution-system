<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">我的任务</text>
        <text class="app-subtitle">查看分配给自己的床货任务，按时间和状态筛选，并更新执行进度。</text>
      </view>

      <template v-if="userId">
        <view class="app-panel app-panel-soft summary-panel">
          <view class="summary-grid">
            <view class="summary-box">
              <text class="summary-label">当前筛选总件数</text>
              <text class="summary-value">{{ filteredTotalPieces }} 件</text>
            </view>
            <view class="summary-box">
              <text class="summary-label">全部任务总件数</text>
              <text class="summary-value">{{ totalPieces }} 件</text>
            </view>
          </view>
        </view>

        <view class="app-panel filter-panel">
          <view class="filter-section">
            <text class="app-section-title">时间范围</text>
            <view class="chip-row">
              <view :class="['filter-chip', periodType === 'all' ? 'filter-chip-active' : '']" @tap="setPeriodType('all')">全部</view>
              <view :class="['filter-chip', periodType === 'day' ? 'filter-chip-active' : '']" @tap="setPeriodType('day')">按日</view>
              <view :class="['filter-chip', periodType === 'month' ? 'filter-chip-active' : '']" @tap="setPeriodType('month')">按月</view>
            </view>
          </view>

          <view class="filter-row" v-if="periodType === 'day'">
            <text class="filter-label">日期</text>
            <picker mode="date" :value="dayValue" fields="day" @change="onDayChange">
              <view class="picker-box">
                <text class="picker-value picker-value-filled">{{ dayValue }}</text>
                <text class="picker-hint">点击切换</text>
              </view>
            </picker>
          </view>

          <view class="filter-row" v-if="periodType === 'month'">
            <text class="filter-label">月份</text>
            <picker mode="date" fields="month" :value="monthValue + '-01'" @change="onMonthChange">
              <view class="picker-box">
                <text class="picker-value picker-value-filled">{{ monthValue }}</text>
                <text class="picker-hint">点击切换</text>
              </view>
            </picker>
          </view>

          <view class="app-divider"></view>

          <view class="filter-section">
            <text class="app-section-title">完成状态</text>
            <view class="chip-row">
              <view
                v-for="(opt, i) in statusOptions"
                :key="opt.value"
                :class="['filter-chip', statusIndex === i ? 'filter-chip-active' : '']"
                @tap="setStatusFilter(i)"
              >
                {{ opt.label }}
              </view>
            </view>
          </view>
        </view>

        <view class="task-list" v-if="filteredTasks.length">
          <view class="app-card task-card" v-for="task in filteredTasks" :key="task.id">
            <view class="task-top" @tap="toggleTask(task.id)">
              <view class="task-title-wrap">
                <text class="task-title">款号 {{ task.variantNumber }} · 床号 {{ task.bedNumber }}</text>
                <text class="task-subtitle">布号 {{ task.clothNumber || '-' }}</text>
              </view>
              <text :class="['task-status', 'task-status-' + task.status]">{{ statusText(task.status) }}</text>
            </view>

            <view class="task-meta">
              <view class="meta-pill">
                <text class="meta-key">本床分配</text>
                <text class="meta-value">{{ task.account }}件</text>
              </view>
              <view class="meta-pill">
                <text class="meta-key">裁片日期</text>
                <text class="meta-value">{{ formatCutTime(task.cutTime) }}</text>
              </view>
            </view>

            <view class="task-entry" @tap="toggleTask(task.id)">
              <text class="task-entry-text">{{ expandedId === task.id ? '收起明细' : '查看明细与更新状态' }}</text>
            </view>

            <view class="app-divider" v-if="expandedId === task.id"></view>

            <view class="task-detail" v-if="expandedId === task.id">
              <view class="detail-head">
                <text class="detail-title">扎货明细</text>
                <text class="detail-desc">格式：扎号-尺码-件数</text>
              </view>

              <view class="detail-list">
                <view class="detail-item" v-for="(it, i) in task.items" :key="i">
                  <text class="detail-code">{{ it.bundleNo }}-{{ it.size }}-{{ it.pieces }}</text>
                  <text class="detail-co" v-if="it.coStaffNames && it.coStaffNames.length">与 {{ formatCoStaffText(it.coStaffNames) }} 同扎</text>
                </view>
              </view>

              <view class="status-switch">
                <button class="status-btn" :class="{ 'status-btn-active': task.status === 0 }" @tap.stop="setStatus(task, 0)">未完成</button>
                <button class="status-btn" :class="{ 'status-btn-active': task.status === 1 }" @tap.stop="setStatus(task, 1)">进行中</button>
                <button class="status-btn" :class="{ 'status-btn-active': task.status === 2 }" @tap.stop="setStatus(task, 2)">已完成</button>
              </view>
            </view>
          </view>
        </view>

        <view v-else-if="!loading" class="app-panel empty-panel">
          <text class="empty-title">暂无分配任务</text>
          <text class="empty-desc">当前筛选条件下没有任务，可以切换日期或完成状态再看一眼。</text>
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
      // 普通员工只能查看自己的任务。userId 来自登录后保存的用户信息，
      // 后端仍会根据 token 校验，避免前端改 userId 查看别人任务。
      userId: '',
      tasks: [],
      totalPieces: 0,
      loading: false,
      expandedId: '',
      periodType: 'all',
      dayValue: '',
      monthValue: '',
      statusIndex: 0,
      statusOptions: [
        { label: '未完成', value: 0 },
        { label: '进行中', value: 1 },
        { label: '已完成', value: 2 },
        { label: '全部状态', value: -1 },
      ],
    }
  },
  computed: {
    selectedStatus() {
      const opt = this.statusOptions[this.statusIndex]
      return opt ? opt.value : 0
    },
    filteredTasks() {
      // 本页筛选全部在前端完成：后端返回当前员工的任务列表，
      // 页面再按状态、裁片日期的日/月范围进行过滤。
      return this.tasks.filter((task) => {
        const status = task.status != null ? Number(task.status) : 0
        if (this.selectedStatus !== -1 && status !== this.selectedStatus) return false
        if (this.periodType === 'all') return true
        const cutDay = this.extractDay(task.cutTime)
        if (!cutDay) return false
        if (this.periodType === 'day') return cutDay === this.dayValue
        if (this.periodType === 'month') return cutDay.slice(0, 7) === this.monthValue
        return true
      })
    },
    filteredTotalPieces() {
      return this.filteredTasks.reduce((sum, t) => sum + Number(t.account || 0), 0)
    },
  },
  onLoad() {
    // 默认准备今天和本月的筛选值；页面默认显示“未完成”任务，
    // 员工进入页面时优先看到自己需要处理的工作。
    const now = new Date()
    const yyyy = now.getFullYear()
    const mm = String(now.getMonth() + 1).padStart(2, '0')
    const dd = String(now.getDate()).padStart(2, '0')
    this.dayValue = `${yyyy}-${mm}-${dd}`
    this.monthValue = `${yyyy}-${mm}`
    const user = uni.getStorageSync('user') || {}
    this.userId = user.userId || user.id || ''
    if (this.userId) this.loadTasks()
    else uni.reLaunch({ url: '/pages/login/index' })
  },
  onPullDownRefresh() {
    if (this.userId) this.loadTasks().finally(() => uni.stopPullDownRefresh())
    else uni.stopPullDownRefresh()
  },
  methods: {
    formatCoStaffText(list) {
      // 后端返回的是共同分配员工的工号，这里统一补“工号”前缀。
      // 不展示登录账号，避免现场员工把账号名和工号混在一起。
      return (list || [])
        .map((n) => String(n || '').trim())
        .filter((n) => !!n)
        .map((n) => (n.startsWith('工号') ? n : `工号${n}`))
        .join('、')
    },
    extractDay(cutTime) {
      // 后端时间可能是 “2026-05-12T...” 或 “2026-05-12 ...”，
      // 页面筛选只需要日期部分，因此统一截取前 10 位。
      if (!cutTime) return ''
      const s = String(cutTime).replace('T', ' ')
      return s.slice(0, 10)
    },
    formatCutTime(cutTime) {
      const day = this.extractDay(cutTime)
      return day || '-'
    },
    statusText(s) {
      if (s === 0) return '未完成'
      if (s === 1) return '进行中'
      if (s === 2) return '已完成'
      return '未知'
    },
    setPeriodType(type) {
      this.periodType = type
      this.expandedId = ''
    },
    onDayChange(e) {
      this.dayValue = e.detail.value
      this.expandedId = ''
    },
    onMonthChange(e) {
      this.monthValue = (e.detail.value || '').slice(0, 7)
      this.expandedId = ''
    },
    setStatusFilter(i) {
      this.statusIndex = Number(i) || 0
      this.expandedId = ''
    },
    toggleTask(id) {
      this.expandedId = this.expandedId === id ? '' : id
    },
    async loadTasks() {
      if (!this.userId) return
      this.loading = true
      try {
        // my-tasks 返回当前员工按“每床货”聚合后的任务。
        // task.items 里才是具体扎号-尺码-件数，展开卡片时再展示。
        const res = await request({ url: '/api/staff/my-tasks?userId=' + encodeURIComponent(this.userId), method: 'GET' })
        if (res.code === 200) {
          this.tasks = res.data || []
          this.totalPieces = Number(res.totalPieces || 0)
          if (this.expandedId && !this.tasks.find((t) => t.id === this.expandedId)) this.expandedId = ''
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载失败'), icon: 'none' })
      } finally {
        this.loading = false
      }
    },
    async setStatus(task, status) {
      try {
        // 员工只修改自己这床任务的完成状态。
        // 当同一裁单下所有员工任务都完成后，后端会同步推进裁单状态为“已完成”。
        const res = await request({
          url: '/api/staff/tasks/' + task.id,
          method: 'PUT',
          data: { status },
        })
        if (res.code === 200) {
          task.status = status
          uni.showToast({ title: '已更新' })
          this.loadTasks()
        } else {
          uni.showToast({ title: res.message || '更新失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '更新失败'), icon: 'none' })
      }
    },
  },
}
</script>

<style>
.summary-panel,
.filter-panel {
  padding: 28rpx;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16rpx;
}

.summary-box {
  padding: 22rpx;
  border-radius: 22rpx;
  background: rgba(255, 255, 255, 0.92);
}

.summary-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.summary-value {
  display: block;
  margin-top: 10rpx;
  font-size: 34rpx;
  font-weight: 700;
  color: var(--app-primary);
}

.filter-section {
  padding-bottom: 22rpx;
}

.chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 14rpx;
  margin-top: 18rpx;
}

.filter-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 60rpx;
  padding: 0 24rpx;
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

.filter-row {
  display: flex;
  align-items: center;
  gap: 18rpx;
  padding: 20rpx 0 22rpx;
}

.filter-label {
  width: 88rpx;
  flex-shrink: 0;
  font-size: 24rpx;
  color: var(--app-text-3);
}

.picker-box {
  flex: 1;
  min-height: 84rpx;
  padding: 14rpx 20rpx;
  border-radius: 18rpx;
  background: var(--app-surface-soft);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12rpx;
}

.picker-value {
  font-size: 27rpx;
  color: #a4acb9;
}

.picker-value-filled {
  color: var(--app-text);
  font-weight: 600;
}

.picker-hint {
  font-size: 22rpx;
  color: var(--app-text-3);
}

.task-list {
  display: flex;
  flex-direction: column;
  gap: 20rpx;
}

.task-card {
  padding: 26rpx 28rpx;
}

.task-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16rpx;
}

.task-title-wrap {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 10rpx;
}

.task-title {
  display: block;
  font-size: 31rpx;
  line-height: 1.35;
  font-weight: 700;
  color: var(--app-text);
}

.task-subtitle {
  display: block;
  font-size: 24rpx;
  color: var(--app-text-3);
}

.task-status {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 52rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  font-size: 23rpx;
  font-weight: 700;
  white-space: nowrap;
}

.task-status-0 {
  background: #fff7e6;
  color: #d46b08;
}

.task-status-1 {
  background: #e8f1ff;
  color: var(--app-primary);
}

.task-status-2 {
  background: #edf9e8;
  color: #389e0d;
}

.task-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 20rpx;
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

.task-entry {
  margin-top: 18rpx;
  padding-bottom: 2rpx;
}

.task-entry-text {
  font-size: 24rpx;
  font-weight: 600;
  color: var(--app-primary);
}

.task-detail {
  padding-top: 20rpx;
}

.detail-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12rpx;
  margin-bottom: 14rpx;
}

.detail-title {
  font-size: 27rpx;
  font-weight: 700;
  color: var(--app-text);
}

.detail-desc {
  font-size: 22rpx;
  color: var(--app-text-3);
}

.detail-list {
  display: flex;
  flex-direction: column;
  gap: 12rpx;
}

.detail-item {
  padding: 16rpx 18rpx;
  border-radius: 18rpx;
  background: var(--app-surface-soft);
}

.detail-code {
  display: block;
  font-size: 28rpx;
  font-weight: 600;
  color: var(--app-text);
}

.detail-co {
  display: block;
  margin-top: 8rpx;
  font-size: 23rpx;
  color: var(--app-text-3);
}

.status-switch {
  display: flex;
  gap: 14rpx;
  margin-top: 18rpx;
}

.status-btn {
  flex: 1;
  height: 76rpx;
  line-height: 76rpx;
  border-radius: 18rpx;
  background: #f3f6fa;
  color: var(--app-text-2);
  font-size: 26rpx;
  font-weight: 600;
}

.status-btn-active {
  background: linear-gradient(135deg, var(--app-primary) 0%, var(--app-primary-strong) 100%);
  color: #ffffff;
  box-shadow: 0 10rpx 24rpx rgba(22, 119, 255, 0.2);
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
