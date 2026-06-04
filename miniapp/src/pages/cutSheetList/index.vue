<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">裁单列表</text>
        <text class="app-subtitle">按状态和条件筛选裁单，快速进入详情、修改与删除操作。</text>
      </view>

      <view class="app-panel app-panel-soft filter-panel">
        <view class="filter-section">
          <text class="app-section-title">状态筛选</text>
          <view class="state-chip-row">
            <view
              v-for="(item, index) in stateOptions"
              :key="item.label"
              :class="['state-chip', stateIndex === index ? 'state-chip-active' : '']"
              @tap="setState(index)"
            >
              {{ item.label }}
            </view>
          </view>
        </view>

        <view class="app-divider"></view>

        <view class="filter-section">
          <text class="app-section-title">条件查询</text>
          <text class="app-section-desc">支持按款号、床号、布号和日期区间组合筛选。</text>

          <view class="search-grid">
            <input class="app-input" v-model="searchForm.variantNumber" placeholder="款号" maxlength="7" />
            <input class="app-input" type="number" v-model.number="searchForm.bedNumber" placeholder="床号" maxlength="4" />
            <input class="app-input" v-model="searchForm.clothNumber" placeholder="布号" maxlength="7" />
          </view>

          <view class="date-grid">
            <picker mode="date" :value="searchForm.dateFrom" fields="day" @change="onDateFromChange">
              <view class="picker-box">
                <text class="picker-label">开始日期</text>
                <text :class="['picker-value', searchForm.dateFrom ? 'picker-value-filled' : '']">
                  {{ searchForm.dateFrom || '选择日期' }}
                </text>
              </view>
            </picker>
            <picker mode="date" :value="searchForm.dateTo" fields="day" @change="onDateToChange">
              <view class="picker-box">
                <text class="picker-label">结束日期</text>
                <text :class="['picker-value', searchForm.dateTo ? 'picker-value-filled' : '']">
                  {{ searchForm.dateTo || '选择日期' }}
                </text>
              </view>
            </picker>
          </view>

          <view class="search-actions">
            <button class="app-btn-primary search-btn" @tap="onSearch">搜索裁单</button>
            <button class="app-btn-secondary clear-btn" @tap="onClearSearch">清空条件</button>
          </view>
        </view>
      </view>

      <view v-if="list.length" class="list-summary">
        <text class="summary-main">当前共 {{ total }} 张裁单</text>
        <text class="summary-sub">已加载 {{ list.length }} 张</text>
      </view>

      <view class="sheet-list" v-if="list.length">
        <view class="app-card sheet-card" v-for="item in list" :key="item.id">
          <view class="sheet-main" @tap="goDetail(item.id)">
            <view class="sheet-top">
              <view class="sheet-title-wrap">
                <text class="sheet-customer">{{ item.customer }}</text>
                <text class="sheet-code">款号 {{ item.variantNumber }}</text>
              </view>
              <text :class="['status-badge', 'status-badge-' + item.state]">{{ stateText(item.state) }}</text>
            </view>

            <view class="meta-row">
              <view class="meta-pill">
                <text class="meta-key">床号</text>
                <text class="meta-value">{{ item.bedNumber }}</text>
              </view>
              <view class="meta-pill">
                <text class="meta-key">布号</text>
                <text class="meta-value">{{ item.clothNumber || '-' }}</text>
              </view>
              <view class="meta-pill">
                <text class="meta-key">总件数</text>
                <text class="meta-value">{{ totalPieces(item) }}件</text>
              </view>
            </view>

            <view class="sheet-foot">
              <text class="sheet-time">{{ cutTimeStr(item.cutTime) || '暂无时间' }}</text>
              <text class="sheet-entry">点击查看明细</text>
            </view>
          </view>

          <view class="app-divider"></view>

          <view class="sheet-actions">
            <view class="action-chip action-chip-primary" @tap.stop="goDetail(item.id)">详情</view>
            <view
              v-if="item.state === 0"
              class="action-chip"
              @tap.stop="goEdit(item.id)"
            >修改</view>
            <view
              v-if="item.state === 0 || isAdmin"
              class="action-chip action-chip-danger"
              @tap.stop="doDelete(item)"
            >删除</view>
          </view>
        </view>
      </view>

      <view v-else-if="!loading" class="app-panel empty-panel">
        <text class="empty-title">暂无裁单</text>
        <text class="empty-desc">当前筛选条件下还没有结果，可以切换状态或清空查询条件再试一次。</text>
      </view>

      <view v-if="hasMore && list.length" class="load-more-wrap">
        <button class="app-btn-secondary load-more-btn" @tap="loadMore">加载更多</button>
      </view>
    </view>
  </view>
