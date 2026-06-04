<template>
  <view class="app-page">
    <view class="app-shell">
      <view class="app-hero">
        <text class="app-title">分配管理</text>
        <text class="app-subtitle">选择待分配裁单，设置策略和员工范围，先看预分配结果，再提交到后端。</text>
      </view>

      <view class="app-panel selector-panel">
        <view class="panel-head">
          <view>
            <text class="app-section-title">裁单选择</text>
            <text class="app-section-desc">这里只显示当前仍可分配的裁单。</text>
          </view>
        </view>

        <template v-if="cutSheetOptions.length">
          <picker :range="cutSheetOptions" range-key="label" :value="cutSheetIndex" @change="onSheetChange">
            <view class="picker-box">
              <text class="picker-value picker-value-filled">{{ currentCutSheetLabel }}</text>
            </view>
          </picker>

          <view class="sheet-meta" v-if="currentCutSheet">
            <view class="sheet-meta-pill">
              <text class="sheet-meta-key">客户</text>
              <text class="sheet-meta-value">{{ currentCutSheet.customer }}</text>
            </view>
            <view class="sheet-meta-pill">
              <text class="sheet-meta-key">款号</text>
              <text class="sheet-meta-value">{{ currentCutSheet.variantNumber }}</text>
            </view>
            <view class="sheet-meta-pill">
              <text class="sheet-meta-key">床号</text>
              <text class="sheet-meta-value">{{ currentCutSheet.bedNumber }}</text>
            </view>
            <view class="sheet-meta-pill">
              <text class="sheet-meta-key">状态</text>
              <text class="sheet-meta-value">{{ stateText(currentCutSheet.state) }}</text>
            </view>
          </view>
        </template>

        <view v-else class="empty-inline">
          <text class="empty-inline-text">当前没有可分配裁单。</text>
        </view>
      </view>

      <view class="app-panel params-panel" v-if="context">
        <view class="panel-head">
          <view>
            <text class="app-section-title">分配参数</text>
            <text class="app-section-desc">先选分配方式，再设置允许误差和同扎人数上限。</text>
          </view>
        </view>

        <view class="mode-row">
          <view
            v-for="mode in modeOptions"
            :key="mode.value"
            :class="['mode-chip', assignMode === mode.value ? 'mode-chip-active' : '']"
            @tap="assignMode = mode.value; refreshSummary()"
          >{{ mode.label }}</view>
        </view>

        <view class="field-grid">
          <view class="field-card">
            <text class="field-label">允许误差</text>
            <view class="field-input-row">
              <input class="app-input field-input" type="number" v-model="allowedError" @blur="refreshSummary()" />
              <text class="field-suffix">件</text>
            </view>
          </view>
          <view class="field-card">
            <text class="field-label">同扎人数上限</text>
            <view class="field-input-row">
              <input class="app-input field-input" type="number" v-model="maxSplitPeoplePerBundle" />
              <text class="field-suffix">人</text>
            </view>
          </view>
        </view>
      </view>

      <view class="app-panel staff-panel" v-if="context">
        <view class="panel-head">
          <view>
            <text class="app-section-title">员工选择</text>
            <text class="app-section-desc">先按组勾选，再微调个人。手动目标模式下可直接录入每人目标件数。</text>
          </view>
        </view>

        <view class="group-row">
          <view
            :class="['group-chip', staffGroupFilter === 'ALL' ? 'group-chip-active' : '']"
            @tap="setStaffGroupFilter('ALL')"
          >
            全部（{{ staffs.length }}）
          </view>
          <view
            v-for="group in groupList"
            :key="group.name"
            :class="['group-chip', staffGroupFilter === group.name ? 'group-chip-active' : '']"
            @tap="setStaffGroupFilter(group.name)"
          >
            {{ group.name }}（{{ group.count }}）
          </view>
        </view>

        <view class="staff-toolbar">
          <input class="app-input staff-search-input" v-model.trim="staffKeyword" placeholder="按工号搜索" />
          <view class="toolbar-actions">
            <view class="toolbar-chip" @tap="selectFilteredStaffs">当前全选</view>
            <view class="toolbar-chip" @tap="clearFilteredStaffs">当前清空</view>
            <view class="toolbar-chip toolbar-chip-danger" @tap="clearAllSelected">清空已选</view>
          </view>
        </view>

        <view class="selected-panel" v-if="selectedStaffList.length">
          <view class="selected-head">
            <text class="selected-title">已选员工</text>
            <text class="selected-count">{{ selectedStaffList.length }} 人</text>
          </view>
          <view class="selected-list">
            <view class="selected-chip" v-for="staff in selectedStaffList" :key="'selected-' + staff.id" @tap="toggleStaff(staff.id)">
              工号{{ staff.workNum || '-' }}
            </view>
          </view>
        </view>

        <view class="staff-wrap">
          <view v-if="!visibleStaffs.length" class="empty-inline">
            <text class="empty-inline-text">{{ currentGroupLabel }}下没有符合条件的员工。</text>
          </view>
          <view
            v-for="staff in visibleStaffs"
            :key="staff.id"
            :class="['staff-chip', selectedStaffIds.includes(staff.id) ? 'staff-chip-active' : '']"
            @tap="toggleStaff(staff.id)"
          >
            <view class="staff-chip-info">
              <text class="staff-chip-main">工号{{ staff.workNum || '-' }}</text>
              <text class="staff-chip-sub">{{ staff.groupNum || '未分组' }} · 系数{{ formatFactor(staff.capacityFactor) }}</text>
            </view>
            <text :class="['staff-chip-mark', selectedStaffIds.includes(staff.id) ? 'staff-chip-mark-active' : '']">
              {{ selectedStaffIds.includes(staff.id) ? '已选' : '选择' }}
            </text>
          </view>
        </view>

        <view v-if="assignMode === 'MANUAL' && selectedStaffList.length" class="manual-wrap">
          <view class="manual-card" v-for="staff in selectedStaffList" :key="'manual-' + staff.id">
            <text class="manual-name">工号{{ staff.workNum || '-' }}</text>
            <input class="app-input manual-input" type="number" :value="manualTargets[staff.id] || ''" @input="onManualTargetInput(staff.id, $event.detail.value)" placeholder="目标件数" />
          </view>
        </view>

        <view class="action-block">
          <button class="app-btn-primary action-btn" @tap="generateAutoPreview">生成预分配</button>
          <text class="hint-text">预分配仅本地计算，点击“提交分配”才会写入后端。</text>
        </view>
      </view>

      <view class="app-panel summary-panel" v-if="staffSummary.length">
        <view class="panel-head">
          <view>
            <text class="app-section-title">分配概览</text>
            <text class="app-section-desc">先看目标、已分和偏差，确认是否还有未分配或超误差情况。</text>
          </view>
        </view>

        <view class="summary-list">
          <view class="summary-item" v-for="row in staffSummary" :key="'sum-' + row.staffId">
            <text class="summary-name">工号{{ row.workNum || '-' }}</text>
            <text class="summary-text">目标{{ row.targetPieces }} / 已分{{ row.assignedPieces }} / 偏差{{ row.deviation }}</text>
            <text :class="['summary-state', row.withinError ? 'summary-state-ok' : 'summary-state-warn']">{{ row.withinError ? '正常' : '超误差' }}</text>
          </view>
        </view>

        <view class="summary-total-row">
          <view class="summary-total-pill">总件数 {{ totalPieces }}</view>
          <view class="summary-total-pill">未分配 {{ unassignedPieces }}</view>
          <view class="summary-total-pill">多人同扎 {{ multiStaffBundleCount }} 扎</view>
        </view>

        <view v-if="warnings.length" class="warning-box">
          <text class="warning-item" v-for="(w, i) in warnings" :key="'w-' + i">{{ w }}</text>
        </view>
      </view>

      <view class="app-panel detail-panel" v-if="bundleRows.length">
        <view class="panel-head detail-head">
          <view>
            <text class="app-section-title">分配明细</text>
            <text class="app-section-desc">支持按扎直接调整，也可以切到按员工查看最终分配结果。</text>
          </view>
          <view class="view-tabs">
            <view :class="['view-tab', allocationViewMode === 'bundle' ? 'view-tab-active' : '']" @tap="allocationViewMode = 'bundle'">按扎调整</view>
            <view :class="['view-tab', allocationViewMode === 'staff' ? 'view-tab-active' : '']" @tap="allocationViewMode = 'staff'">按员工查看</view>
          </view>
        </view>

        <view v-if="allocationViewMode === 'bundle'">
          <view class="bundle-toolbar">
            <view class="bundle-toolbar-pills">
              <view class="summary-total-pill">当前页 {{ currentBundleRangeText }}</view>
              <view class="summary-total-pill">每页 {{ bundlesPerPage }} 扎</view>
            </view>
            <view class="bundle-pager">
              <view :class="['pager-chip', bundlePage <= 1 ? 'pager-chip-disabled' : '']" @tap="changeBundlePage(-1)">上一页</view>
              <view :class="['pager-chip', bundlePage >= bundlePageCount ? 'pager-chip-disabled' : '']" @tap="changeBundlePage(1)">下一页</view>
            </view>
          </view>

          <view class="bundle-list">
            <view class="bundle-card" v-for="row in pagedBundleRows" :key="'bundle-' + row.bundleId">
              <view class="bundle-head" @tap="toggleBundleExpand(row.bundleId)">
                <text class="bundle-title">扎{{ row.bundleNo }} · {{ sizeText(row.size) }} · {{ row.pieces }}件</text>
                <view class="bundle-head-right">
                  <text :class="['bundle-remain', rowRemaining(row) === 0 ? 'bundle-remain-ok' : 'bundle-remain-warn']">剩余 {{ rowRemaining(row) }}</text>
                  <text class="bundle-fold">{{ expandedBundleId === row.bundleId ? '收起' : '展开' }}</text>
                </view>
              </view>

              <view v-if="expandedBundleId === row.bundleId">
                <view class="assign-row" v-for="staff in selectedStaffList" :key="row.bundleId + '-' + staff.id">
                  <text class="assign-name">工号{{ staff.workNum || '-' }}</text>
                  <input class="app-input assign-input" type="number" :value="getRowAssign(row, staff.id)" @input="onRowAssignInput(row, staff.id, $event.detail.value)" />
                  <text class="assign-clear" @tap="clearRowStaff(row, staff.id)">清空</text>
                </view>

                <view class="quick-row" v-if="rowRemaining(row) > 0 && selectedStaffList.length">
                  <picker :range="selectedStaffList" range-key="workNum" :value="row.quickStaffIndex || 0" @change="onBundleQuickStaffChange(row, $event)">
                    <view class="picker-box picker-box-mini">
                      <text class="picker-value picker-value-filled">补给：工号{{ quickStaffWorkNum(row) }}</text>
                    </view>
                  </picker>
                  <button class="app-btn-secondary quick-btn" @tap="assignRemainingTo(row)">补齐剩余</button>
                </view>
              </view>
            </view>
          </view>
        </view>

        <view v-else class="staff-view-wrap">
          <view class="staff-focus-row" v-if="selectedStaffList.length">
            <picker :range="selectedStaffList" range-key="workNum" :value="focusStaffIndex" @change="onFocusStaffChange">
              <view class="picker-box">
                <text class="picker-value picker-value-filled">查看工号：{{ focusStaff ? focusStaff.workNum : '-' }}</text>
              </view>
            </picker>
            <view class="focus-total">已分 {{ focusStaffAssignedTotal }} 件</view>
          </view>

          <view v-if="!selectedStaffList.length" class="empty-inline">
            <text class="empty-inline-text">请先选择员工。</text>
          </view>
          <view v-else-if="!focusStaffAssignedRows.length" class="empty-inline">
            <text class="empty-inline-text">该员工当前无分配扎货。</text>
          </view>
          <view v-else class="staff-item-list">
            <view class="staff-item-row" v-for="row in focusStaffAssignedRows" :key="'focus-' + row.bundleId">
              <text class="staff-item-main">扎{{ row.bundleNo }} · {{ sizeText(row.size) }} · 分配{{ row.assignedPieces }}件</text>
              <text class="staff-item-sub" v-if="row.splitCount > 1">同扎{{ row.splitCount }}人（与{{ row.coWorkerText }}）</text>
            </view>
          </view>
        </view>

        <view class="action-block">
          <button class="app-btn-primary action-btn" @tap="submitCommit">提交分配</button>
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
      // 页面数据分成三块：裁单上下文、分配参数、预分配草稿。
      // 这里生成的预分配只存在前端，只有点击“提交分配”才会写入后端。
      cutSheets: [],
      cutSheetIndex: 0,
      context: null,
      assignMode: 'AVERAGE',
      modeOptions: [
        { value: 'AVERAGE', label: '平均分配' },
        { value: 'CAPACITY', label: '按能力分配' },
        { value: 'MANUAL', label: '手动目标' },
      ],
      selectedStaffIds: [],
      staffKeyword: '',
      staffGroupFilter: 'ALL',
      manualTargets: {},
      allowedError: '2',
      maxSplitPeoplePerBundle: '2',
      allocationViewMode: 'bundle',
      focusStaffId: '',
      expandedBundleId: '',
      bundlePage: 1,
      bundlesPerPage: 4,
      bundleRows: [],
      staffSummary: [],
      warnings: [],
      totalPieces: 0,
      unassignedPieces: 0,
      multiStaffBundleCount: 0,
    }
  },
  computed: {
    cutSheetOptions() {
      return this.cutSheets.map((item) => ({
        label: `${item.customer} · 款号${item.variantNumber} · 床号${item.bedNumber} · ${this.stateText(item.state)}`,
        value: item.id,
      }))
    },
    currentCutSheet() {
      if (!this.cutSheets.length) return null
      return this.cutSheets[this.cutSheetIndex] || null
    },
    currentCutSheetLabel() {
      if (!this.cutSheetOptions.length) return '暂无可分配裁单'
      return this.cutSheetOptions[this.cutSheetIndex].label
    },
    staffs() {
      return (this.context && this.context.staffs) ? this.context.staffs : []
    },
    selectedStaffList() {
      return this.staffs.filter((s) => this.selectedStaffIds.includes(s.id))
    },
    visibleStaffs() {
      return this.staffs.filter((s) => {
        const groupName = s.groupNum || '未分组'
        if (this.staffGroupFilter !== 'ALL' && groupName !== this.staffGroupFilter) return false
        const keyword = String(this.staffKeyword || '').trim()
        if (!keyword) return true
        return String(s.workNum || '').includes(keyword)
      })
    },
    focusStaff() {
      if (!this.selectedStaffList.length) return null
      const found = this.selectedStaffList.find((s) => s.id === this.focusStaffId)
      return found || this.selectedStaffList[0]
    },
    focusStaffIndex() {
      if (!this.selectedStaffList.length) return 0
      const idx = this.selectedStaffList.findIndex((s) => s.id === (this.focusStaff && this.focusStaff.id))
      return idx >= 0 ? idx : 0
    },
    focusStaffAssignedRows() {
      if (!this.focusStaff) return []
      const sid = this.focusStaff.id
      const staffMap = {}
      this.staffs.forEach((s) => {
        staffMap[s.id] = s.workNum || '-'
      })
      // “按员工查看”不是后端单独返回的数据，而是从每扎货的 assignments 反查出来。
      // 这样管理员手动调整某一扎后，按员工视图可以立刻同步显示。
      return this.bundleRows
        .map((row) => {
          const assignedPieces = Number((row.assignments && row.assignments[sid]) || 0)
          const participantIds = Object.keys(row.assignments || {}).filter((id) => Number(row.assignments[id]) > 0)
          const splitCount = Object.values(row.assignments || {}).filter((v) => Number(v) > 0).length
          const coWorkerText = participantIds
            .filter((id) => id !== sid)
            .map((id) => `工号${staffMap[id] || '-'}`)
            .join('、')
          return {
            bundleId: row.bundleId,
            bundleNo: row.bundleNo,
            size: row.size,
            clothIndex: row.clothIndex,
            assignedPieces,
            splitCount,
            coWorkerText,
          }
        })
        .filter((row) => row.assignedPieces > 0)
        .sort((a, b) => a.bundleNo - b.bundleNo)
    },
    focusStaffAssignedTotal() {
      return this.focusStaffAssignedRows.reduce((sum, row) => sum + row.assignedPieces, 0)
    },
    bundlePageCount() {
      return Math.max(1, Math.ceil(this.bundleRows.length / this.bundlesPerPage))
    },
    pagedBundleRows() {
      const start = (this.bundlePage - 1) * this.bundlesPerPage
      return this.bundleRows.slice(start, start + this.bundlesPerPage)
    },
    currentBundleRangeText() {
      if (!this.bundleRows.length) return '0 / 0'
      const start = (this.bundlePage - 1) * this.bundlesPerPage + 1
      const end = Math.min(this.bundleRows.length, start + this.bundlesPerPage - 1)
      return `${start}-${end} / ${this.bundleRows.length}`
    },
    groupList() {
      const map = {}
      this.staffs.forEach((s) => {
        const key = s.groupNum || '未分组'
        if (!map[key]) map[key] = 0
        map[key] += 1
      })
      return Object.keys(map).map((name) => ({ name, count: map[name] }))
    },
    currentGroupLabel() {
      return this.staffGroupFilter === 'ALL' ? '全部员工' : `第${this.staffGroupFilter}组`
    },
  },
  onLoad() {
    this.loadCutSheets()
  },
  onPullDownRefresh() {
    this.loadCutSheets().finally(() => uni.stopPullDownRefresh())
  },
  methods: {
    stateText(s) {
      if (s === 0) return '未分配'
      if (s === 1) return '已分配完'
      if (s === 2) return '已分配完'
      if (s === 3) return '已完成'
      return '未知'
    },
    sizeText(size) {
      const map = { 1: 'S', 2: 'M', 3: 'L', 4: 'XL', 5: '2XL', 6: '3XL' }
      return map[size] || (size + '码')
    },
    formatFactor(v) {
      const n = Number(v)
      return isNaN(n) ? '1' : String(n)
    },
    async loadCutSheets() {
      try {
        const res = await request({ url: '/api/cut-sheets?page=1&size=300', method: 'GET' })
        if (res.code === 200 && res.data) {
          const records = res.data.records || []
          this.cutSheets = records.filter((r) => r.state === 0)
          if (!this.cutSheets.length) {
            this.context = null
            return
          }
          if (this.cutSheetIndex >= this.cutSheets.length) this.cutSheetIndex = 0
          await this.loadContext()
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载裁单失败'), icon: 'none' })
      }
    },
    async onSheetChange(e) {
      this.cutSheetIndex = Number(e.detail.value) || 0
      await this.loadContext()
    },
    async loadContext() {
      const current = this.currentCutSheet
      if (!current || !current.id) return
      try {
        // context 接口一次性返回裁单、扎货、员工和已有分配。
        // 前端拿到完整上下文后，可以先做本地预分配和人工调整，避免每改一项都请求后端。
        const res = await request({ url: '/api/assign/cut-sheets/' + current.id + '/context', method: 'GET' })
        if (res.code !== 200 || !res.data) {
          uni.showToast({ title: res.message || '加载分配上下文失败', icon: 'none' })
          return
        }
        this.context = res.data
        this.totalPieces = Number(res.data.totalPieces || 0)
        this.staffKeyword = ''
        this.staffGroupFilter = 'ALL'
        this.bundlePage = 1
        this.expandedBundleId = ''
        this.selectedStaffIds = (res.data.assignedStaffIds && res.data.assignedStaffIds.length)
          ? res.data.assignedStaffIds.slice()
          : (res.data.staffs || []).map((s) => s.id)
        this.focusStaffId = this.selectedStaffIds[0] || ''
        this.manualTargets = {}
        this.selectedStaffIds.forEach((sid) => { this.manualTargets[sid] = '' })

        this.bundleRows = (res.data.bundles || []).map((b) => {
          const assignments = {}
          ;(b.assignments || []).forEach((a) => {
            const p = Number(a.pieces || 0)
            if (a.staffId && p > 0) assignments[a.staffId] = p
          })
          // bundleRows 是分配页的核心草稿结构：
          // pieces 是这一扎总件数，assignments 记录 staffId -> 已分配件数。
          return {
            bundleId: b.bundleId,
            bundleNo: b.bundleNo,
            size: b.size,
            pieces: Number(b.pieces || 0),
            clothIndex: b.clothIndex,
            customerId: b.customerId,
            assignments,
            quickStaffIndex: 0,
          }
        })

        const hasAssigned = this.bundleRows.some((r) => this.rowAssigned(r) > 0)
        if (!hasAssigned) {
          this.generateAutoPreview()
        } else {
          this.refreshSummary()
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '加载分配上下文失败'), icon: 'none' })
      }
    },
    toggleStaff(staffId) {
      if (this.selectedStaffIds.includes(staffId)) {
        this.selectedStaffIds = this.selectedStaffIds.filter((id) => id !== staffId)
      } else {
        this.selectedStaffIds = this.selectedStaffIds.concat(staffId)
      }
      this.afterSelectionChanged()
    },
    setStaffGroupFilter(groupName) {
      this.staffGroupFilter = groupName
    },
    selectFilteredStaffs() {
      const set = new Set(this.selectedStaffIds)
      this.visibleStaffs.forEach((staff) => set.add(staff.id))
      this.selectedStaffIds = Array.from(set)
      this.afterSelectionChanged()
    },
    clearFilteredStaffs() {
      const ids = new Set(this.visibleStaffs.map((staff) => staff.id))
      this.selectedStaffIds = this.selectedStaffIds.filter((id) => !ids.has(id))
      this.afterSelectionChanged()
    },
    clearAllSelected() {
      this.selectedStaffIds = []
      this.afterSelectionChanged()
    },
    afterSelectionChanged() {
      // 员工选择变化后，需要同步清理旧草稿：
      // 已取消选择的员工不能继续保留在任何扎货的分配明细里。
      if (!this.selectedStaffIds.includes(this.focusStaffId)) {
        this.focusStaffId = this.selectedStaffIds[0] || ''
      }
      this.selectedStaffIds.forEach((sid) => {
        if (this.manualTargets[sid] == null) this.manualTargets[sid] = ''
      })
      if (!this.selectedStaffIds.length) {
        this.bundleRows.forEach((row) => {
          row.assignments = {}
        })
      } else {
        this.bundleRows.forEach((row) => {
          Object.keys(row.assignments).forEach((sid) => {
            if (!this.selectedStaffIds.includes(sid)) delete row.assignments[sid]
          })
        })
      }
      this.refreshSummary()
    },
    onManualTargetInput(staffId, value) {
      this.manualTargets[staffId] = value
      this.refreshSummary()
    },
    calcTargets() {
      // 将“平均分配 / 按能力分配 / 手动目标”统一换算成 staffId -> 目标件数。
      // 后面的预分配算法只关心目标件数，不再区分目标来源。
      const targets = {}
      const list = this.selectedStaffList
      if (!list.length) return targets

      if (this.assignMode === 'MANUAL') {
        list.forEach((s) => {
          const n = Number(this.manualTargets[s.id] || 0)
          targets[s.id] = !isNaN(n) && n > 0 ? Math.floor(n) : 0
        })
        return targets
      }

      const weights = list.map((s) => {
        if (this.assignMode === 'AVERAGE') return 1
        const n = Number(s.capacityFactor)
        return (!isNaN(n) && n > 0) ? n : 1
      })
      const sumWeight = weights.reduce((a, b) => a + b, 0) || list.length
      const raws = list.map((s, idx) => ({
        staffId: s.id,
        raw: this.totalPieces * weights[idx] / sumWeight,
      }))
      // 目标值可能有小数：先向下取整，再按小数余数从大到小补齐。
      // 这样既保留比例分配的倾向，又保证所有员工目标件数之和等于总件数。
      raws.forEach((r) => { targets[r.staffId] = Math.floor(r.raw) })
      let remain = this.totalPieces - Object.values(targets).reduce((a, b) => a + b, 0)
      raws.sort((a, b) => (b.raw - Math.floor(b.raw)) - (a.raw - Math.floor(a.raw)))
      let i = 0
      while (remain > 0 && raws.length) {
        const staffId = raws[i % raws.length].staffId
        targets[staffId] = (targets[staffId] || 0) + 1
        remain--
        i++
      }
      return targets
    },
    generateAutoPreview() {
      // 预分配只负责给管理员一个可调整的初稿，不直接落库。
      // 提交时前端和后端都会重新校验误差、未分配和同扎跨组问题。
      if (!this.currentCutSheet || this.currentCutSheet.state !== 0) {
        uni.showToast({ title: '当前裁单状态不可分配', icon: 'none' })
        return
      }
      if (!this.bundleRows.length) {
        uni.showToast({ title: '暂无可分配扎货', icon: 'none' })
        return
      }
      if (!this.selectedStaffList.length) {
        uni.showToast({ title: '请至少选择一名员工', icon: 'none' })
        return
      }
      const targets = this.calcTargets()
      const current = {}
      this.selectedStaffIds.forEach((sid) => { current[sid] = 0 })

      const rows = this.bundleRows.map((r) => ({
        ...r,
        assignments: {},
      }))
      // 初始策略：优先处理大扎，并把整扎给当前“目标缺口”最大的员工。
      // 这样可以尽量减少拆扎，同时先获得一个大致公平的分配结果。
      const sorted = rows.slice().sort((a, b) => b.pieces - a.pieces)
      sorted.forEach((row) => {
        let best = this.selectedStaffIds[0]
        let bestNeed = -Infinity
        this.selectedStaffIds.forEach((sid) => {
          const need = (targets[sid] || 0) - (current[sid] || 0)
          if (need > bestNeed) {
            bestNeed = need
            best = sid
          } else if (need === bestNeed && (current[sid] || 0) < (current[best] || 0)) {
            best = sid
          }
        })
        row.assignments[best] = row.pieces
        current[best] = (current[best] || 0) + row.pieces
      })

      const err = Math.max(0, parseInt(this.allowedError, 10) || 0)
      const maxSplit = Math.max(1, parseInt(this.maxSplitPeoplePerBundle, 10) || 2)
      // 第一轮只移动整扎，第二轮才在必要时有限拆扎。
      // 这个顺序是为了贴合现场操作：整扎交接最省事，拆同一扎给多人只是兜底手段。
      this.optimizeWholeBundleAssignments(rows, targets, err)
      if (maxSplit > 1) {
        this.optimizeByLimitedSplit(rows, targets, err, maxSplit)
      }

      this.bundleRows = rows
      this.bundlePage = 1
      this.expandedBundleId = rows[0] ? rows[0].bundleId : ''
      this.refreshSummary(targets)
      const overCount = this.staffSummary.filter((s) => !s.withinError).length
      if (overCount > 0) {
        uni.showToast({ title: '预分配完成（存在超误差）', icon: 'none', duration: 2200 })
      } else {
        uni.showToast({ title: '预分配成功', icon: 'success' })
      }
    },
    buildAssignedMap(rows) {
      const assignedMap = {}
      this.selectedStaffIds.forEach((sid) => { assignedMap[sid] = 0 })
      rows.forEach((row) => {
        Object.keys(row.assignments || {}).forEach((sid) => {
          if (!this.selectedStaffIds.includes(sid)) return
          assignedMap[sid] = (assignedMap[sid] || 0) + (Number(row.assignments[sid]) || 0)
        })
      })
      return assignedMap
    },
    evaluateAssignmentScore(rows, targets, err) {
      // 分配结果的评分规则：
      // 先看超误差人数，再看多人同扎数量，最后看最大偏差和总偏差。
      // 这样算法会优先把结果拉回允许误差范围，同时尽量减少拆扎。
      const assignedMap = this.buildAssignedMap(rows)
      let violationCount = 0
      let maxDeviation = 0
      let sumDeviation = 0
      this.selectedStaffIds.forEach((sid) => {
        const dev = Math.abs((assignedMap[sid] || 0) - (targets[sid] || 0))
        if (dev > err) violationCount++
        if (dev > maxDeviation) maxDeviation = dev
        sumDeviation += dev
      })
      let multiStaffCount = 0
      rows.forEach((row) => {
        const c = Object.values(row.assignments || {}).filter((v) => Number(v) > 0).length
        if (c > 1) multiStaffCount++
      })
      return { violationCount, maxDeviation, sumDeviation, multiStaffCount }
    },
    isBetterScore(a, b) {
      if (a.violationCount !== b.violationCount) return a.violationCount < b.violationCount
      if (a.multiStaffCount !== b.multiStaffCount) return a.multiStaffCount < b.multiStaffCount
      if (a.maxDeviation !== b.maxDeviation) return a.maxDeviation < b.maxDeviation
      return a.sumDeviation < b.sumDeviation
    },
    optimizeWholeBundleAssignments(rows, targets, err) {
      // 整扎局部优化：尝试把某一整扎从超目标员工移动给缺目标员工。
      // 只有评分变好才真正移动，避免为了调整一处导致整体更差。
      let currentScore = this.evaluateAssignmentScore(rows, targets, err)
      let guard = 0
      while (guard < 80) {
        guard++
        let bestMove = null
        let bestScore = currentScore
        const assignedMap = this.buildAssignedMap(rows)
        const overStaff = this.selectedStaffIds.filter((sid) => (assignedMap[sid] || 0) > (targets[sid] || 0))
        const underStaff = this.selectedStaffIds.filter((sid) => (assignedMap[sid] || 0) < (targets[sid] || 0))
        if (!overStaff.length || !underStaff.length) break

        rows.forEach((row, idx) => {
          const entries = Object.entries(row.assignments || {}).filter(([, v]) => Number(v) > 0)
          if (entries.length !== 1) return
          const fromStaff = entries[0][0]
          const fromPieces = Number(entries[0][1]) || 0
          if (fromPieces <= 0 || !overStaff.includes(fromStaff)) return
          underStaff.forEach((toStaff) => {
            if (toStaff === fromStaff) return
            const testRows = rows.map((r) => ({ ...r, assignments: { ...(r.assignments || {}) } }))
            testRows[idx].assignments[fromStaff] = 0
            testRows[idx].assignments[toStaff] = fromPieces
            const score = this.evaluateAssignmentScore(testRows, targets, err)
            if (this.isBetterScore(score, bestScore)) {
              bestScore = score
              bestMove = { idx, fromStaff, toStaff, pieces: fromPieces }
            }
          })
        })
        if (!bestMove) break
        rows[bestMove.idx].assignments[bestMove.fromStaff] = 0
        rows[bestMove.idx].assignments[bestMove.toStaff] = bestMove.pieces
        currentScore = bestScore
      }
    },
    optimizeByLimitedSplit(rows, targets, err, maxSplit) {
      // 有限拆扎优化：当整扎移动仍无法进入误差范围时，才转移部分件数。
      // 拆扎仍受 maxSplit 限制，并且同一扎被多人分时必须属于同一组。
      let currentScore = this.evaluateAssignmentScore(rows, targets, err)
      let guard = 0
      while (guard < 220) {
        guard++
        let bestMove = null
        let bestScore = currentScore
        const assignedMap = this.buildAssignedMap(rows)
        const overStaff = this.selectedStaffIds.filter((sid) => {
          const upper = (targets[sid] || 0) + err
          return (assignedMap[sid] || 0) > upper
        })
        if (!overStaff.length) break

        for (let k = 0; k < rows.length; k++) {
          const row = rows[k]
          const splitCount = Object.values(row.assignments || {}).filter((v) => Number(v) > 0).length
          for (let i = 0; i < overStaff.length; i++) {
            const fromStaff = overStaff[i]
            const fromPieces = Number((row.assignments && row.assignments[fromStaff]) || 0)
            if (fromPieces <= 1) continue

            for (let j = 0; j < this.selectedStaffIds.length; j++) {
              const toStaff = this.selectedStaffIds[j]
              if (toStaff === fromStaff) continue
              if (!this.canAssignStaffToRow(row, toStaff)) continue
              const hasTo = Number((row.assignments && row.assignments[toStaff]) || 0) > 0
              if (!hasTo && splitCount >= maxSplit) continue

              const toUpper = (targets[toStaff] || 0) + err
              const toAssigned = assignedMap[toStaff] || 0
              const headroomByUpper = Math.max(0, toUpper - toAssigned)
              const fromUpper = (targets[fromStaff] || 0) + err
              const fromAssigned = assignedMap[fromStaff] || 0
              const mustMove = Math.max(0, fromAssigned - fromUpper)
              const byAvailable = fromPieces - 1

              const candidates = []
              if (mustMove > 0) candidates.push(Math.min(byAvailable, mustMove))
              if (headroomByUpper > 0) candidates.push(Math.min(byAvailable, headroomByUpper))
              candidates.push(1)

              for (let c = 0; c < candidates.length; c++) {
                const transfer = Number(candidates[c]) || 0
                if (transfer <= 0 || transfer > byAvailable) continue
                const testRows = rows.map((r) => ({ ...r, assignments: { ...(r.assignments || {}) } }))
                const oldFrom = Number((testRows[k].assignments && testRows[k].assignments[fromStaff]) || 0)
                if (oldFrom <= transfer) continue
                testRows[k].assignments[fromStaff] = oldFrom - transfer
                testRows[k].assignments[toStaff] = (Number(testRows[k].assignments[toStaff]) || 0) + transfer
                const score = this.evaluateAssignmentScore(testRows, targets, err)
                if (this.isBetterScore(score, bestScore)) {
                  bestScore = score
                  bestMove = { k, fromStaff, toStaff, transfer }
                }
              }
            }
          }
        }

        if (!bestMove) break
        const old = Number((rows[bestMove.k].assignments[bestMove.fromStaff]) || 0)
        rows[bestMove.k].assignments[bestMove.fromStaff] = old - bestMove.transfer
        rows[bestMove.k].assignments[bestMove.toStaff] = (Number(rows[bestMove.k].assignments[bestMove.toStaff]) || 0) + bestMove.transfer
        currentScore = bestScore
      }
    },
    rowAssigned(row) {
      return Object.values(row.assignments || {}).reduce((sum, v) => sum + (Number(v) || 0), 0)
    },
    toggleBundleExpand(bundleId) {
      this.expandedBundleId = this.expandedBundleId === bundleId ? '' : bundleId
    },
    changeBundlePage(step) {
      const next = this.bundlePage + Number(step || 0)
      if (next < 1 || next > this.bundlePageCount) return
      this.bundlePage = next
      this.expandedBundleId = ''
    },
    rowRemaining(row) {
      return Math.max(0, (Number(row.pieces) || 0) - this.rowAssigned(row))
    },
    getRowAssign(row, staffId) {
      return row.assignments && row.assignments[staffId] != null ? String(row.assignments[staffId]) : ''
    },
    onRowAssignInput(row, staffId, value) {
      // 手动调整某一员工在某一扎中的件数。
      // 这里立即做同组校验，后端提交时还会再校验一次，防止绕过前端。
      let num = parseInt(value, 10)
      if (isNaN(num) || num < 0) num = 0
      if (num > 0 && !this.canAssignStaffToRow(row, staffId)) {
        uni.showToast({ title: '同一扎货只能分配给同一组员工', icon: 'none' })
        return
      }
      row.assignments[staffId] = num
      this.refreshSummary()
    },
    clearRowStaff(row, staffId) {
      row.assignments[staffId] = 0
      this.refreshSummary()
    },
    onBundleQuickStaffChange(row, e) {
      row.quickStaffIndex = Number(e.detail.value) || 0
    },
    onFocusStaffChange(e) {
      const idx = Number(e.detail.value) || 0
      const staff = this.selectedStaffList[idx]
      this.focusStaffId = staff ? staff.id : ''
    },
    quickStaffWorkNum(row) {
      const list = this.selectedStaffList
      if (!list.length) return '-'
      const idx = row.quickStaffIndex || 0
      return list[idx] ? (list[idx].workNum || '-') : (list[0].workNum || '-')
    },
    assignRemainingTo(row) {
      // “分配剩余”用于人工调整时把某一扎未分完的部分快速给指定员工。
      // 如果这一扎已经分给其他组员工，则不能再分给当前员工。
      const remain = this.rowRemaining(row)
      if (remain <= 0) return
      const list = this.selectedStaffList
      if (!list.length) return
      const idx = row.quickStaffIndex || 0
      const staff = list[idx] || list[0]
      if (!staff) return
      if (!this.canAssignStaffToRow(row, staff.id)) {
        uni.showToast({ title: '同一扎货只能分配给同一组员工', icon: 'none' })
        return
      }
      row.assignments[staff.id] = (Number(row.assignments[staff.id]) || 0) + remain
      this.refreshSummary()
    },
    staffGroupById(staffId) {
      const found = this.staffs.find((s) => s.id === staffId)
      return (found && found.groupNum) ? String(found.groupNum) : '未分组'
    },
    canAssignStaffToRow(row, staffId) {
      // 业务规则：同一扎货可以多人共同完成，但共同完成的人必须属于同一组。
      // 不同组共同分同一扎，后续现场交接和统计会变得混乱。
      const sid = String(staffId || '')
      if (!sid) return false
      const groups = new Set()
      Object.keys(row.assignments || {}).forEach((id) => {
        const v = Number(row.assignments[id]) || 0
        if (v > 0 && id !== sid) groups.add(this.staffGroupById(id))
      })
      if (groups.size === 0) return true
      return groups.has(this.staffGroupById(sid))
    },
    bundleHasCrossGroup(row) {
      const groups = new Set()
      Object.keys(row.assignments || {}).forEach((id) => {
        const v = Number(row.assignments[id]) || 0
        if (v > 0) groups.add(this.staffGroupById(id))
      })
      return groups.size > 1
    },
    refreshSummary(targetsInput) {
      // 汇总当前草稿：每个员工实际分到多少、是否超误差、还有多少未分配。
      // 这个方法是页面提示、提交校验和“按员工查看”切换后的统一数据来源。
      if (!this.context) return
      const targets = targetsInput || this.calcTargets()
      const err = Math.max(0, parseInt(this.allowedError, 10) || 0)
      const assignedMap = {}
      this.selectedStaffIds.forEach((sid) => { assignedMap[sid] = 0 })
      let unassigned = 0
      let multiCount = 0

      this.bundleRows.forEach((row) => {
        let nonZeroStaff = 0
        let assignedInRow = 0
        Object.keys(row.assignments || {}).forEach((sid) => {
          if (!this.selectedStaffIds.includes(sid)) return
          const n = Number(row.assignments[sid]) || 0
          if (n > 0) {
            nonZeroStaff++
            assignedMap[sid] = (assignedMap[sid] || 0) + n
          }
          assignedInRow += n
        })
        if (nonZeroStaff > 1) multiCount++
        unassigned += Math.max(0, (Number(row.pieces) || 0) - assignedInRow)
      })

      this.staffSummary = this.selectedStaffList.map((staff) => {
        const target = Number(targets[staff.id] || 0)
        const actual = Number(assignedMap[staff.id] || 0)
        const deviation = actual - target
        return {
          staffId: staff.id,
          workNum: staff.workNum,
          targetPieces: target,
          assignedPieces: actual,
          deviation,
          withinError: Math.abs(deviation) <= err,
        }
      })
      this.unassignedPieces = unassigned
      this.multiStaffBundleCount = multiCount

      const warnings = []
      if (this.assignMode === 'MANUAL') {
        const manualSum = this.selectedStaffIds.reduce((sum, sid) => sum + (parseInt(this.manualTargets[sid], 10) || 0), 0)
        if (manualSum !== this.totalPieces) {
          warnings.push('手动目标总和为 ' + manualSum + '，与总件数 ' + this.totalPieces + ' 不一致')
        }
      }
      const over = this.staffSummary.filter((s) => !s.withinError)
      if (over.length) warnings.push('存在 ' + over.length + ' 名员工超出允许误差')
      if (unassigned > 0) warnings.push('还有 ' + unassigned + ' 件未分配')
      const crossGroupCount = this.bundleRows.filter((row) => this.bundleHasCrossGroup(row)).length
      if (crossGroupCount > 0) warnings.push('存在 ' + crossGroupCount + ' 扎跨组分配，不符合规则')
      this.warnings = warnings
    },
    async submitCommit() {
      // 提交分配是正式写库动作。前端先做一次可见校验，后端仍会以数据库数据再兜底校验。
      if (!this.currentCutSheet || !this.currentCutSheet.id) return
      if (this.currentCutSheet.state !== 0) {
        uni.showToast({ title: '当前裁单状态不可提交分配', icon: 'none' })
        return
      }
      if (!this.selectedStaffIds.length) {
        uni.showToast({ title: '请先选择员工', icon: 'none' })
        return
      }
      this.refreshSummary()
      // 超误差只作为管理员判断分配是否公平的提示，不再作为提交硬限制。
      // 因为整扎优先时某些裁单天然很难落入误差范围，强制拦截反而会卡住现场分配。
      const crossGroupCount = this.bundleRows.filter((row) => this.bundleHasCrossGroup(row)).length
      if (crossGroupCount > 0) {
        uni.showToast({ title: '存在跨组同扎分配，请先调整', icon: 'none', duration: 2800 })
        return
      }
      if (this.unassignedPieces > 0) {
        uni.showToast({ title: '还有未分配件数，请先补齐', icon: 'none', duration: 2800 })
        return
      }
      const targets = this.calcTargets()

      const allocations = this.bundleRows.map((row) => {
        const assignments = []
        Object.keys(row.assignments || {}).forEach((sid) => {
          const pieces = Number(row.assignments[sid]) || 0
          if (pieces > 0) assignments.push({ staffId: sid, pieces })
        })
        return {
          bundleId: row.bundleId,
          assignments,
        }
      })

      try {
        // 后端会删除旧分配并重建 staff_task / staff_task_item，
        // 同时把裁单状态从“未分配”推进到“已分配完”。
        const res = await request({
          url: '/api/assign/cut-sheets/' + this.currentCutSheet.id + '/commit',
          method: 'POST',
          data: {
            maxSplitPeoplePerBundle: parseInt(this.maxSplitPeoplePerBundle, 10) || 2,
            allowedError: Math.max(0, parseInt(this.allowedError, 10) || 0),
            selectedStaffIds: this.selectedStaffIds,
            targetByStaff: targets,
            allocations,
          },
        })
        if (res.code === 200) {
          uni.showToast({ title: res.message || '提交成功' })
          await this.loadCutSheets()
        } else {
          uni.showToast({ title: res.message || '提交失败', icon: 'none', duration: 3000 })
        }
      } catch (e) {
        uni.showToast({ title: getErrorMessage(e, '提交失败'), icon: 'none', duration: 3000 })
      }
    },
  },
}
</script>

