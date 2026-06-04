<template>
  <view class="app-page home-page">
    <view class="app-shell">
      <view class="app-panel app-panel-soft welcome-card">
        <view class="welcome-top">
          <view class="welcome-copy">
            <text class="role-badge" :class="'role-badge-' + roleClass">{{ roleText }}</text>
            <text class="welcome-title">你好，{{ displayName }}</text>
            <text class="welcome-desc">进入你的工作台，继续当前角色的日常操作。</text>
          </view>
          <view class="logout-btn" hover-class="logout-btn-hover" @tap="logout">退出</view>
        </view>

        <view class="meta-row">
          <view class="meta-chip">
            <text class="meta-label">当前账号</text>
            <text class="meta-value">{{ username }}</text>
          </view>
          <view class="meta-chip">
            <text class="meta-label">可用模块</text>
            <text class="meta-value">{{ menus.length }} 个</text>
          </view>
        </view>
      </view>

      <view class="section-head">
        <text class="app-section-title">功能模块</text>
        <text class="app-section-desc">优先展示当前角色最常使用的入口。</text>
      </view>

      <view class="menu-grid">
        <view
          class="menu-card app-card"
          v-for="item in menus"
          :key="item.key"
          @tap="handleClick(item)"
        >
          <view class="menu-icon" :class="'menu-icon-' + item.tone">{{ item.symbol }}</view>
          <view class="menu-body">
            <text class="menu-title">{{ item.title }}</text>
            <text class="menu-desc">{{ item.desc }}</text>
          </view>
          <text class="menu-arrow">></text>
        </view>
      </view>
    </view>
  </view>
</template>

<script>
export default {
  data() {
    return {
      role: 'WORKER',
      username: '',
      menus: [],
    }
  },
  computed: {
    roleText() {
      if (this.role === 'ADMIN') return '管理员'
      if (this.role === 'MANAGER') return '员工管理员'
      if (this.role === 'CUTTER') return '裁货员工'
      return '普通员工'
    },
    roleClass() {
      if (this.role === 'ADMIN') return 'admin'
      if (this.role === 'MANAGER') return 'manager'
      if (this.role === 'CUTTER') return 'cutter'
      return 'worker'
    },
    displayName() {
      return this.username || this.roleText
    },
  },
  onLoad() {
    const storedUser = uni.getStorageSync('user') || {}
    if (!storedUser.userId || !storedUser.token) {
      uni.reLaunch({ url: '/pages/login/index' })
      return
    }
    this.role = storedUser.role || 'WORKER'
    this.username = storedUser.username || ''
    this.initMenus()
  },
  methods: {
    initMenus() {
      const common = [
        {
          key: 'stat',
          title: '数据统计',
          desc: '查看趋势、完成量和汇总结果',
          symbol: '统',
          tone: 'stat',
        },
      ]
      if (this.role === 'ADMIN') {
        this.menus = [
          {
            key: 'cutSheetList',
            title: '裁单列表',
            desc: '统一查看床号、款号和状态',
            symbol: '裁',
            tone: 'sheet',
          },
          {
            key: 'cutSheetCreate',
            title: '录入裁单',
            desc: '按客户需求新建并生成裁单',
            symbol: '录',
            tone: 'create',
          },
          {
            key: 'distribute',
            title: '分配管理',
            desc: '分配员工任务并查看进度',
            symbol: '分',
            tone: 'assign',
          },
          {
            key: 'staff',
            title: '员工管理',
            desc: '维护工号、分组与能力系数',
            symbol: '员',
            tone: 'staff',
          },
          {
            key: 'accountManage',
            title: '账号管理',
            desc: '维护员工管理员和裁货账号',
            symbol: '账',
            tone: 'account',
          },
          {
            key: 'staffCompletion',
            title: '员工完成情况',
            desc: '按日或按月查看完成表现',
            symbol: '完',
            tone: 'done',
          },
          ...common,
        ]
      } else if (this.role === 'MANAGER') {
        this.menus = [
          {
            key: 'cutSheetList',
            title: '裁单列表',
            desc: '查看所有裁单与生产状态',
            symbol: '裁',
            tone: 'sheet',
          },
          {
            key: 'distribute',
            title: '分配管理',
            desc: '按组或员工安排任务',
            symbol: '分',
            tone: 'assign',
          },
          {
            key: 'staff',
            title: '员工管理',
            desc: '维护工号、分组和能力系数',
            symbol: '员',
            tone: 'staff',
          },
          {
            key: 'staffCompletion',
            title: '员工完成情况',
            desc: '查看分配与完成统计',
            symbol: '完',
            tone: 'done',
          },
          ...common,
        ]
      } else if (this.role === 'CUTTER') {
        this.menus = [
          {
            key: 'cutSheetList',
            title: '裁单列表',
            desc: '查看、修改和复核裁单结果',
            symbol: '裁',
            tone: 'sheet',
          },
          {
            key: 'cutSheetCreate',
            title: '录入裁单',
            desc: '根据客户需求录入裁单',
            symbol: '录',
            tone: 'create',
          },
          ...common,
        ]
      } else {
        this.menus = [
          {
            key: 'tasks',
            title: '我的任务',
            desc: '查看自己当前床货与完成状态',
            symbol: '任',
            tone: 'task',
          },
          ...common,
        ]
      }
    },
    logout() {
      uni.removeStorageSync('user')
      uni.reLaunch({ url: '/pages/login/index' })
    },
    handleClick(item) {
      if (item.key === 'cutSheetCreate') {
        uni.navigateTo({ url: '/pages/cut-sheet-create/index' })
        return
      }
      if (item.key === 'cutSheetList') {
        uni.navigateTo({ url: '/pages/cutSheetList/index' })
        return
      }
      if (item.key === 'staff') {
        uni.navigateTo({ url: '/pages/staffList/index' })
        return
      }
      if (item.key === 'accountManage') {
        uni.navigateTo({ url: '/pages/accountManage/index' })
        return
      }
      if (item.key === 'distribute') {
        uni.navigateTo({ url: '/pages/distributeManage/index' })
        return
      }
      if (item.key === 'staffCompletion') {
        uni.navigateTo({ url: '/pages/staffCompletion/index' })
        return
      }
      if (item.key === 'tasks') {
        uni.navigateTo({ url: '/pages/myTasks/index' })
        return
      }
      if (item.key === 'stat' && this.role === 'WORKER') {
        uni.navigateTo({ url: '/pages/myStats/index' })
        return
      }
      if (item.key === 'stat') {
        uni.navigateTo({ url: '/pages/statistics/index' })
        return
      }
      uni.showToast({
        title: '暂未实现：' + item.title,
        icon: 'none',
      })
    },
  },
}
</script>

