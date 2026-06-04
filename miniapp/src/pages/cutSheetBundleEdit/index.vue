<template>
  <view class="app-page form-page">
    <view class="app-shell">
    <view class="app-hero">
      <text class="app-title">编辑扎货</text>
      <text class="app-subtitle">仅用于未分配裁单，调整扎号、尺码、件数与布序。</text>
    </view>

    <view class="form" v-if="!loading">
      <view class="section-header">
        <text class="section-title">扎货列表</text>
        <text class="btn-add" @tap="addBundle">+ 添加</text>
      </view>
      <view class="table-wrap">
        <view class="table-row table-head">
          <text class="col col-no">扎号</text>
          <text class="col">码号</text>
          <text class="col">件数</text>
          <text class="col">布序号</text>
          <text class="col-del"></text>
        </view>
        <view class="table-row" v-for="(b, i) in bundles" :key="i">
          <input class="col col-no col-input" type="number" v-model.number="b.bundleNo" />
          <input class="col col-input" type="number" v-model.number="b.size" />
          <input class="col col-input" type="number" v-model.number="b.pieces" />
          <input class="col col-input" type="number" v-model.number="b.clothIndex" />
          <text class="col-del btn-del" @tap="removeBundle(i)">删</text>
        </view>
      </view>

      <button class="btn-submit" :disabled="submitting" @tap="submit">保存</button>
    </view>

    <view v-else class="loading-wrap">加载中...</view>
    </view>
  </view>
</template>

<script>
import { getErrorMessage, request } from '@/utils/request.js'

export default {
  data() {
    return {
      id: '',
      loading: true,
      bundles: [],
      submitting: false,
    }
  },
  onLoad(options) {
    this.id = options.id || ''
    if (this.id) this.loadDetail()
    else this.loading = false
  },
  methods: {
    addBundle() {
      const nextNo = this.bundles.length ? Math.max(...this.bundles.map((b) => b.bundleNo || 0)) + 1 : 1
      this.bundles.push({ bundleNo: nextNo, size: null, pieces: null, clothIndex: 1 })
    },
    removeBundle(i) {
      this.bundles.splice(i, 1)
    },
    async loadDetail() {
      try {
        const res = await request({ url: '/api/cut-sheets/' + this.id, method: 'GET' })
        if (res.code === 200 && res.data) {
          if (res.data.state !== 0) {
            uni.showToast({ title: '仅未分配的裁单可编辑扎货', icon: 'none' })
            setTimeout(() => uni.navigateBack(), 1500)
            return
          }
          this.bundles = (res.data.bundles || []).map((b) => ({
            bundleNo: b.bundleNo,
            size: b.size,
            pieces: b.pieces,
            clothIndex: b.clothIndex,
          }))
          if (this.bundles.length === 0) {
            this.bundles.push({ bundleNo: 1, size: null, pieces: null, clothIndex: 1 })
          }
        } else {
          uni.showToast({ title: res.message || '加载失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载失败'), icon: 'none' })
      } finally {
        this.loading = false
      }
    },
    async submit() {
      const valid = this.bundles.filter((b) => b.size != null && b.pieces != null && b.pieces > 0)
      if (valid.length === 0) {
        uni.showToast({ title: '请至少添加一扎有效数据', icon: 'none' })
        return
      }

      this.submitting = true
      try {
        const payload = valid.map((b) => ({
          bundleNo: b.bundleNo != null ? b.bundleNo : 0,
          size: Number(b.size),
          pieces: Number(b.pieces),
          clothIndex: b.clothIndex != null ? b.clothIndex : 1,
        }))
        const res = await request({
          url: '/api/cut-sheets/' + this.id + '/bundles',
          method: 'PUT',
          data: payload,
        })
        if (res.code === 200) {
          uni.showToast({ title: '保存成功' })
          setTimeout(() => uni.navigateBack(), 1000)
        } else {
          uni.showToast({ title: res.message || '保存失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '保存失败'), icon: 'none' })
      } finally {
        this.submitting = false
      }
    },
  },
}
</script>

<style>
.form-page {
  padding-bottom: 44rpx;
}

.form {
  background: var(--app-surface);
  border: 1rpx solid var(--app-border);
  border-radius: var(--app-radius-lg);
  padding: 24rpx;
  box-shadow: var(--app-shadow);
}

.section-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16rpx;
}

.section-title {
  font-size: 28rpx;
  font-weight: 700;
  color: var(--app-text);
}

.btn-add {
  min-height: 44rpx;
  line-height: 44rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  font-size: 23rpx;
  font-weight: 600;
  color: var(--app-primary);
  background: var(--app-primary-soft);
}

.table-wrap {
  border: 1rpx solid var(--app-border);
  border-radius: var(--app-radius-md);
  overflow: hidden;
  margin-bottom: 32rpx;
}

.table-row {
  display: flex;
  align-items: center;
  border-bottom: 1rpx solid var(--app-border);
  font-size: 24rpx;
}

.table-row:last-child {
  border-bottom: none;
}

.table-head {
  background: var(--app-surface-soft);
  font-weight: 600;
  color: var(--app-text-2);
}

.col {
  flex: 1;
  padding: 15rpx 10rpx;
  text-align: center;
  min-width: 0;
}

.col-no {
  flex: 0 0 80rpx;
}

.col-del {
  flex: 0 0 64rpx;
}

.col-input {
  border: none;
  background: transparent;
  font-size: 24rpx;
  color: var(--app-text);
}

.table-head .col-input {
  display: none;
}

.btn-del {
  font-size: 23rpx;
  color: var(--app-danger);
}

.btn-submit {
  width: 100%;
  height: 82rpx;
  line-height: 82rpx;
  font-size: 28rpx;
  font-weight: 600;
  background: var(--app-primary);
  color: #fff;
  border-radius: var(--app-radius-md);
  border: none;
  box-shadow: 0 8rpx 18rpx rgba(37, 99, 235, 0.14);
}

.btn-submit[disabled] {
  opacity: 0.6;
}

.loading-wrap {
  padding: 80rpx;
  background: var(--app-surface);
  border: 1rpx solid var(--app-border);
  border-radius: var(--app-radius-lg);
  text-align: center;
  color: var(--app-text-3);
  font-size: 28rpx;
}
</style>