<style>
.selector-panel,
.params-panel,
.staff-panel,
.summary-panel,
.detail-panel {
  padding: 28rpx;
}

.panel-head {
  margin-bottom: 20rpx;
}

.detail-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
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

.picker-box-mini {
  min-height: 76rpx;
}

.picker-value {
  font-size: 27rpx;
  color: #a4acb9;
}

.picker-value-filled {
  color: var(--app-text);
  font-weight: 600;
}

.sheet-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 18rpx;
}

.sheet-meta-pill {
  display: inline-flex;
  align-items: center;
  gap: 10rpx;
  min-height: 54rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  background: #f7f9fc;
}

.sheet-meta-key {
  font-size: 22rpx;
  color: var(--app-text-3);
}

.sheet-meta-value {
  font-size: 24rpx;
  font-weight: 600;
  color: var(--app-text);
}

.empty-inline {
  padding: 8rpx 0 2rpx;
}

.empty-inline-text {
  font-size: 24rpx;
  color: var(--app-text-3);
}

.mode-row,
.group-row,
.view-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
}

.mode-chip,
.group-chip,
.view-tab {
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

.mode-chip-active,
.view-tab-active {
  background: var(--app-primary-soft);
  color: var(--app-primary);
}

.group-chip {
  background: #eef5ff;
  color: var(--app-primary);
}

.group-chip-active {
  background: linear-gradient(135deg, var(--app-primary) 0%, var(--app-primary-strong) 100%);
  color: #ffffff;
  box-shadow: 0 10rpx 24rpx rgba(22, 119, 255, 0.16);
}

.field-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16rpx;
  margin-top: 18rpx;
}

