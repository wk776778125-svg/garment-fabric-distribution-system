<template>
  <view class="app-page form-page">
    <view class="app-shell">
    <view class="app-hero">
      <text class="app-title">录入裁单</text>
      <text class="app-subtitle">录入客户、款号、尺码需求和每条布件数，提交后自动生成扎货。</text>
    </view>

    <view class="form">
      <view class="form-item">
        <text class="label">布号</text>
        <input class="input" v-model="form.clothNumber" placeholder="请输入布号" />
      </view>

      <view class="section">
        <view class="section-header">
          <text class="section-title">客户需求</text>
          <text class="btn-add" @click="addCustomer">+ 客户</text>
        </view>
        <view class="customer-card" v-for="(customer, ci) in form.customers" :key="'customer' + ci">
          <view class="customer-head">
            <text class="customer-title">客户 {{ ci + 1 }}</text>
            <text v-if="form.customers.length > 1" class="btn-del" @click="removeCustomer(ci)">删除客户</text>
          </view>
          <view class="form-item compact">
            <text class="label">客户名</text>
            <input class="input" v-model="customer.customerName" placeholder="请输入客户名" />
          </view>
          <view class="form-item compact">
            <text class="label">款号</text>
            <input class="input" v-model="customer.variantNumber" placeholder="请输入该客户款号" />
          </view>
          <view class="form-item compact">
            <text class="label">床号</text>
            <input class="input" type="number" v-model.number="customer.bedNumber" placeholder="留空则自动生成" />
          </view>
          <view class="row row-header">
            <text class="cell">尺码</text>
            <text class="cell">件数</text>
            <text class="cell">比例(%)</text>
            <text class="cell-placeholder"></text>
          </view>
          <view class="row" v-for="(d, di) in customer.demands" :key="'c' + ci + '-d' + di">
            <input class="input-small" type="number" v-model.number="d.size" placeholder="尺码(1-6)" />
            <input class="input-small" type="digit" v-model="d.demandQty" placeholder="件数" />
            <input class="input-small" type="digit" v-model="d.demandRatio" placeholder="比例%" />
            <text class="btn-del" @click="removeCustomerDemand(ci, di)">删除</text>
          </view>
          <text class="btn-add demand-add" @click="addCustomerDemand(ci)">+ 添加尺码</text>
        </view>
        <text class="section-hint">件数、比例填其一即可，可填整数或小数</text>
        <text class="section-hint">尺码填数字：1=S 2=M 3=L 4=XL 5=2XL 6=3XL，须大于0</text>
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
          <input class="input-small" type="number" v-model.number="s.size" placeholder="尺码(1-6)" />
          <input class="input-small" type="number" v-model.number="s.requestedQty" placeholder="件数" />
          <text class="btn-del" @click="removeSize(i)">删除</text>
        </view>
        <text class="section-hint">尺码：1=S 2=M 3=L 4=XL 5=2XL 6=3XL，须大于0</text>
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
        <text class="hint">件数≤阈值的扎会合并到同布同尺码的大扎，避免一扎只有1-2件</text>
      </view>

      <button class="btn-submit" :disabled="submitting" @click="submit">提交</button>
    </view>
    </view>
  </view>
</template>

<script>
import { getErrorMessage, request } from '@/utils/request.js'

