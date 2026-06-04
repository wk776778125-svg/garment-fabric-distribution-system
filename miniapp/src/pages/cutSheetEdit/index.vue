<template>
  <view class="app-page form-page">
    <view class="app-shell">
    <view class="app-hero header">
      <view class="header-row">
        <view>
          <text class="app-title">修改裁单</text>
          <text class="app-subtitle">仅未分配的裁单可修改，保存后会重新生成扎货。</text>
        </view>
        <text class="btn-bundle" @tap="goEditBundles">修改扎货</text>
      </view>
    </view>

    <view class="form" v-if="!loading">
      <view class="form-item">
        <text class="label">客户名</text>
        <input class="input" v-model="form.customer" placeholder="请输入客户名" />
      </view>
      <view class="form-item">
        <text class="label">款号</text>
        <input class="input" v-model="form.variantNumber" placeholder="请输入款号" />
      </view>
      <view class="form-item">
        <text class="label">床号</text>
        <input class="input" type="number" v-model.number="form.bedNumber" placeholder="请输入床号" />
      </view>
      <view class="form-item">
        <text class="label">布号</text>
        <input class="input" v-model="form.clothNumber" placeholder="请输入布号" />
      </view>

      <view class="section">
        <view class="section-header">
          <text class="section-title">用户需求（每尺码件数或比例）</text>
          <text class="btn-add" @click="addDemand">+ 添加</text>
        </view>
        <view class="row row-header">
          <text class="cell">尺码</text>
          <text class="cell">件数</text>
          <text class="cell">比例(%)</text>
          <text class="cell-placeholder"></text>
        </view>
        <view class="row" v-for="(d, i) in form.demands" :key="'d' + i">
          <input class="input-small" type="number" v-model.number="d.size" placeholder="尺码" />
          <input class="input-small" type="digit" v-model="d.demandQty" placeholder="件数" />
          <input class="input-small" type="digit" v-model="d.demandRatio" placeholder="比例%" />
          <text class="btn-del" @click="removeDemand(i)">删除</text>
        </view>
        <text class="section-hint">件数、比例填其一即可，可填整数或小数</text>
      </view>

      <view class="section">
        <view class="section-header">
          <text class="section-title">图纸上每尺码件数</text>
          <text class="btn-add" @click="addSize">+ 添加</text>
        </view>
        <view class="row row-header">
          <text class="cell">尺码</text>
          <text class="cell">件数</text>
          <text class="cell-placeholder"></text>
        </view>
        <view class="row" v-for="(s, i) in form.sizes" :key="'s' + i">
          <input class="input-small" type="number" v-model.number="s.size" placeholder="尺码" />
          <input class="input-small" type="number" v-model.number="s.requestedQty" placeholder="件数" />
          <text class="btn-del" @click="removeSize(i)">删除</text>
        </view>
      </view>

      <view class="section">
        <view class="section-header">
          <text class="section-title">每条布生产件数</text>
          <text class="btn-add" @click="addCloth">+ 添加</text>
        </view>
        <view class="row" v-for="(c, i) in form.cloths" :key="'c' + i">
          <input class="input-small" type="number" v-model.number="c.clothIndex" placeholder="布序号" />
          <input class="input-small" type="number" v-model.number="c.plannedPieces" placeholder="件数" />
          <text class="btn-del" @click="removeCloth(i)">删除</text>
        </view>
      </view>

      <view class="form-item">
        <text class="label">合并小扎货</text>
        <picker mode="selector" :range="mergeOptions" range-key="label" :value="mergeOptionIdx" @change="onMergeChange">
          <view class="picker-value">{{ mergeOptions[mergeOptionIdx].label }}</view>
        </picker>
        <text class="hint">件数≤阈值的扎会合并到同布同尺码的大扎</text>
      </view>

      <button class="btn-submit" :disabled="submitting" @click="submit">保存修改</button>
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
      form: {
        customer: '',
        variantNumber: '',
        bedNumber: null,
        clothNumber: '',
        demands: [{ size: null, demandQty: null, demandRatio: null }],
        sizes: [{ size: null, requestedQty: null }],
        cloths: [{ clothIndex: 1, plannedPieces: null }],
      },
      mergeOptionIdx: 0,
      mergeOptions: [
        { value: 0, label: '不合并' },
        { value: 1, label: '合并≤1件' },
        { value: 2, label: '合并≤2件' },
        { value: 3, label: '合并≤3件' },
      ],
      submitting: false,
    }
  },
  onLoad(options) {
    this.id = options.id || ''
    if (this.id) this.loadDetail()
    else this.loading = false
  },
  methods: {
    addDemand() {
      this.form.demands.push({ size: null, demandQty: null, demandRatio: null })
    },
    removeDemand(i) {
      if (this.form.demands.length > 1) this.form.demands.splice(i, 1)
    },
    addSize() {
      this.form.sizes.push({ size: null, requestedQty: null })
    },
    removeSize(i) {
      if (this.form.sizes.length > 1) this.form.sizes.splice(i, 1)
    },
    addCloth() {
      const nextIndex = this.form.cloths.length + 1
      this.form.cloths.push({ clothIndex: nextIndex, plannedPieces: null })
    },
    removeCloth(i) {
      if (this.form.cloths.length > 1) this.form.cloths.splice(i, 1)
    },
    onMergeChange(e) {
      this.mergeOptionIdx = Number(e.detail.value) || 0
    },
    goEditBundles() {
      uni.navigateTo({ url: '/pages/cutSheetBundleEdit/index?id=' + this.id })
    },
    async loadDetail() {
      try {
        const res = await request({ url: '/api/cut-sheets/' + this.id, method: 'GET' })
        if (res.code === 200 && res.data) {
          const d = res.data
          if (d.state !== 0) {
            uni.showToast({ title: '仅未分配的裁单可修改', icon: 'none' })
            setTimeout(() => uni.navigateBack(), 1500)
            return
          }
          this.form.customer = d.customer || ''
          this.form.variantNumber = d.variantNumber || ''
          this.form.bedNumber = d.bedNumber
          this.form.clothNumber = d.clothNumber || ''
          this.form.demands = (d.demands && d.demands.length)
            ? d.demands.map((x) => ({
                size: x.size,
                demandQty: x.demandQty != null ? String(x.demandQty) : null,
                demandRatio: x.demandRatio != null ? String(x.demandRatio) : null,
              }))
            : [{ size: null, demandQty: null, demandRatio: null }]
          this.form.sizes = (d.sizes && d.sizes.length)
            ? d.sizes.map((x) => ({ size: x.size, requestedQty: x.requestedQty }))
            : [{ size: null, requestedQty: null }]
          this.form.cloths = (d.cloths && d.cloths.length)
            ? d.cloths.map((x) => ({ clothIndex: x.clothIndex, plannedPieces: x.plannedPieces }))
            : [{ clothIndex: 1, plannedPieces: null }]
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
      const { customer, variantNumber, bedNumber, clothNumber, demands, sizes, cloths } = this.form

      if (!customer || !customer.trim()) {
        uni.showToast({ title: '请输入客户名', icon: 'none' })
        return
      }
      if (!variantNumber || !variantNumber.trim()) {
        uni.showToast({ title: '请输入款号', icon: 'none' })
        return
      }
      if (bedNumber == null || bedNumber === '') {
        uni.showToast({ title: '请输入床号', icon: 'none' })
        return
      }
      if (!clothNumber || !clothNumber.trim()) {
        uni.showToast({ title: '请输入布号', icon: 'none' })
        return
      }

      const validDemands = demands.filter((d) => {
        const sz = d.size != null ? Number(d.size) : null
        if (sz == null || isNaN(sz) || sz <= 0) return false
        const qty = d.demandQty != null && d.demandQty !== '' ? Number(d.demandQty) : null
        const ratio = d.demandRatio != null && d.demandRatio !== '' ? Number(d.demandRatio) : null
        return (qty != null && !isNaN(qty) && qty > 0) || (ratio != null && !isNaN(ratio) && ratio > 0)
      })
      if (validDemands.length === 0) {
        uni.showToast({ title: '请至少添加一个用户需求（尺码须填1-6+件数或比例）', icon: 'none' })
        return
      }

      const validSizes = sizes.filter((s) => {
        const sz = s.size != null ? Number(s.size) : null
        return sz != null && !isNaN(sz) && sz > 0 && s.requestedQty != null && s.requestedQty > 0
      })
      if (validSizes.length === 0) {
        uni.showToast({ title: '请至少添加一个图纸尺码及件数（尺码须填1-6）', icon: 'none' })
        return
      }

      const validCloths = cloths.filter((c) => c.plannedPieces != null && c.plannedPieces > 0)
      if (validCloths.length === 0) {
        uni.showToast({ title: '请至少添加一条布的生产件数', icon: 'none' })
        return
      }

      this.submitting = true
      try {
        const payload = {
          customer: customer.trim(),
          variantNumber: variantNumber.trim(),
          bedNumber: Number(bedNumber),
          clothNumber: clothNumber.trim(),
          mergeSmallThreshold: this.mergeOptions[this.mergeOptionIdx].value,
          demands: validDemands.map((d) => {
            const qty = d.demandQty != null && d.demandQty !== '' ? Number(d.demandQty) : null
            const ratio = d.demandRatio != null && d.demandRatio !== '' ? Number(d.demandRatio) : null
            return {
              size: Number(d.size),
              demandQty: qty != null && !isNaN(qty) && qty > 0 ? qty : null,
              demandRatio: ratio != null && !isNaN(ratio) && ratio > 0 ? ratio : null,
            }
          }),
          sizes: validSizes.map((s) => ({
            size: Number(s.size),
            requestedQty: Number(s.requestedQty),
            actualQty: Number(s.requestedQty),
          })),
          cloths: validCloths.map((c) => ({
            clothIndex: Number(c.clothIndex),
            plannedPieces: Number(c.plannedPieces),
          })),
        }

        const res = await request({
          url: '/api/cut-sheets/' + this.id + '/update-and-generate',
          method: 'PUT',
          data: payload,
        })

        if (res.code === 200) {
          uni.showToast({ title: '修改成功' })
          setTimeout(() => {
            uni.navigateBack()
          }, 1000)
        } else {
          uni.showToast({ title: res.message || '修改失败', icon: 'none' })
        }
      } catch (e) {
        const msg = getErrorMessage(e, '网络错误')
        uni.showToast({ title: msg, icon: 'none', duration: 2500 })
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

.header-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 18rpx;
}

.btn-bundle {
  flex-shrink: 0;
  min-height: 50rpx;
  line-height: 50rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  font-size: 23rpx;
  font-weight: 600;
  color: var(--app-primary);
  background: var(--app-primary-soft);
}

.form {
  display: flex;
  flex-direction: column;
  gap: 18rpx;
}

.form > .form-item,
.section {
  padding: 24rpx;
  background: var(--app-surface);
  border: 1rpx solid var(--app-border);
  border-radius: var(--app-radius-lg);
  box-shadow: var(--app-shadow);
}

.form-item {
  margin-bottom: 0;
}

.label {
  display: block;
  margin-bottom: 12rpx;
  font-size: 24rpx;
  color: var(--app-text-2);
  font-weight: 600;
}

.input {
  width: 100%;
  height: 76rpx;
  padding: 0 22rpx;
  font-size: 26rpx;
  color: var(--app-text);
  background: var(--app-surface-soft);
  border-radius: var(--app-radius-md);
  box-sizing: border-box;
}

.section-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16rpx;
  margin-bottom: 18rpx;
}

.section-title {
  font-size: 28rpx;
  font-weight: 700;
  color: var(--app-text);
}

.btn-add {
  flex-shrink: 0;
  min-height: 44rpx;
  line-height: 44rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  font-size: 23rpx;
  font-weight: 600;
  color: var(--app-primary);
  background: var(--app-primary-soft);
}

.row { display: flex; align-items: center; gap: 12rpx; margin-bottom: 12rpx; }
.row-header { margin-bottom: 8rpx; }
.row-header .cell { flex: 1; font-size: 22rpx; color: var(--app-text-3); }
.cell-placeholder { min-width: 68rpx; }
.section-hint { display: block; font-size: 22rpx; line-height: 1.5; color: var(--app-text-3); margin-top: 8rpx; }

.input-small {
  flex: 1;
  min-width: 0;
  height: 66rpx;
  padding: 0 16rpx;
  font-size: 24rpx;
  color: var(--app-text);
  background: var(--app-surface-soft);
  border-radius: var(--app-radius-md);
}

.btn-del { flex-shrink: 0; font-size: 23rpx; color: var(--app-danger); min-width: 68rpx; text-align: center; }
.hint { font-size: 22rpx; line-height: 1.5; color: var(--app-text-3); margin-top: 10rpx; display: block; }
.picker-value {
  height: 76rpx;
  line-height: 76rpx;
  padding: 0 22rpx;
  font-size: 26rpx;
  background: var(--app-surface-soft);
  border-radius: var(--app-radius-md);
}

.btn-submit {
  margin-top: 8rpx;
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

.btn-submit[disabled] { opacity: 0.6; }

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