</template>

<script>
import { getErrorMessage, request } from '@/utils/request.js'

export default {
  data() {
    return {
      list: [],
      loading: false,
      page: 1,
      size: 20,
      total: 0,
      state: null,
      stateOptions: [
        { label: '全部', value: null },
        { label: '未分配', value: 0 },
        { label: '已分配完', value: 2 },
        { label: '已完成', value: 3 },
      ],
      stateIndex: 0,
      searchForm: {
        variantNumber: '',
        clothNumber: '',
        bedNumber: '',
        dateFrom: '',
        dateTo: '',
      },
      isAdmin: false,
    }
  },
  computed: {
    hasMore() {
      return this.list.length < this.total
    },
  },
  onLoad() {
    const user = uni.getStorageSync('user') || {}
    this.isAdmin = user.role === 'ADMIN'
    this.loadList()
  },
  onPullDownRefresh() {
    this.page = 1
    this.list = []
    this.loadList().finally(() => uni.stopPullDownRefresh())
  },
  methods: {
    totalPieces(item) {
      if (!item) return 0
      return item.actualTotal != null ? item.actualTotal : (item.requestedTotal != null ? item.requestedTotal : 0)
    },
    stateText(s) {
      if (s === 0) return '未分配'
      if (s === 1) return '已分配完'
      if (s === 2) return '已分配完'
      if (s === 3) return '已完成'
      return '未知'
    },
    cutTimeStr(t) {
      if (!t) return ''
      const s = typeof t === 'string' ? t : String(t)
      return s.replace('T', ' ').substring(0, 16)
    },
    setState(index) {
      this.stateIndex = index
      this.state = this.stateOptions[index].value
      this.page = 1
      this.list = []
      this.loadList()
    },
    onDateFromChange(e) {
      this.searchForm.dateFrom = e.detail.value
    },
    onDateToChange(e) {
      this.searchForm.dateTo = e.detail.value
    },
    onSearch() {
      this.page = 1
      this.list = []
      this.loadList()
    },
    onClearSearch() {
      this.searchForm = { variantNumber: '', clothNumber: '', bedNumber: '', dateFrom: '', dateTo: '' }
      this.page = 1
      this.list = []
      this.loadList()
    },
    async loadList() {
      if (this.loading) return
      this.loading = true
      try {
        let url = '/api/cut-sheets?page=' + this.page + '&size=' + this.size
        if (this.state != null) url += '&state=' + this.state
        if (this.searchForm.variantNumber) url += '&variantNumber=' + encodeURIComponent(this.searchForm.variantNumber)
        if (this.searchForm.clothNumber) url += '&clothNumber=' + encodeURIComponent(this.searchForm.clothNumber)
        if (this.searchForm.bedNumber != null && this.searchForm.bedNumber !== '') url += '&bedNumber=' + this.searchForm.bedNumber
        if (this.searchForm.dateFrom) url += '&dateFrom=' + this.searchForm.dateFrom
        if (this.searchForm.dateTo) url += '&dateTo=' + this.searchForm.dateTo
        const res = await request({ url, method: 'GET' })
        if (res.code === 200 && res.data) {
          const records = res.data.records || []
          this.total = res.data.total || 0
          this.list = this.page === 1 ? records : this.list.concat(records)
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载失败'), icon: 'none' })
      } finally {
        this.loading = false
      }
    },
    loadMore() {
      if (!this.hasMore || this.loading) return
      this.page++
      this.loadList()
    },
    goDetail(id) {
      uni.navigateTo({ url: '/pages/cutSheetResult/index?id=' + id })
    },
    goEdit(id) {
      uni.navigateTo({ url: '/pages/cutSheetEdit/index?id=' + id })
    },
    doDelete(item) {
      const isAdmin = this.isAdmin
      uni.showModal({
        title: '确认删除',
        content: '确定删除裁单「' + item.customer + ' - ' + item.variantNumber + '」？' + (item.state !== 0 && isAdmin ? '（管理员强制删除）' : ''),
        success: async (res) => {
          if (!res.confirm) return
          try {
            const r = await request({ url: '/api/cut-sheets/' + item.id, method: 'DELETE' })
            if (r.code === 200) {
              uni.showToast({ title: '已删除' })
              this.page = 1
              this.list = []
              this.loadList()
            } else {
              uni.showToast({ title: r.message || '删除失败', icon: 'none' })
            }
          } catch (e) {
            uni.showToast({ title: getErrorMessage(e, '删除失败'), icon: 'none' })
          }
        },
      })
    },
  },
}
</script>

<style>
.filter-panel {
  padding: 24rpx;
}

.filter-section + .filter-section {
  padding-top: 20rpx;
}

.state-chip-row {
  display: flex;
  flex-wrap: wrap;
  gap: 14rpx;
  margin-top: 16rpx;
}

.state-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 54rpx;
  padding: 0 22rpx;
  border-radius: 999rpx;
  background: #f2f5f9;
  color: var(--app-text-2);
  font-size: 24rpx;
  font-weight: 600;
}

