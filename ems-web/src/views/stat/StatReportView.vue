<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { fetchFaultStat, fetchPartsStat, fetchWorkloadStat } from '@/api/stat'
import { fetchDepartments } from '@/api/system'
import { fetchCategoryTree } from '@/api/equipment'
import type { Department } from '@/types/system'
import type { CategoryNode } from '@/types/equipment'
import type { FaultDimension, FaultRow, FaultStat, PartsRow, PartsStat, WorkloadRow } from '@/types/stat'

type TabKey = 'fault' | 'workload' | 'parts'

const activeTab = ref<TabKey>('fault')
const loading = ref(false)

const departments = ref<Department[]>([])
const categories = ref<{ id: number; name: string }[]>([])

function daysAgo(days: number): string {
  const date = new Date()
  date.setDate(date.getDate() - days)
  return toDateString(date)
}

function toDateString(date: Date): string {
  const y = date.getFullYear()
  const m = `${date.getMonth() + 1}`.padStart(2, '0')
  const d = `${date.getDate()}`.padStart(2, '0')
  return `${y}-${m}-${d}`
}

/** 三页签共用同一套筛选条件（《05》§3.9） */
const filters = reactive({
  dateRange: [daysAgo(29), toDateString(new Date())] as string[],
  deptId: undefined as number | undefined,
  categoryId: undefined as number | undefined,
  dimension: 'EQUIPMENT' as FaultDimension
})

const faultStat = ref<FaultStat>({
  summary: {
    faultCount: 0,
    equipmentCount: 0,
    faultRate: null,
    totalDowntimeMinutes: 0,
    mttrHours: null,
    mtbfHours: null,
    responseHours: null
  },
  rows: []
})
const workloadRows = ref<WorkloadRow[]>([])
const partsStat = ref<PartsStat>({ summary: { totalQuantity: 0, totalAmount: 0, shortageOrderCount: 0 }, rows: [] })

const faultFiltered = computed(() => faultStat.value.summary.faultCount > 0)

function baseQuery() {
  return {
    startDate: filters.dateRange?.[0],
    endDate: filters.dateRange?.[1],
    deptId: filters.deptId,
    categoryId: filters.categoryId
  }
}

function dash(value: number | null | undefined, digits = 1, suffix = ''): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '—'
  }
  return `${Number(value).toFixed(digits)}${suffix}`
}

async function loadFault() {
  faultStat.value = await fetchFaultStat({ ...baseQuery(), dimension: filters.dimension })
}

async function loadWorkload() {
  workloadRows.value = await fetchWorkloadStat(baseQuery())
}

async function loadParts() {
  partsStat.value = await fetchPartsStat(baseQuery())
}