<style>
.home-page {
  padding-bottom: 40rpx;
}

.welcome-card {
  padding: 24rpx;
}

.welcome-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 20rpx;
}

.welcome-copy {
  flex: 1;
}

.role-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 38rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  font-size: 21rpx;
  font-weight: 600;
}

.role-badge-admin {
  background: #fff1f2;
  color: #be123c;
}

.role-badge-manager {
  background: var(--app-primary-soft);
  color: var(--app-primary);
}

.role-badge-cutter {
  background: #fff7ed;
  color: #c2410c;
}

.role-badge-worker {
  background: #ecfdf3;
  color: #15803d;
}

.welcome-title {
  display: block;
  margin-top: 16rpx;
  font-size: 36rpx;
  line-height: 1.2;
  font-weight: 700;
  color: var(--app-text);
}

.welcome-desc {
  display: block;
  margin-top: 10rpx;
  font-size: 25rpx;
  line-height: 1.55;
  color: var(--app-text-2);
}

.logout-btn {
  flex-shrink: 0;
  min-width: 96rpx;
  height: 50rpx;
  line-height: 50rpx;
  text-align: center;
  border-radius: 999rpx;
  background: #f1f3f6;
  color: var(--app-text-2);
  font-size: 24rpx;
}

.logout-btn-hover {
  opacity: 0.72;
}

.meta-row {
  display: flex;
  gap: 14rpx;
  margin-top: 22rpx;
}

.meta-chip {
  flex: 1;
  padding: 18rpx;
  border-radius: var(--app-radius-md);
  background: var(--app-surface-soft);
  border: 1rpx solid transparent;
}

.meta-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.meta-value {
  display: block;
  margin-top: 10rpx;
  font-size: 26rpx;
  font-weight: 600;
  color: var(--app-text);
}

.section-head {
  padding: 4rpx 6rpx;
}

.menu-grid {
  display: flex;
  flex-direction: column;
  gap: 14rpx;
}

.menu-card {
  display: flex;
  align-items: center;
  gap: 18rpx;
  padding: 20rpx;
}

.menu-icon {
  flex-shrink: 0;
  width: 64rpx;
  height: 64rpx;
  border-radius: var(--app-radius-md);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 28rpx;
  font-weight: 700;
}

.menu-icon-sheet {
  background: var(--app-primary-soft);
  color: var(--app-primary);
}

.menu-icon-create {
  background: #f2efff;
  color: #5b21b6;
}

.menu-icon-assign {
  background: #fff7ed;
  color: #c2410c;
}

.menu-icon-staff {
  background: #ecfeff;
  color: #0e7490;
}

.menu-icon-account {
  background: #fff1f2;
  color: #be123c;
}

.menu-icon-done {
  background: #ecfdf3;
  color: #15803d;
}

.menu-icon-stat {
  background: #eef2ff;
  color: #4338ca;
}

.menu-icon-task {
  background: #ecfdf3;
  color: #15803d;
}

.menu-body {
  flex: 1;
  min-width: 0;
}

.menu-title {
  display: block;
  font-size: 28rpx;
  font-weight: 600;
  color: var(--app-text);
}

.menu-desc {
  display: block;
  margin-top: 6rpx;
  font-size: 23rpx;
  line-height: 1.5;
  color: var(--app-text-3);
}

.menu-arrow {
  flex-shrink: 0;
  font-size: 30rpx;
  color: #b8c1cc;
}
</style>