.state-chip-active {
  background: var(--app-primary-soft);
  color: var(--app-primary);
  box-shadow: inset 0 0 0 2rpx rgba(22, 119, 255, 0.12);
}

.search-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16rpx;
  margin-top: 20rpx;
}

.date-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16rpx;
  margin-top: 16rpx;
}

.picker-box {
  min-height: 80rpx;
  padding: 14rpx 22rpx;
  border-radius: var(--app-radius-md);
  background: var(--app-surface-soft);
  border: 1rpx solid transparent;
}

.picker-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.picker-value {
  display: block;
  margin-top: 8rpx;
  font-size: 28rpx;
  color: #a4acb9;
}

.picker-value-filled {
  color: var(--app-text);
}

.search-actions {
  display: flex;
  gap: 16rpx;
  margin-top: 24rpx;
}

.search-btn,
.clear-btn,
.load-more-btn {
  flex: 1;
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

.sheet-list {
  display: flex;
  flex-direction: column;
  gap: 20rpx;
}

.sheet-card {
  padding: 26rpx 28rpx;
}

.sheet-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16rpx;
}

.sheet-title-wrap {
  display: flex;
  flex-direction: column;
  gap: 10rpx;
  min-width: 0;
}

.sheet-customer {
  display: block;
  font-size: 34rpx;
  line-height: 1.3;
  font-weight: 700;
  color: var(--app-text);
}

.sheet-code {
  display: block;
  font-size: 24rpx;
  color: var(--app-text-3);
}

.status-badge {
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

.status-badge-0 {
  background: #eef2f7;
  color: #6b7785;
}

.status-badge-1,
.status-badge-2 {
  background: #e8f1ff;
  color: var(--app-primary);
}

.status-badge-3 {
  background: #edf9e8;
  color: #389e0d;
}

.meta-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 22rpx;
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

.sheet-foot {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16rpx;
  margin-top: 22rpx;
}

.sheet-time {
  font-size: 24rpx;
  color: var(--app-text-3);
}

.sheet-entry {
  font-size: 24rpx;
  color: var(--app-primary);
  font-weight: 600;
}

.sheet-actions {
  display: flex;
  gap: 16rpx;
  padding-top: 20rpx;
  flex-wrap: wrap;
}

.action-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 112rpx;
  min-height: 60rpx;
  padding: 0 24rpx;
  border-radius: 999rpx;
  background: #f3f6fa;
  color: var(--app-text-2);
  font-size: 24rpx;
  font-weight: 600;
}

.action-chip-primary {
  background: var(--app-primary-soft);
  color: var(--app-primary);
}

.action-chip-danger {
  background: #fff2f0;
  color: var(--app-danger);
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

.load-more-wrap {
  padding-bottom: 8rpx;
}
</style>