export default {
  data() {
    return {
      // 表单字段说明：
      // customers 是当前新版多客户入口；customer/variantNumber/bedNumber 保留给旧接口兼容。
      // sizes 表示图纸单层每个尺码多少件；cloths 表示每条布有多少层/计划件数。
      form: {
        customer: '',
        variantNumber: '',
        bedNumber: null,
        clothNumber: '',
        demands: [{ size: null, demandQty: null, demandRatio: null }],
        customers: [{
          customerName: '',
          variantNumber: '',
          bedNumber: null,
          demands: [{ size: null, demandQty: null, demandRatio: null }],
        }],
        sizes: [{ size: null, requestedQty: null }],
        cloths: [{ clothIndex: 1, plannedPieces: null }],
      },
      mergeOptionIdx: 0,
      // 合并小扎阈值会传给后端 BundleGenerateService。
      // 例如选择“合并≤1件”时，1件小扎会尽量合并到同布同原尺码的大扎。
      mergeOptions: [
        { value: 0, label: '不合并' },
        { value: 1, label: '合并≤1件' },
        { value: 2, label: '合并≤2件' },
        { value: 3, label: '合并≤3件' },
      ],
      submitting: false,
    }
  },
  methods: {
    addCustomer() {
      this.form.customers.push({
        customerName: '',
        variantNumber: '',
        bedNumber: null,
        demands: [{ size: null, demandQty: null, demandRatio: null }],
      })
    },
    removeCustomer(i) {
      if (this.form.customers.length > 1) {
        this.form.customers.splice(i, 1)
      }
    },
    addCustomerDemand(customerIndex) {
      this.form.customers[customerIndex].demands.push({ size: null, demandQty: null, demandRatio: null })
    },
    removeCustomerDemand(customerIndex, demandIndex) {
      const list = this.form.customers[customerIndex].demands
      if (list.length > 1) {
        list.splice(demandIndex, 1)
      }
    },
    addSize() {
      this.form.sizes.push({ size: null, requestedQty: null })
    },
    removeSize(i) {
      if (this.form.sizes.length > 1) {
        this.form.sizes.splice(i, 1)
      }
    },
    addCloth() {
      const nextIndex = this.form.cloths.length + 1
      this.form.cloths.push({ clothIndex: nextIndex, plannedPieces: null })
    },
    removeCloth(i) {
      if (this.form.cloths.length > 1) {
        this.form.cloths.splice(i, 1)
      }
    },
    onMergeChange(e) {
      this.mergeOptionIdx = Number(e.detail.value) || 0
    },
    async submit() {
      const { customers, clothNumber, sizes, cloths } = this.form

      if (!clothNumber || !clothNumber.trim()) {
        uni.showToast({ title: '请输入布号', icon: 'none' })
        return
      }

      // 先把客户表单清洗成后端需要的结构。
      // 每个客户必须有：客户名、款号、至少一个尺码需求；床号可以不填，由后端按月自增。
      const validCustomers = customers.map((customer) => {
        const validDemands = (customer.demands || []).filter((d) => {
          const sz = d.size != null ? Number(d.size) : null
          if (sz == null || isNaN(sz) || sz <= 0) return false
          const qty = d.demandQty != null && d.demandQty !== '' ? Number(d.demandQty) : null
          const ratio = d.demandRatio != null && d.demandRatio !== '' ? Number(d.demandRatio) : null
          return (qty != null && !isNaN(qty) && qty > 0) || (ratio != null && !isNaN(ratio) && ratio > 0)
        })
        return {
          customerName: customer.customerName ? customer.customerName.trim() : '',
          variantNumber: customer.variantNumber ? customer.variantNumber.trim() : '',
          bedNumber: customer.bedNumber != null && customer.bedNumber !== '' ? Number(customer.bedNumber) : null,
          demands: validDemands,
        }
      }).filter((customer) => customer.customerName && customer.variantNumber && customer.demands.length)
      if (validCustomers.length !== customers.length) {
        uni.showToast({ title: '请完整填写每个客户的客户名、款号和需求', icon: 'none' })
        return
      }

      // 图纸尺码件数是算法基础：实际裁出 = 每条布层数 × 图纸单层尺码件数。
      const validSizes = sizes.filter((s) => {
        const sz = s.size != null ? Number(s.size) : null
        return sz != null && !isNaN(sz) && sz > 0 && s.requestedQty != null && s.requestedQty > 0
      })
      if (validSizes.length === 0) {
        uni.showToast({ title: '请至少添加一个图纸尺码及件数（尺码须填1-6的数字）', icon: 'none' })
        return
      }

      // 每条布的 plannedPieces 可以理解为这一条布能叠/裁出来的层数。
      const validCloths = cloths.filter((c) => c.plannedPieces != null && c.plannedPieces > 0)
      if (validCloths.length === 0) {
        uni.showToast({ title: '请至少添加一条布的生产件数', icon: 'none' })
        return
      }

      this.submitting = true
      try {
        const payloadCustomers = validCustomers.map((customer) => ({
          customerName: customer.customerName,
          variantNumber: customer.variantNumber,
          bedNumber: customer.bedNumber != null && !isNaN(Number(customer.bedNumber)) && Number(customer.bedNumber) > 0 ? Number(customer.bedNumber) : null,
          demands: customer.demands.map((d) => {
            const qty = d.demandQty != null && d.demandQty !== '' ? Number(d.demandQty) : null
            const ratio = d.demandRatio != null && d.demandRatio !== '' ? Number(d.demandRatio) : null
            return {
              size: Number(d.size),
              demandQty: qty != null && !isNaN(qty) && qty > 0 ? qty : null,
              demandRatio: ratio != null && !isNaN(ratio) && ratio > 0 ? ratio : null,
            }
          }),
        }))
        // 后端为了兼容单客户和多客户，会同时接收：
        // - demands：所有客户按尺码汇总后的总需求；
        // - customers：每个客户自己的需求，用于后续按客户归属切分。
        const aggregateDemands = this.aggregateDemands(payloadCustomers)
        const payload = {
          customer: payloadCustomers[0].customerName,
          variantNumber: payloadCustomers[0].variantNumber,
          bedNumber: payloadCustomers[0].bedNumber,
          clothNumber: clothNumber.trim(),
          demands: aggregateDemands,
          customers: payloadCustomers,
          sizes: validSizes.map((s) => ({
            size: Number(s.size),
            requestedQty: Number(s.requestedQty),
            actualQty: Number(s.requestedQty),
          })),
          cloths: validCloths.map((c) => ({
            clothIndex: Number(c.clothIndex),
            plannedPieces: Number(c.plannedPieces),
          })),
          mergeSmallThreshold: this.mergeOptions[this.mergeOptionIdx].value,
        }

        const res = await request({
          url: '/api/cut-sheets/create-and-generate',
          method: 'POST',
          data: payload,
        })

        if (res.code === 200) {
          const cutSheetId = res.data && res.data.id
          if (cutSheetId) {
            const threshold = this.mergeOptions[this.mergeOptionIdx].value
            // 详情页展示“合并小扎”文案时需要知道当时选择的阈值；
            // 后端真实数据已经生成完成，这里只是为前端展示做缓存。
            const allIds = Array.isArray(res.data.ids) && res.data.ids.length ? res.data.ids : [cutSheetId]
            allIds.forEach((id) => {
              uni.setStorageSync('mergeSmallThreshold:' + id, threshold)
            })
            if (res.data.ids && res.data.ids.length > 1) {
              uni.redirectTo({ url: '/pages/cutSheetList/index' })
            } else {
              uni.redirectTo({ url: '/pages/cutSheetResult/index?id=' + cutSheetId + '&from=create&mergeSmallThreshold=' + threshold })
            }
          } else {
            uni.showToast({ title: '录入成功' })
            setTimeout(() => uni.navigateBack(), 1500)
          }
        } else {
          uni.showToast({ title: res.message || '提交失败', icon: 'none' })
        }
      } catch (e) {
        const msg = getErrorMessage(e, '网络错误，请检查后端是否启动')
        uni.showToast({ title: msg, icon: 'none', duration: 2500 })
      } finally {
        this.submitting = false
      }
    },
    aggregateDemands(customers) {
      // 多客户同床算法先看整床总需求，所以前端也生成一份按尺码加总的 demands。
      // 真正的客户独立需求仍保存在 customers 里，不会丢。
      const map = {}
      customers.forEach((customer) => {
        customer.demands.forEach((d) => {
          const key = String(d.size)
          if (!map[key]) map[key] = { size: Number(d.size), demandQty: 0, demandRatio: 0 }
          if (d.demandQty != null) map[key].demandQty += Number(d.demandQty)
          if (d.demandRatio != null) map[key].demandRatio += Number(d.demandRatio)
        })
      })
      return Object.values(map)
        .sort((a, b) => a.size - b.size)
        .map((d) => ({
          size: d.size,
          demandQty: d.demandQty > 0 ? d.demandQty : null,
          demandRatio: d.demandRatio > 0 ? d.demandRatio : null,
        }))
    },
  },
}
</script>