async function loadCurrent() {
  loading.value = true
  try {
    if (activeTab.value === 'fault') {
      await loadFault()
    } else if (activeTab.value === 'workload') {
      await loadWorkload()
    } else {
      await loadParts()
    }
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.dateRange = [daysAgo(29), toDateString(new Date())]
  filters.deptId = undefined
  filters.categoryId = undefined
  filters.dimension = 'EQUIPMENT'
  void loadCurrent()
}

watch(activeTab, () => void loadCurrent())

function flattenCategories(nodes: CategoryNode[], depth = 0): { id: number; name: string }[] {
  return nodes.flatMap((node) => [
    { id: node.id, name: `${'　'.repeat(depth)}${node.name}` },
    ...flattenCategories(node.children ?? [], depth + 1)
  ])
}

function exportCsv() {
  const stamp = `${filters.dateRange?.[0]}_${filters.dateRange?.[1]}`
  if (activeTab.value === 'fault') {
    const header = ['维度名称', '编码', '故障次数', '故障率(次/台)', '停机分钟', 'MTBF(小时)', 'MTTR(小时)', '响应时长(小时)']
    const body = faultStat.value.rows.map((row) => [
      row.dimensionName,
      row.dimensionCode,
      row.faultCount,
      dash(row.faultRate, 2),
      row.downtimeMinutes,
      dash(row.mtbfHours),
      dash(row.mttrHours),
      dash(row.responseHours)
    ])
    download(`故障分析_${stamp}.csv`, header, body)
    return
  }
  if (activeTab.value === 'workload') {
    const header = ['技术员', '接单数', '完成数', '关闭数', '驳回次数', '工时(小时)']
    const body = workloadRows.value.map((row) => [
      row.userName,
      row.acceptedCount,
      row.completedCount,
      row.closedCount,
      row.rejectCount,
      dash(row.workHours)
    ])
    download(`人员工作量_${stamp}.csv`, header, body)
    return
  }
  const header = ['备件编号', '备件名称', '规格', '单位', '消耗数量', '消耗金额']
  const body = partsStat.value.rows.map((row: PartsRow) => [
    row.partNo,
    row.partName,
    row.spec,
    row.unit,
    row.quantity,
    row.amount
  ])
  download(`备件消耗_${stamp}.csv`, header, body)
}

function download(filename: string, header: string[], body: (string | number)[][]) {
  const escape = (cell: string | number) => `"${String(cell).replace(/"/g, '""')}"`
  const csv = [header, ...body].map((line) => line.map(escape).join(',')).join('\r\n')
  const blob = new Blob([`\ufeff${csv}`], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
  ElMessage.success(`已导出 ${filename}`)
}

onMounted(async () => {
  try {
    const [depts, tree] = await Promise.all([fetchDepartments(), fetchCategoryTree()])
    departments.value = depts
    categories.value = flattenCategories(tree)
  } catch {
    // 选项加载失败不阻塞报表主体
  }
  await loadCurrent()
})
</script>

<template>
  <div class="page">
    <el-card shadow="never">
      <div class="toolbar">
        <el-date-picker
          v-model="filters.dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          :clearable="false"
          style="width: 260px"
        />
        <el-select v-model="filters.deptId" placeholder="全部车间" clearable style="width: 160px">
          <el-option v-for="dept in departments" :key="dept.id" :label="dept.name" :value="dept.id" />
        </el-select>
        <el-select v-model="filters.categoryId" placeholder="全部分类" clearable filterable style="width: 180px">
          <el-option v-for="item in categories" :key="item.id" :label="item.name" :value="item.id" />
        </el-select>
        <el-select v-model="filters.dimension" style="width: 140px" :disabled="activeTab !== 'fault'">
          <el-option label="按设备" value="EQUIPMENT" />
          <el-option label="按分类" value="CATEGORY" />
          <el-option label="按车间" value="DEPT" />
        </el-select>
        <el-button type="primary" @click="loadCurrent">查询</el-button>
        <el-button @click="resetFilters">重置</el-button>
        <el-button @click="exportCsv">导出 CSV</el-button>
      </div>

      <el-tabs v-model="activeTab">
        <el-tab-pane label="故障分析" name="fault">
          <el-row :gutter="12" class="cards">
            <el-col :span="4">
              <el-card shadow="hover" class="metric">
                <div class="metric-label">故障次数</div>
                <div class="metric-value">{{ faultStat.summary.faultCount }}</div>
              </el-card>
            </el-col>
            <el-col :span="4">
              <el-card shadow="hover" class="metric">
                <div class="metric-label">故障率（次/台）</div>
                <div class="metric-value">{{ dash(faultStat.summary.faultRate, 2) }}</div>
              </el-card>
            </el-col>
            <el-col :span="4">
              <el-card shadow="hover" class="metric">
                <div class="metric-label">累计停机（分钟）</div>
                <div class="metric-value">{{ faultStat.summary.totalDowntimeMinutes }}</div>
              </el-card>
            </el-col>
            <el-col :span="4">
              <el-card shadow="hover" class="metric">
                <div class="metric-label">MTBF（小时）</div>
                <div class="metric-value">{{ dash(faultStat.summary.mtbfHours) }}</div>
              </el-card>
            </el-col>
            <el-col :span="4">
              <el-card shadow="hover" class="metric">
                <div class="metric-label">MTTR（小时）</div>
                <div class="metric-value">{{ dash(faultStat.summary.mttrHours) }}</div>
              </el-card>
            </el-col>
            <el-col :span="4">
              <el-card shadow="hover" class="metric">
                <div class="metric-label">响应时长（小时）</div>
                <div class="metric-value">{{ dash(faultStat.summary.responseHours) }}</div>
              </el-card>
            </el-col>
          </el-row>

          <el-alert
            v-if="!faultFiltered"
            class="tip"
            type="info"
            :closable="false"
            title="统计期内没有已关闭的故障工单：故障次数为 0，MTBF / MTTR / 响应时长显示为「—」"
          />

          <el-table v-loading="loading" :data="faultStat.rows" border stripe empty-text="统计期内暂无已关闭故障工单">
            <el-table-column prop="dimensionName" label="维度名称" min-width="160" />
            <el-table-column prop="dimensionCode" label="编码" width="140" />
            <el-table-column prop="faultCount" label="故障次数" width="100" align="right" />
            <el-table-column label="故障率（次/台）" width="140" align="right">
              <template #default="{ row }">{{ dash((row as FaultRow).faultRate, 2) }}</template>
            </el-table-column>
            <el-table-column prop="downtimeMinutes" label="停机分钟" width="110" align="right" />
            <el-table-column label="MTBF（小时）" width="120" align="right">
              <template #default="{ row }">{{ dash((row as FaultRow).mtbfHours) }}</template>
            </el-table-column>
            <el-table-column label="MTTR（小时）" width="120" align="right">
              <template #default="{ row }">{{ dash((row as FaultRow).mttrHours) }}</template>
            </el-table-column>
            <el-table-column label="响应时长（小时）" width="140" align="right">
              <template #default="{ row }">{{ dash((row as FaultRow).responseHours) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="人员工作量" name="workload">
          <el-table v-loading="loading" :data="workloadRows" border stripe empty-text="统计期内暂无接单记录">
            <el-table-column prop="userName" label="技术员" min-width="140" />
            <el-table-column prop="acceptedCount" label="接单数" width="100" align="right" />
            <el-table-column prop="completedCount" label="完成数" width="100" align="right" />
            <el-table-column prop="closedCount" label="关闭数" width="100" align="right" />
            <el-table-column prop="rejectCount" label="驳回次数" width="110" align="right" />
            <el-table-column label="工时（小时）" width="120" align="right">
              <template #default="{ row }">{{ dash((row as WorkloadRow).workHours) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="备件消耗" name="parts">
          <el-row :gutter="12" class="cards">
            <el-col :span="8">
              <el-card shadow="hover" class="metric">
                <div class="metric-label">消耗数量合计</div>
                <div class="metric-value">{{ partsStat.summary.totalQuantity }}</div>
              </el-card>
            </el-col>
            <el-col :span="8">
              <el-card shadow="hover" class="metric">
                <div class="metric-label">消耗金额合计（元）</div>
                <div class="metric-value">{{ dash(partsStat.summary.totalAmount, 2) }}</div>
              </el-card>
            </el-col>
            <el-col :span="8">
              <el-card shadow="hover" class="metric">
                <div class="metric-label">缺件工单数</div>
                <div class="metric-value">{{ partsStat.summary.shortageOrderCount }}</div>
              </el-card>
            </el-col>
          </el-row>

          <el-table v-loading="loading" :data="partsStat.rows" border stripe empty-text="统计期内暂无备件领用记录">
            <el-table-column prop="partNo" label="备件编号" width="130" />
            <el-table-column prop="partName" label="备件名称" min-width="160" />
            <el-table-column prop="spec" label="规格" min-width="150" />
            <el-table-column prop="unit" label="单位" width="80" />
            <el-table-column prop="quantity" label="消耗数量" width="110" align="right" />
            <el-table-column label="消耗金额（元）" width="140" align="right">
              <template #default="{ row }">{{ dash((row as PartsRow).amount, 2) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 8px;
}
.cards {
  margin-bottom: 12px;
}
.metric {
  text-align: center;
}
.metric-label {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  margin-bottom: 6px;
}
.metric-value {
  font-size: 22px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}
.tip {
  margin-bottom: 12px;
}
</style>
