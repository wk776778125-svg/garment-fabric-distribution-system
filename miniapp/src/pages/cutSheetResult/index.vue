<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">裁单详情</text>
        <text class="app-subtitle">查看裁单基础信息、扎货结构、改码结果与重新生成配置。</text>
      </view>

      <view class="app-panel base-panel">
        <view class="panel-header">
          <view>
            <text class="app-section-title">基础信息</text>
            <text class="app-section-desc">当前裁单的主字段与可编辑项。</text>
          </view>
        </view>

        <view class="info-grid">
          <view class="info-item">
            <text class="info-label">客户</text>
            <view class="info-value-row">
              <text class="info-value">{{ detail.customer || '-' }}</text>
              <view v-if="detail.state === 0" class="edit-chip" @tap="openEdit('customer', detail.customer, '客户')">修改</view>
            </view>
          </view>
          <view class="info-item">
            <text class="info-label">款号</text>
            <view class="info-value-row">
              <text class="info-value">{{ detail.variantNumber || '-' }}</text>
              <view v-if="detail.state === 0" class="edit-chip" @tap="openEdit('variantNumber', detail.variantNumber, '款号')">修改</view>
            </view>
          </view>
          <view class="info-item">
            <text class="info-label">总件数</text>
            <view class="info-value-row">
              <text class="info-value">{{ totalPieces }}件</text>
              <view v-if="detail.state === 0" class="edit-chip" @tap="openEdit('requestedTotal', detail.actualTotal || detail.requestedTotal, '总件数')">修改</view>
            </view>
          </view>
          <view class="info-item">
            <text class="info-label">布号</text>
            <view class="info-value-row">
              <text class="info-value">{{ detail.clothNumber || '-' }}</text>
              <view v-if="detail.state === 0" class="edit-chip" @tap="openEdit('clothNumber', detail.clothNumber, '布号')">修改</view>
            </view>
          </view>
          <view class="info-item">
            <text class="info-label">床号</text>
            <view class="info-value-row">
              <text class="info-value">{{ detail.bedNumber || '-' }}</text>
              <view v-if="detail.state === 0" class="edit-chip" @tap="openEdit('bedNumber', detail.bedNumber, '床号')">修改</view>
            </view>
          </view>
          <view class="info-item">
            <text class="info-label">状态</text>
            <view class="info-value-row">
              <text class="info-value">{{ stateText(detail.state) }}</text>
            </view>
          </view>
        </view>
      </view>

      <view class="app-panel bundle-panel">
        <view class="panel-header panel-header-gap">
          <view>
            <text class="app-section-title">扎货明细</text>
            <text class="app-section-desc">支持按布或按尺码查看，按尺码模式可切换已归位与未归位视图。</text>
          </view>

          <view class="view-switch">
            <view
              :class="['switch-chip', viewMode === 'cloth' ? 'switch-chip-active' : '']"
              @tap="viewMode = 'cloth'"
            >按布</view>
            <view
              :class="['switch-chip', viewMode === 'size' ? 'switch-chip-active' : '']"
              @tap="viewMode = 'size'"
            >按尺码</view>
          </view>
        </view>

        <view v-if="viewMode === 'size'" class="sub-switch">
          <view
            :class="['sub-switch-chip', sizeViewMode === 'settled' ? 'sub-switch-chip-active' : '']"
            @tap="sizeViewMode = 'settled'"
          >已归位</view>
          <view
            :class="['sub-switch-chip', sizeViewMode === 'raw' ? 'sub-switch-chip-active' : '']"
            @tap="sizeViewMode = 'raw'"
          >未归位</view>
        </view>

        <scroll-view scroll-x class="scroll-wrap" v-if="bundlesByCloth.length && viewMode === 'cloth'">
          <view class="bundle-blocks">
            <view v-for="(list, clothIdx) in bundlesByCloth" :key="'c' + clothIdx" class="bundle-block">
              <text class="bundle-block-title">第{{ (list[0] && list[0].clothIndex) || (clothIdx + 1) }}条布</text>
              <view class="bundle-table">
                <view class="bundle-row bundle-row-head">
                  <text class="bundle-col">扎号</text>
                  <text class="bundle-col">尺码</text>
                  <text class="bundle-col">件数</text>
                </view>
                <view class="bundle-row" v-for="(b, i) in list" :key="i">
                  <text class="bundle-col">{{ b.bundleNo }}</text>
                  <text class="bundle-col">{{ formatSize(b.size) }}</text>
                  <text class="bundle-col">{{ b.pieces }}</text>
                </view>
              </view>
            </view>
          </view>
        </scroll-view>

        <scroll-view scroll-x class="scroll-wrap" v-if="bundlesBySize.length && viewMode === 'size'">
          <view class="bundle-blocks">
            <view v-for="group in bundlesBySize" :key="'s' + group.size" class="bundle-block size-block">
              <text class="bundle-block-title">{{ formatSize(group.size) || '-' }}</text>
              <view class="bundle-table">
                <view class="bundle-row bundle-row-head">
                  <text class="bundle-col">布序</text>
                  <text class="bundle-col">扎号</text>
                  <text class="bundle-col">件数</text>
                  <text class="bundle-col">改码去向</text>
                </view>
                <view class="bundle-row" v-for="b in group.bundles" :key="group.size + '-' + b.bundleNo + '-' + b.clothIndex">
                  <text class="bundle-col">{{ b.clothIndex }}</text>
                  <text class="bundle-col">{{ b.bundleNo }}</text>
                  <text class="bundle-col">{{ b.pieces }}</text>
                  <text class="bundle-col bundle-col-change">{{ changeTargetText(b) }}</text>
                </view>
              </view>
            </view>
          </view>
        </scroll-view>

        <view v-if="!bundles.length" class="empty-bundles">
          <text class="empty-title">暂无扎货数据</text>
          <text class="empty-desc">生成裁单后，这里会显示按布与按尺码的扎货结果。</text>
        </view>
      </view>

      <view v-if="detail.state === 0" class="app-panel regen-panel">
        <view class="regen-head">
          <view>
            <text class="app-section-title">重新生成扎货</text>
            <text class="app-section-desc">调整小扎合并阈值后，重新计算当前裁单的扎货结果。</text>
          </view>
        </view>
        <view class="regen-body">
          <view class="merge-box">
            <text class="merge-label">合并小扎货</text>
            <picker mode="selector" :range="mergeOptions" range-key="label" :value="mergeOptionIdx" @change="onMergeChange">
              <view class="merge-picker">{{ mergeOptions[mergeOptionIdx].label }}</view>
            </picker>
          </view>
          <button class="app-btn-primary regen-btn" @tap="regenerate">重新生成扎货</button>
        </view>
      </view>

      <view class="app-panel footer-panel">
        <view class="panel-header">
          <view>
            <text class="app-section-title">尺码汇总与备注</text>
            <text class="app-section-desc">这里显示裁单的目标尺码、实际尺码和备注信息。</text>
          </view>
        </view>

        <view class="footer-list">
          <view class="footer-item">
            <text class="footer-label">预期件数</text>
            <text class="footer-value footer-value-multiline">{{ sizeExpectStr }}</text>
          </view>
          <view class="footer-item">
            <text class="footer-label">实际件数</text>
            <view class="footer-value-row">
              <text class="footer-value footer-value-multiline">{{ sizeActualStr }}</text>
              <view v-if="detail.state === 0" class="edit-chip" @tap="openEdit('actualTotal', detail.actualTotal, '实际总件数')">修改</view>
            </view>
          </view>
          <view class="footer-item">
            <text class="footer-label">备注</text>
            <view class="footer-value-row">
              <text class="footer-value footer-value-multiline">{{ detail.remarks || '-' }}</text>
              <view class="edit-chip" @tap="openEdit('remarks', detail.remarks || '', '备注')">修改</view>
            </view>
          </view>
        </view>
      </view>

      <view class="modal-wrap" v-if="editModal.show">
        <view class="modal-mask" @tap="closeEdit"></view>
        <view class="modal-box">
          <text class="modal-title">修改{{ editModal.label }}</text>
          <input
            class="app-input modal-input"
            :type="editModal.type"
            v-model="editModal.value"
            :placeholder="'请输入' + editModal.label"
          />
          <view class="modal-actions">
            <button class="app-btn-secondary modal-btn" @tap="closeEdit">取消</button>
            <button class="app-btn-primary modal-btn" @tap="submitEdit">确定</button>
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
      viewMode: 'cloth',
      id: '',
      detail: {
        customer: '',
        variantNumber: '',
        bedNumber: null,
        clothNumber: '',
        requestedTotal: 0,
        cutTime: null,
        remarks: '',
        customers: [],
        sizes: [],
      },
      bundles: [],
      sizeViewMode: 'settled',
      mergeOptionIdx: 0,
      mergeOptions: [
        { value: 0, label: '不合并' },
        { value: 1, label: '合并≤1件' },
        { value: 2, label: '合并≤2件' },
        { value: 3, label: '合并≤3件' },
      ],
      editModal: {
        show: false,
        field: '',
        label: '',
        value: '',
        type: 'text',
      },
    }
  },
  computed: {
    cutTimeStr() {
      if (!this.detail.cutTime) return '-'
      const t = this.detail.cutTime
      if (typeof t === 'string') return t.replace('T', ' ')
      return t
    },
    bundlesByCloth() {
      const map = {}
      this.bundles.forEach((b) => {
        const k = b.clothIndex
        if (!map[k]) map[k] = []
        map[k].push(b)
      })
      return Object.keys(map)
        .sort((a, b) => Number(a) - Number(b))
        .map((k) => map[k])
    },
    bundlesBySize() {
      const map = {}
      this.bundles.forEach((b) => {
        const settledSize = b.size != null ? b.size : (b.targetSize != null ? b.targetSize : b.originSize)
        const rawSize = b.originSize != null ? b.originSize : settledSize
        const k = this.sizeViewMode === 'raw' ? rawSize : settledSize
        if (!map[k]) map[k] = []
        map[k].push(b)
      })
      return Object.keys(map)
        .sort((a, b) => Number(a) - Number(b))
        .map((k) => ({
          size: Number(k),
          bundles: map[k].slice().sort((a, b) => {
            const noDiff = (a.bundleNo || 0) - (b.bundleNo || 0)
            if (noDiff !== 0) return noDiff
            return (a.clothIndex || 0) - (b.clothIndex || 0)
          }),
        }))
    },
    totalPieces() {
      return this.detail.actualTotal ?? this.detail.requestedTotal ?? 0
    },
    sizeExpectStr() {
      if (!this.detail.sizes || !this.detail.sizes.length) return '-'
      return this.detail.sizes.map((s) => {
        const label = (s.size === 1) ? 'S' : (s.size === 2) ? 'M' : (s.size === 3) ? 'L' : (s.size === 4) ? 'XL' : (s.size === 5) ? '2XL' : (s.size === 6) ? '3XL' : (s.size + '码')
        const qty = s.expectedQty != null ? s.expectedQty : (s.requestedQty ?? 0)
        return label + ':' + qty + '件'
      }).join('，')
    },
    sizeActualStr() {
      if (!this.detail.sizes || !this.detail.sizes.length) return '-'
      return this.detail.sizes.map((s) => {
        const label = (s.size === 1) ? 'S' : (s.size === 2) ? 'M' : (s.size === 3) ? 'L' : (s.size === 4) ? 'XL' : (s.size === 5) ? '2XL' : (s.size === 6) ? '3XL' : (s.size + '码')
        return label + ':' + (s.actualQty || 0) + '件'
      }).join('，')
    },
  },
  onLoad(options) {
    this.id = options.id || ''
    this.applyMergeThreshold(options.mergeSmallThreshold)
    if (options.from === 'create') {
      uni.showToast({ title: '录入成功', icon: 'success' })
    }
    if (this.id) this.loadDetail()
  },
  methods: {
    applyMergeThreshold(value) {
      const stored = this.id ? uni.getStorageSync('mergeSmallThreshold:' + this.id) : null
      const raw = value != null && value !== '' ? value : stored
      const threshold = raw != null && raw !== '' ? Number(raw) : 0
      const index = this.mergeOptions.findIndex((item) => item.value === threshold)
      this.mergeOptionIdx = index >= 0 ? index : 0
    },
    async loadDetail() {
      try {
        const res = await request({ url: '/api/cut-sheets/' + this.id, method: 'GET' })
        if (res.code === 200 && res.data) {
          this.detail = res.data
          this.bundles = res.data.bundles || []
        } else {
          uni.showToast({ title: res.message || '加载失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载失败'), icon: 'none' })
      }
    },
    formatSize(size) {
      if (size == null) return ''
      const map = { 1: 'S', 2: 'M', 3: 'L', 4: 'XL', 5: '2XL', 6: '3XL' }
      return map[size] || (size + '码')
    },
    stateText(state) {
      if (state === 0) return '未分配'
      if (state === 1) return '已分配完'
      if (state === 2) return '已分配完'
      if (state === 3) return '已完成'
      return '未知'
    },
    changeTargetText(bundle) {
      if (this.sizeViewMode !== 'raw') return '-'
      const origin = bundle.originSize != null ? bundle.originSize : bundle.size
      const target = bundle.targetSize
      if (origin == null || target == null || origin === target) return '-'
      return this.formatSize(target)
    },
    onMergeChange(e) {
      this.mergeOptionIdx = Number(e.detail.value) || 0
    },
    async regenerate() {
      try {
        const th = this.mergeOptions[this.mergeOptionIdx].value
        if (this.id) {
          uni.setStorageSync('mergeSmallThreshold:' + this.id, th)
        }
        const res = await request({
          url: '/api/cut-sheets/' + this.id + '/generate',
          method: 'POST',
          data: th > 0 ? { mergeSmallThreshold: th } : {},
        })
        if (res.code === 200) {
          uni.showToast({ title: '生成成功' })
          this.loadDetail()
        } else {
          uni.showToast({ title: res.message || '生成失败', icon: 'none', duration: 3000 })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '生成失败'), icon: 'none', duration: 3000 })
      }
    },
    openEdit(field, value, label) {
      const type = (field === 'bedNumber' || field === 'requestedTotal' || field === 'actualTotal') ? 'number' : 'text'
      this.editModal = {
        show: true,
        field,
        label,
        value: value != null ? String(value) : '',
        type,
      }
    },
    closeEdit() {
      this.editModal.show = false
    },
    async submitEdit() {
      const { field, value } = this.editModal
      const payload = {}
      if (field === 'bedNumber' || field === 'requestedTotal' || field === 'actualTotal') {
        const num = parseInt(value, 10)
        if (isNaN(num)) {
          uni.showToast({ title: '请输入有效数字', icon: 'none' })
          return
        }
        payload[field] = num
      } else {
        payload[field] = value.trim()
        if (field === 'remarks' && payload[field] === '') payload[field] = null
      }
      try {
        const res = await request({
          url: '/api/cut-sheets/' + this.id,
          method: 'PATCH',
          data: payload,
        })
        if (res.code === 200) {
          uni.showToast({ title: '修改成功' })
          this.closeEdit()
          this.loadDetail()
        } else {
          uni.showToast({ title: res.message || '修改失败', icon: 'none' })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '修改失败'), icon: 'none' })
      }
    },
  },
}
</script>