<style>
.form-page {
  padding-bottom: 44rpx;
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

.input,
.picker-value {
  width: 100%;
  height: 76rpx;
  line-height: 76rpx;
  padding: 0 22rpx;
  font-size: 26rpx;
  color: var(--app-text);
  background: var(--app-surface-soft);
  border-radius: var(--app-radius-md);
  box-sizing: border-box;
}

.hint {
  display: block;
  margin-top: 10rpx;
  font-size: 22rpx;
  line-height: 1.5;
  color: var(--app-text-3);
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

.customer-card {
  padding: 20rpx;
  margin-bottom: 18rpx;
  background: #fbfcfe;
  border: 1rpx solid var(--app-border);
  border-radius: var(--app-radius-md);
}

.customer-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 18rpx;
}

.customer-title {
  font-size: 27rpx;
  font-weight: 700;
  color: var(--app-text);
}

.compact {
  margin-bottom: 18rpx;
}

.demand-add {
  display: inline-flex;
  margin-top: 6rpx;
}

.row {
  display: flex;
  align-items: center;
  gap: 12rpx;
  margin-bottom: 12rpx;
}

.row-header {
  margin-bottom: 8rpx;
  padding: 0 4rpx;
}

.row-header .cell {
  flex: 1;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.cell-placeholder {
  min-width: 68rpx;
}

.section-hint {
  display: block;
  font-size: 22rpx;
  line-height: 1.5;
  color: var(--app-text-3);
  margin-top: 8rpx;
}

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

.btn-del {
  flex-shrink: 0;
  min-width: 68rpx;
  font-size: 23rpx;
  color: var(--app-danger);
  text-align: center;
}

.btn-submit {
  margin-top: 8rpx;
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
</style>
