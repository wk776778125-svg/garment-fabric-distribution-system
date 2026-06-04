<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">员工管理</text>
        <text class="app-subtitle">维护员工工号、分组、能力系数和初始登录信息，支持按分组与工号快速筛选。</text>
      </view>

      <view class="app-panel app-panel-soft top-panel">
        <view class="top-panel-row">
          <view class="summary-chip">
            <text class="summary-label">当前员工数</text>
            <text class="summary-value">{{ total }}</text>
          </view>
          <button class="app-btn-primary add-btn" @tap="showAdd">添加员工</button>
        </view>
      </view>

      <view class="app-panel filter-panel">
        <view class="panel-head">
          <view>
            <text class="app-section-title">筛选条件</text>
            <text class="app-section-desc">先选分组，再按工号搜索，适合员工数量较多时快速定位。</text>
          </view>
        </view>

        <view class="filter-grid">
          <picker :range="groupOptions" range-key="label" :value="groupIndex" @change="onGroupChange">
            <view class="picker-box">
              <text class="picker-value picker-value-filled">{{ currentGroupLabel }}</text>
            </view>
          </picker>

          <input
            class="app-input"
            v-model="workNumKeyword"
            placeholder="按工号搜索"
            confirm-type="search"
            @confirm="onSearch"
          />
        </view>

        <view class="filter-actions">
          <button class="app-btn-primary filter-btn" @tap="onSearch">搜索员工</button>
          <button class="app-btn-secondary filter-btn" @tap="onClearSearch">清空条件</button>
        </view>
      </view>

      <view class="list-summary" v-if="list.length">
        <text class="summary-main">当前加载 {{ list.length }} 名员工</text>
        <text class="summary-sub">工号、分组和系数都可直接查看</text>
      </view>

      <view class="staff-list" v-if="list.length">
        <view class="app-card staff-card" v-for="item in list" :key="item.id">
          <view class="staff-head">
            <view class="staff-main">
              <view class="staff-title-row">
                <text class="staff-name">{{ item.username }}</text>
                <text class="staff-worknum">工号 {{ item.workNum }}</text>
              </view>
              <text class="staff-desc">能力系数 {{ item.capacityFactor }}</text>
            </view>
            <view class="group-badge">组 {{ item.groupNum || '-' }}</view>
          </view>

          <view class="app-divider"></view>

          <view class="staff-actions">
            <view class="action-chip action-chip-primary" @tap="showEdit(item)">修改</view>
            <view class="action-chip action-chip-danger" @tap="doDelete(item)">删除</view>
          </view>
        </view>
      </view>

      <view v-else-if="!loading" class="app-panel empty-panel">
        <text class="empty-title">暂无员工</text>
        <text class="empty-desc">当前筛选条件下没有员工记录，可以清空条件或直接添加员工。</text>
      </view>

      <view v-if="hasMore && list.length" class="load-more-wrap">
        <button class="app-btn-secondary load-more-btn" @tap="loadMore">加载更多</button>
      </view>

      <view class="modal-wrap" v-if="modalVisible">
        <view class="modal-mask" @tap="closeModal"></view>
        <view class="modal-sheet">
          <text class="modal-title">{{ editing ? '修改员工' : '添加员工' }}</text>
          <view class="modal-form">
            <view class="modal-item">
              <text class="modal-label">用户名</text>
              <input class="app-input" v-model="form.username" placeholder="登录账号" :disabled="editing" />
            </view>
            <view class="modal-item">
              <text class="modal-label">工号</text>
              <input class="app-input" v-model="form.workNum" placeholder="工号" />
            </view>
            <view class="modal-item">
              <text class="modal-label">分组</text>
              <input class="app-input" v-model="form.groupNum" placeholder="分组" />
            </view>
            <view class="modal-item">
              <text class="modal-label">能力系数</text>
              <input class="app-input" type="digit" v-model="form.capacityFactor" placeholder="1.0" />
            </view>
            <view class="modal-item" v-if="!editing">
              <text class="modal-label">初始密码</text>
              <input class="app-input" type="text" password v-model="form.password" placeholder="不填默认123456" />
            </view>
            <view class="modal-item" v-else>
              <text class="modal-label">新密码</text>
              <input class="app-input" type="text" password v-model="form.password" placeholder="不改请留空" />
            </view>
          </view>
          <view class="modal-actions">
            <button class="app-btn-secondary modal-btn" @tap="closeModal">取消</button>
            <button class="app-btn-primary modal-btn" @tap="submit">{{ editing ? '保存修改' : '确认添加' }}</button>
          </view>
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
      list: [],
      loading: false,
      page: 1,
      size: 20,
      total: 0,
      groupOptions: [{ label: '全部分组', value: '' }],
      groupIndex: 0,
      workNumKeyword: '',
      modalVisible: false,
      editing: false,
      form: {
        id: '',
        username: '',
        workNum: '',
        groupNum: '',
        capacityFactor: '1',
        password: '',
      },
    }
  },
  computed: {
    hasMore() {
      return this.list.length < this.total
    },
    currentGroupLabel() {
      const item = this.groupOptions[this.groupIndex]
      return item ? item.label : '全部分组'
    },
  },
  onLoad() {
    this.loadGroupOptions()
    this.loadList()
  },
  onPullDownRefresh() {
    this.page = 1
    this.list = []
    this.loadList().finally(() => uni.stopPullDownRefresh())
  },
  methods: {
    async loadGroupOptions() {
      try {
        const res = await request({ url: '/api/staff?page=1&size=1000', method: 'GET' })
        if (res.code !== 200 || !res.data) return
        const records = res.data.records || []
        const groups = Array.from(new Set(records
          .map((r) => (r.groupNum != null ? String(r.groupNum).trim() : ''))
          .filter((v) => v)))
        groups.sort((a, b) => a.localeCompare(b, 'zh-Hans-CN', { numeric: true }))
        this.groupOptions = [{ label: '全部分组', value: '' }]
          .concat(groups.map((g) => ({ label: '分组 ' + g, value: g })))
        if (this.groupIndex >= this.groupOptions.length) this.groupIndex = 0
      } catch (e) {
        // ignore
      }
    },
    onGroupChange(e) {
      this.groupIndex = Number(e.detail.value) || 0
      this.page = 1
      this.list = []
      this.loadList()
    },
    onSearch() {
      this.page = 1
      this.list = []
      this.loadList()
    },
    onClearSearch() {
      this.workNumKeyword = ''
      this.groupIndex = 0
      this.page = 1
      this.list = []
      this.loadList()
    },
    showAdd() {
      this.editing = false
      this.form = { id: '', username: '', workNum: '', groupNum: '', capacityFactor: '1', password: '' }
      this.modalVisible = true
    },
    showEdit(item) {
      this.editing = true
      this.form = {
        id: item.id,
        username: item.username,
        workNum: item.workNum,
        groupNum: item.groupNum || '',
        capacityFactor: String(item.capacityFactor || 1),
        password: '',
      }
      this.modalVisible = true
    },
    closeModal() {
      this.modalVisible = false
    },
    async loadList() {
      if (this.loading) return
      this.loading = true
      try {
        let url = '/api/staff?page=' + this.page + '&size=' + this.size
        const group = this.groupOptions[this.groupIndex] ? this.groupOptions[this.groupIndex].value : ''
        if (group) url += '&groupNum=' + encodeURIComponent(group)
        if (this.workNumKeyword && this.workNumKeyword.trim()) {
          url += '&workNum=' + encodeURIComponent(this.workNumKeyword.trim())
        }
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
    async submit() {
      const { username, workNum, groupNum, capacityFactor, password } = this.form
      if (!username || !username.trim()) {
        uni.showToast({ title: '请输入用户名', icon: 'none' })
        return
      }
      if (!workNum || !workNum.trim()) {
        uni.showToast({ title: '请输入工号', icon: 'none' })
        return
      }
      try {
        if (this.editing) {
          const res = await request({
            url: '/api/staff/' + this.form.id,
            method: 'PUT',
            data: {
              workNum: workNum.trim(),
              groupNum: groupNum.trim() || null,
              capacityFactor: capacityFactor || 1,
              password: password && password.trim() ? password.trim() : null,
            },
          })
          if (res.code === 200) {
            uni.showToast({ title: '修改成功' })
            this.closeModal()
            this.loadGroupOptions()
            this.page = 1
            this.list = []
            this.loadList()
          } else {
            uni.showToast({ title: res.message || '修改失败', icon: 'none' })
          }
        } else {
          const res = await request({
            url: '/api/staff',
            method: 'POST',
            data: {
              username: username.trim(),
              workNum: workNum.trim(),
              groupNum: groupNum.trim() || null,
              capacityFactor: capacityFactor || 1,
              password: password && password.trim() ? password.trim() : null,
            },
          })
          if (res.code === 200) {
            uni.showToast({ title: '添加成功' })
            this.closeModal()
            this.loadGroupOptions()
            this.page = 1
            this.list = []
            this.loadList()
          } else {
            uni.showToast({ title: res.message || '添加失败', icon: 'none' })
          }
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '操作失败'), icon: 'none' })
      }
    },
    doDelete(item) {
      uni.showModal({
        title: '确认删除',
        content: '确定删除员工「' + item.username + '」？',
        success: async (res) => {
          if (!res.confirm) return
          try {
            const r = await request({ url: '/api/staff/' + item.id, method: 'DELETE' })
            if (r.code === 200) {
              uni.showToast({ title: '已删除' })
              this.loadGroupOptions()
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
.top-panel,
.filter-panel {
  padding: 28rpx;
}

.top-panel-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
}

.summary-chip {
  min-width: 220rpx;
  padding: 18rpx 22rpx;
  border-radius: 22rpx;
  background: rgba(255, 255, 255, 0.9);
}

.summary-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.summary-value {
  display: block;
  margin-top: 8rpx;
  font-size: 34rpx;
  font-weight: 700;
  color: var(--app-primary);
}

.add-btn {
  width: 280rpx;
}

.panel-head {
  margin-bottom: 20rpx;
}

.filter-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16rpx;
}

.picker-box {
  min-height: 88rpx;
  padding: 0 24rpx;
  border-radius: 18rpx;
  background: var(--app-surface-soft);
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

.filter-btn,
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

.staff-list {
  display: flex;
  flex-direction: column;
  gap: 18rpx;
}

.staff-card {
  padding: 22rpx 24rpx;
}

.staff-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
}

.staff-main {
  display: flex;
  flex-direction: column;
  gap: 8rpx;
  min-width: 0;
  flex: 1;
}

.staff-title-row {
  display: flex;
  align-items: baseline;
  gap: 14rpx;
  flex-wrap: wrap;
}

.staff-name {
  font-size: 32rpx;
  font-weight: 700;
  color: var(--app-text);
}

.staff-worknum {
  font-size: 24rpx;
  color: var(--app-text-3);
}

.staff-desc {
  display: block;
  font-size: 24rpx;
  color: var(--app-text-2);
}

.group-badge {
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

.staff-actions {
  display: flex;
  gap: 14rpx;
  padding-top: 16rpx;
  flex-wrap: wrap;
}

.action-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 112rpx;
  min-height: 58rpx;
  padding: 0 22rpx;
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

.modal-wrap {
  position: fixed;
  inset: 0;
  z-index: 100;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.modal-mask {
  position: absolute;
  inset: 0;
  background: rgba(15, 23, 42, 0.36);
}

.modal-sheet {
  position: relative;
  width: 100%;
  max-height: 78vh;
  padding: 34rpx 28rpx 30rpx;
  border-radius: 28rpx 28rpx 0 0;
  background: #ffffff;
  overflow-y: auto;
}

.modal-title {
  display: block;
  font-size: 34rpx;
  font-weight: 700;
  color: var(--app-text);
  margin-bottom: 24rpx;
}

.modal-form {
  display: flex;
  flex-direction: column;
  gap: 18rpx;
}

.modal-item {
  display: flex;
  flex-direction: column;
  gap: 10rpx;
}

.modal-label {
  font-size: 24rpx;
  color: var(--app-text-2);
}

.modal-actions {
  display: flex;
  gap: 16rpx;
  margin-top: 24rpx;
}

.modal-btn {
  flex: 1;
}
</style>