.field-card,
.manual-card {
  padding: 20rpx;
  border-radius: 20rpx;
  background: var(--app-surface-soft);
}

.field-label {
  display: block;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.field-input-row {
  display: flex;
  align-items: center;
  gap: 12rpx;
  margin-top: 10rpx;
}

.field-input {
  flex: 1;
}

.field-suffix {
  font-size: 24rpx;
  color: var(--app-text-3);
}

.staff-toolbar {
  margin-top: 16rpx;
}

.staff-search-input {
  width: 100%;
}

.toolbar-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 14rpx;
}

.toolbar-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 56rpx;
  padding: 0 22rpx;
  border-radius: 999rpx;
  background: #f2f5f9;
  color: var(--app-text-2);
  font-size: 23rpx;
  font-weight: 600;
}

.toolbar-chip-danger {
  background: #fff2f0;
  color: var(--app-danger);
}

.selected-panel {
  margin-top: 16rpx;
  padding: 18rpx 20rpx;
  border-radius: 20rpx;
  background: #f8fbff;
  border: 1rpx solid rgba(22, 119, 255, 0.1);
}

.selected-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12rpx;
}

.selected-title {
  font-size: 24rpx;
  font-weight: 700;
  color: var(--app-text);
}

.selected-count {
  font-size: 22rpx;
  color: var(--app-primary);
  font-weight: 600;
}