<style>
.base-panel,
.bundle-panel,
.regen-panel,
.footer-panel {
  padding: 28rpx;
}

.panel-header {
  margin-bottom: 22rpx;
}

.panel-header-gap {
  display: flex;
  justify-content: space-between;
  gap: 16rpx;
  align-items: flex-start;
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18rpx 16rpx;
}

.info-item {
  padding: 20rpx;
  border-radius: 20rpx;
  background: var(--app-surface-soft);
}

.info-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.info-value-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12rpx;
  margin-top: 10rpx;
}

.info-value {
  flex: 1;
  font-size: 28rpx;
  line-height: 1.45;
  color: var(--app-text);
  font-weight: 600;
  word-break: break-all;
}

.edit-chip {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 88rpx;
  min-height: 48rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  background: var(--app-primary-soft);
  color: var(--app-primary);
  font-size: 22rpx;
  font-weight: 700;
}

.view-switch,
.sub-switch {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
}

.sub-switch {
  margin-bottom: 18rpx;
}

.switch-chip,
.sub-switch-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 56rpx;
  padding: 0 22rpx;
  border-radius: 999rpx;
  background: #f2f5f9;
  color: var(--app-text-2);
  font-size: 24rpx;
  font-weight: 600;
}

.switch-chip-active,
.sub-switch-chip-active {
  background: var(--app-primary-soft);
  color: var(--app-primary);
}

