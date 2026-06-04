<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">账号管理</text>
        <text class="app-subtitle">管理员维护员工管理员和裁货员工账号，支持按角色和用户名快速筛选。</text>
      </view>

      <view class="app-panel app-panel-soft top-panel">
        <view class="top-panel-row">
          <view class="summary-chip">
            <text class="summary-label">当前账号数</text>
            <text class="summary-value">{{ list.length }}</text>
          </view>
          <button class="app-btn-primary add-btn" @tap="showAdd">添加管理账号</button>
        </view>
      </view>

      <view class="app-panel filter-panel">
        <view class="panel-head">
          <view>
            <text class="app-section-title">筛选条件</text>
            <text class="app-section-desc">按角色和用户名过滤，方便在账号增多后快速定位目标账号。</text>
          </view>
        </view>

        <view class="filter-grid">
          <picker :range="roleOptions" range-key="label" :value="roleIndex" @change="onRoleChange">
            <view class="picker-box">
              <text class="picker-value picker-value-filled">{{ currentRoleLabel }}</text>
            </view>
          </picker>

          <input
            class="app-input"
            v-model="usernameKeyword"
            placeholder="按用户名搜索"
            confirm-type="search"
            @confirm="onSearch"
          />
        </view>

        <view class="filter-actions">
          <button class="app-btn-primary filter-btn" @tap="onSearch">搜索账号</button>
          <button class="app-btn-secondary filter-btn" @tap="onClear">清空条件</button>
        </view>
      </view>

      <view class="list-summary" v-if="list.length">
        <text class="summary-main">当前共 {{ list.length }} 个管理账号</text>
        <text class="summary-sub">角色和用户名可直接核对</text>
      </view>

      <view class="account-list" v-if="list.length">
        <view class="app-card account-card" v-for="item in list" :key="item.id">
          <view class="account-head">
            <view class="account-main">
              <text class="account-name">{{ item.username }}</text>
              <text class="account-desc">用于登录后台管理或裁货录单页面</text>
            </view>
            <text :class="['role-tag', item.role === 'MANAGER' ? 'role-manager' : 'role-cutter']">{{ roleText(item.role) }}</text>
          </view>

          <view class="app-divider"></view>

          <view class="account-actions">
            <view class="action-chip action-chip-primary" @tap="showEdit(item)">修改</view>
            <view class="action-chip action-chip-danger" @tap="doDelete(item)">删除</view>
          </view>
        </view>
      </view>

      <view v-else-if="!loading" class="app-panel empty-panel">
        <text class="empty-title">暂无管理账号</text>
        <text class="empty-desc">当前筛选条件下没有账号记录，可以清空条件或直接添加新账号。</text>
      </view>

      <view class="modal-wrap" v-if="modalVisible">
        <view class="modal-mask" @tap="closeModal"></view>
        <view class="modal-sheet">
          <text class="modal-title">{{ editing ? '修改管理账号' : '添加管理账号' }}</text>
          <view class="modal-form">
            <view class="modal-item">
              <text class="modal-label">用户名</text>
              <input class="app-input" v-model="form.username" placeholder="登录账号" />
            </view>
            <view class="modal-item">
              <text class="modal-label">账号类型</text>
              <picker :range="editableRoleOptions" range-key="label" :value="editRoleIndex" @change="onEditRoleChange">
                <view class="picker-box">
                  <text class="picker-value picker-value-filled">{{ editableRoleOptions[editRoleIndex].label }}</text>
                </view>
              </picker>
            </view>
            <view class="modal-item">
              <text class="modal-label">{{ editing ? '新密码' : '初始密码' }}</text>
              <input class="app-input" type="text" password v-model="form.password" :placeholder="editing ? '不改请留空' : '不填默认123456'" />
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
      loading: false,
      list: [],
      roleOptions: [
        { label: '全部角色', value: '' },
        { label: '员工管理员', value: 'MANAGER' },
        { label: '裁货员工', value: 'CUTTER' },
      ],
      roleIndex: 0,
      usernameKeyword: '',
      editableRoleOptions: [
        { label: '员工管理员', value: 'MANAGER' },
        { label: '裁货员工', value: 'CUTTER' },
      ],
      editRoleIndex: 0,
      modalVisible: false,
      editing: false,
      form: {
        id: '',
        username: '',
        password: '',
        role: 'MANAGER',
      },
    }
  },
  computed: {
    currentRoleLabel() {
      const item = this.roleOptions[this.roleIndex]
      return item ? item.label : '全部角色'
    },
  },
  onLoad() {
    this.loadList()
  },
  onPullDownRefresh() {
    this.loadList().finally(() => uni.stopPullDownRefresh())
  },
  methods: {
    roleText(role) {
      return role === 'MANAGER' ? '员工管理员' : '裁货员工'
    },
    onRoleChange(e) {
      this.roleIndex = Number(e.detail.value) || 0
      this.loadList()
    },
    onSearch() {
      this.loadList()
    },
    onClear() {
      this.roleIndex = 0
      this.usernameKeyword = ''
      this.loadList()
    },
    async loadList() {
      this.loading = true
      try {
        let url = '/api/staff/admin-accounts'
        const role = this.roleOptions[this.roleIndex] ? this.roleOptions[this.roleIndex].value : ''
        const username = this.usernameKeyword ? this.usernameKeyword.trim() : ''
        const query = []
        if (role) query.push('role=' + encodeURIComponent(role))
        if (username) query.push('username=' + encodeURIComponent(username))
        if (query.length) url += '?' + query.join('&')
        const res = await request({
          url,
          method: 'GET',
        })
        if (res.code === 200) {
          this.list = res.data || []
        } else {
          uni.showToast({ title: res.message || '加载失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载失败'), icon: 'none' })
      } finally {
        this.loading = false
      }
    },
    showAdd() {
      this.editing = false
      this.form = { id: '', username: '', password: '', role: 'MANAGER' }
      this.editRoleIndex = 0
      this.modalVisible = true
    },
    showEdit(item) {
      this.editing = true
      this.form = {
        id: item.id,
        username: item.username || '',
        password: '',
        role: item.role === 'CUTTER' ? 'CUTTER' : 'MANAGER',
      }
      this.editRoleIndex = this.form.role === 'CUTTER' ? 1 : 0
      this.modalVisible = true
    },
    closeModal() {
      this.modalVisible = false
    },
    onEditRoleChange(e) {
      this.editRoleIndex = Number(e.detail.value) || 0
      const option = this.editableRoleOptions[this.editRoleIndex]
      this.form.role = option ? option.value : 'MANAGER'
    },
    async submit() {
      const username = (this.form.username || '').trim()
      if (!username) {
        uni.showToast({ title: '请输入用户名', icon: 'none' })
        return
      }
      const roleOption = this.editableRoleOptions[this.editRoleIndex]
      const role = roleOption ? roleOption.value : 'MANAGER'
      try {
        if (this.editing) {
          const res = await request({
            url: '/api/staff/admin-accounts/' + this.form.id,
            method: 'PUT',
            data: {
              username,
              role,
              password: this.form.password && this.form.password.trim() ? this.form.password.trim() : null,
            },
          })
          if (res.code === 200) {
            uni.showToast({ title: '修改成功' })
            this.closeModal()
            this.loadList()
          } else {
            uni.showToast({ title: res.message || '修改失败', icon: 'none' })
          }
        } else {
          const res = await request({
            url: '/api/staff/admin-accounts',
            method: 'POST',
            data: {
              username,
              role,
              password: this.form.password && this.form.password.trim() ? this.form.password.trim() : null,
            },
          })
          if (res.code === 200) {
            uni.showToast({ title: '添加成功' })
            this.closeModal()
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
        content: '确定删除账号「' + item.username + '」？',
        success: async (res) => {
          if (!res.confirm) return
          try {
            const r = await request({
              url: '/api/staff/admin-accounts/' + item.id,
              method: 'DELETE',
            })
            if (r.code === 200) {
              uni.showToast({ title: '已删除' })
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
  width: 320rpx;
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

.filter-btn {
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

.account-list {
  display: flex;
  flex-direction: column;
  gap: 18rpx;
}

.account-card {
  padding: 24rpx 26rpx;
}

.account-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16rpx;
}

.account-main {
  display: flex;
  flex-direction: column;
  gap: 10rpx;
  min-width: 0;
}

.account-name {
  display: block;
  font-size: 32rpx;
  font-weight: 700;
  color: var(--app-text);
}

.account-desc {
  display: block;
  font-size: 24rpx;
  color: var(--app-text-3);
}

.role-tag {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 52rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  font-size: 23rpx;
  font-weight: 700;
}

.role-manager {
  background: var(--app-primary-soft);
  color: var(--app-primary);
}

.role-cutter {
  background: #edf9e8;
  color: #389e0d;
}

.account-actions {
  display: flex;
  gap: 14rpx;
  padding-top: 18rpx;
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
  max-height: 72vh;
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