.selected-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10rpx;
  margin-top: 14rpx;
}

.selected-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 48rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  background: var(--app-primary-soft);
  color: var(--app-primary);
  font-size: 22rpx;
  font-weight: 700;
}

.staff-wrap {
  display: flex;
  flex-direction: column;
  gap: 12rpx;
  margin-top: 16rpx;
}

.staff-chip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16rpx;
  padding: 18rpx 20rpx;
  border-radius: 20rpx;
  background: #f3f6fa;
}

.staff-chip-active {
  background: var(--app-primary-soft);
}

.staff-chip-info {
  min-width: 0;
  flex: 1;
}

.staff-chip-main {
  display: block;
  font-size: 26rpx;
  font-weight: 700;
  color: var(--app-text);
}

.staff-chip-sub {
  display: block;
  margin-top: 8rpx;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.staff-chip-mark {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 92rpx;
  min-height: 48rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  background: #ffffff;
  color: var(--app-text-3);
  font-size: 22rpx;
  font-weight: 700;
}

.staff-chip-mark-active {
  background: var(--app-primary);
  color: #ffffff;
}

.manual-wrap {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14rpx;
  margin-top: 16rpx;
}

.manual-name {
  display: block;
  margin-bottom: 10rpx;
  font-size: 24rpx;
  font-weight: 600;
  color: var(--app-text);
}

.manual-input {
  width: 100%;
}

.action-block {
  margin-top: 20rpx;
}

.action-btn {
  width: 100%;
}

.hint-text {
  display: block;
  margin-top: 10rpx;
  font-size: 22rpx;
  color: var(--app-text-3);
}

.summary-list {
  display: flex;
  flex-direction: column;
  gap: 12rpx;
}

.summary-item {
  display: flex;
  align-items: center;
  gap: 12rpx;
  padding: 16rpx 18rpx;
  border-radius: 18rpx;
  background: var(--app-surface-soft);
}

.summary-name {
  width: 150rpx;
  flex-shrink: 0;
  font-size: 24rpx;
  font-weight: 700;
  color: var(--app-text);
}

.summary-text {
  flex: 1;
  font-size: 24rpx;
  color: var(--app-text-2);
}

.summary-state {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 48rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  font-size: 22rpx;
  font-weight: 700;
}

.summary-state-ok {
  background: #edf9e8;
  color: #389e0d;
}

.summary-state-warn {
  background: #fff7e6;
  color: #d46b08;
}

.summary-total-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12rpx;
  margin-top: 18rpx;
}