.scroll-wrap {
  white-space: nowrap;
}

.bundle-blocks {
  display: inline-flex;
  gap: 18rpx;
}

.bundle-block {
  display: inline-block;
  min-width: 320rpx;
  padding: 18rpx;
  border-radius: 22rpx;
  background: #f9fbfe;
  border: 1rpx solid var(--app-border);
}

.size-block {
  min-width: 380rpx;
}

.bundle-block-title {
  display: block;
  margin-bottom: 14rpx;
  font-size: 28rpx;
  font-weight: 700;
  color: var(--app-primary);
}

.bundle-table {
  border-radius: 16rpx;
  overflow: hidden;
  border: 1rpx solid var(--app-border);
  background: #ffffff;
}

.bundle-row {
  display: flex;
  align-items: stretch;
  border-bottom: 1rpx solid var(--app-border);
}

.bundle-row:last-child {
  border-bottom: none;
}

.bundle-row-head {
  background: #f5f8fc;
}

.bundle-col {
  flex: 1;
  min-width: 64rpx;
  padding: 14rpx 10rpx;
  font-size: 24rpx;
  line-height: 1.4;
  text-align: center;
  color: var(--app-text);
}

.bundle-row-head .bundle-col {
  font-weight: 700;
  color: var(--app-text-2);
}

.bundle-col-change {
  color: var(--app-primary);
}

.empty-bundles {
  padding: 40rpx 10rpx 8rpx;
  text-align: center;
}

.regen-body {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 18rpx;
}

.merge-box {
  flex: 1;
  min-width: 260rpx;
}

.merge-label {
  display: block;
  margin-bottom: 10rpx;
  font-size: 23rpx;
  color: var(--app-text-3);
}

.merge-picker {
  min-height: 88rpx;
  padding: 0 24rpx;
  border-radius: 18rpx;
  background: var(--app-surface-soft);
  color: var(--app-text);
  font-size: 28rpx;
  line-height: 88rpx;
}

.regen-btn {
  width: 280rpx;
}

.footer-list {
  display: flex;
  flex-direction: column;
  gap: 18rpx;
}

.footer-item {
  padding: 22rpx;
  border-radius: 20rpx;
  background: var(--app-surface-soft);
}

.footer-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.footer-value-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12rpx;
  margin-top: 10rpx;
}

.footer-value {
  flex: 1;
  font-size: 27rpx;
  line-height: 1.6;
  color: var(--app-text);
}

.footer-value-multiline {
  word-break: break-word;
}

.modal-wrap {
  position: fixed;
  inset: 0;
  z-index: 100;
  display: flex;
  align-items: center;
  justify-content: center;
}

.modal-mask {
  position: absolute;
  inset: 0;
  background: rgba(15, 23, 42, 0.36);
}

.modal-box {
  position: relative;
  width: 640rpx;
  padding: 34rpx;
  border-radius: 28rpx;
  background: #ffffff;
  box-shadow: 0 16rpx 40rpx rgba(15, 35, 95, 0.18);
}

.modal-title {
  display: block;
  margin-bottom: 22rpx;
  font-size: 34rpx;
  font-weight: 700;
  color: var(--app-text);
}

.modal-input {
  margin-bottom: 22rpx;
}

.modal-actions {
  display: flex;
  gap: 16rpx;
}

.modal-btn {
  flex: 1;
}
</style>