.summary-total-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 54rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  background: #f7f9fc;
  font-size: 23rpx;
  color: var(--app-text-2);
}

.warning-box {
  margin-top: 18rpx;
  padding: 18rpx 20rpx;
  border-radius: 18rpx;
  background: #fff7e6;
}

.warning-item {
  display: block;
  font-size: 22rpx;
  line-height: 1.6;
  color: #d46b08;
}

.warning-item + .warning-item {
  margin-top: 6rpx;
}

.bundle-list {
  display: flex;
  flex-direction: column;
  gap: 16rpx;
}

.bundle-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14rpx;
  margin-bottom: 16rpx;
  flex-wrap: wrap;
}

.bundle-toolbar-pills,
.bundle-pager {
  display: flex;
  gap: 12rpx;
  flex-wrap: wrap;
}

.pager-chip {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 54rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  background: var(--app-primary-soft);
  color: var(--app-primary);
  font-size: 23rpx;
  font-weight: 700;
}

.pager-chip-disabled {
  background: #f2f5f9;
  color: var(--app-text-3);
}

.bundle-card {
  padding: 20rpx;
  border-radius: 20rpx;
  background: var(--app-surface-soft);
}

.bundle-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12rpx;
  margin-bottom: 4rpx;
}

.bundle-title {
  font-size: 26rpx;
  font-weight: 700;
  color: var(--app-text);
}

.bundle-head-right {
  display: flex;
  align-items: center;
  gap: 12rpx;
}

.bundle-remain {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 48rpx;
  padding: 0 16rpx;
  border-radius: 999rpx;
  font-size: 22rpx;
  font-weight: 700;
}

.bundle-remain-ok {
  background: #edf9e8;
  color: #389e0d;
}

.bundle-remain-warn {
  background: #fff7e6;
  color: #d46b08;
}

.bundle-fold {
  font-size: 23rpx;
  font-weight: 600;
  color: var(--app-primary);
}

.assign-row {
  display: grid;
  grid-template-columns: 170rpx 1fr auto;
  gap: 12rpx;
  align-items: center;
}

.assign-row + .assign-row {
  margin-top: 10rpx;
}

.assign-name {
  font-size: 23rpx;
  color: var(--app-text-2);
}

.assign-input {
  width: 100%;
}

.assign-clear {
  font-size: 23rpx;
  font-weight: 600;
  color: var(--app-primary);
}

.quick-row {
  display: flex;
  gap: 12rpx;
  margin-top: 14rpx;
}

.quick-btn {
  width: 220rpx;
}

.staff-view-wrap {
  padding-top: 4rpx;
}

.staff-focus-row {
  display: flex;
  gap: 14rpx;
  align-items: center;
  margin-bottom: 16rpx;
}

.focus-total {
  flex-shrink: 0;
  min-height: 54rpx;
  padding: 0 18rpx;
  border-radius: 999rpx;
  background: #f7f9fc;
  display: inline-flex;
  align-items: center;
  font-size: 23rpx;
  color: var(--app-text-2);
}

.staff-item-list {
  display: flex;
  flex-direction: column;
  gap: 12rpx;
}

.staff-item-row {
  padding: 16rpx 18rpx;
  border-radius: 18rpx;
  background: var(--app-surface-soft);
}

.staff-item-main {
  display: block;
  font-size: 25rpx;
  font-weight: 600;
  color: var(--app-text);
}

.staff-item-sub {
  display: block;
  margin-top: 8rpx;
  font-size: 22rpx;
  color: var(--app-text-3);
}
</style>
