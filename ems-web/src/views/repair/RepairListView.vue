<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useMetaStore } from '@/stores/meta'
import { cancelRepair, fetchMyRepairs, fetchRepairPage } from '@/api/repair'
import type { RepairQuery, RepairRow } from '@/types/repair'

const router = useRouter()
const meta = useMetaStore()

const loading = ref(false)
const rows = ref<RepairRow[]>([])
const total = ref(0)

const query = reactive({
  keyword: '',
  equipmentKeyword: '',
  status: '',
  priority: '',
  dateRange: [] as string[],
  pageNum: 1,
  pageSize: 10
})

const statusOptions = computed(() => meta.options('requestStatus'))
const priorityOptions = computed(() => meta.options('priority'))
const canFilter = computed(() => true)

function statusTagType(status: string): 'success' | 'warning' | 'info' | 'danger' {
  if (status === 'PENDING') return 'warning'
  if (status === 'CONVERTED') return 'success'
  if (status === 'CANCELLED') return 'info'
  return 'info'
}

function orderStatusTagType(status?: string | null): 'success' | 'warning' | 'info' | 'danger' | 'primary' {
  if (!status) return 'info'
  if (status === 'PENDING') return 'info'
  if (status === 'ASSIGNED') return 'primary'
  if (status === 'IN_PROGRESS') return 'warning'
  if (status === 'WAITING_CONFIRM') return 'danger'
  if (status === 'CLOSED') return 'success'
  return 'info'
}

async function load() {
  loading.value = true
  try {
    const params: RepairQuery = {
      pageNum: query.pageNum,
      pageSize: query.pageSize
    }
    if (query.keyword) params.keyword = query.keyword
    if (query.equipmentKeyword) params.equipmentKeyword = query.equipmentKeyword
    if (query.status) params.status = [query.status]
    if (query.priority) params.priority = query.priority
    if (query.dateRange.length === 2) {
      params.startDate = query.dateRange[0]
      params.endDate = query.dateRange[1]
    }
    const page = await fetchRepairPage(params)
    rows.value = page.list
    total.value = page.total
  } finally {
    loading.value = false
  }
}

/** 我的报修（H5 同口径，OPERATOR 常用） */
const myOnly = ref(false)

async function loadRows() {
  if (!myOnly.value) {
    await load()
    return
  }
  loading.value = true
  try {
    const page = await fetchMyRepairs({ pageNum: query.pageNum, pageSize: query.pageSize })
    rows.value = page.list
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNum = 1
  void loadRows()
}

function resetQuery() {
  query.keyword = ''
  query.equipmentKeyword = ''
  query.status = ''
  query.priority = ''
  query.dateRange = []
  query.pageNum = 1
  void loadRows()
}

async function cancel(row: RepairRow) {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt(`确定撤销报修 ${row.requestNo}？`, '撤销报修', {
      confirmButtonText: '确认撤销',
      cancelButtonText: '返回',
      inputPlaceholder: '撤销原因（可留空）'
    })
    reason = result.value
  } catch {
    return
  }
  try {
    await cancelRepair(row.id, reason)
    ElMessage.success('已撤销')
    await loadRows()
  } catch {
    /* 拦截器已提示 */
  }
}

onMounted(async () => {
  await meta.ensureLoaded()
  await loadRows()
})
</script>

<template>
  <div class="repair-list">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span class="title">报修单</span>
          <el-radio-group v-model="myOnly" size="small" @change="search">
            <el-radio-button :value="false">全部可见</el-radio-button>
            <el-radio-button :value="true">我的报修</el-radio-button>
          </el-radio-group>
        </div>
      </template>

      <el-form v-if="canFilter && !myOnly" :inline="true" class="filter-bar" @submit.prevent>
        <el-form-item label="报修单号">
          <el-input v-model="query.keyword" placeholder="BX-… 或设备名" clearable style="width: 180px" />
        </el-form-item>
        <el-form-item label="设备">
          <el-input v-model="query.equipmentKeyword" placeholder="名称或编码" clearable style="width: 150px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" clearable placeholder="全部" style="width: 120px">
            <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-select v-model="query.priority" clearable placeholder="全部" style="width: 110px">
            <el-option v-for="item in priorityOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="日期">
          <el-date-picker
            v-model="query.dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="开始"
            end-placeholder="结束"
            style="width: 240px"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table v-loading="loading" :data="rows" border stripe empty-text="暂无报修单">
        <el-table-column prop="requestNo" label="报修单号" width="170" />
        <el-table-column label="设备" min-width="190">
          <template #default="{ row }">
            <div>{{ row.equipmentName }}</div>
            <div class="sub">{{ row.equipmentCode }} · {{ row.deptName || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="reporterName" label="报修人" width="100" />
        <el-table-column label="故障描述" min-width="220">
          <template #default="{ row }">
            <el-tooltip :content="row.faultDesc" placement="top">
              <span class="ellipsis">{{ row.faultDesc }}</span>
            </el-tooltip>
          </template>
        </el-table-column>
        <el-table-column label="优先级" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small" effect="plain" :type="row.priority === 'URGENT' ? 'danger' : 'primary'">
              {{ row.priorityLabel }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="停机" width="70" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.isDowntime" type="warning" size="small" effect="plain">停机</el-tag>
            <span v-else class="sub">—</span>
          </template>
        </el-table-column>
        <el-table-column label="报修状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.status)">{{ row.statusLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="对应工单" width="190">
          <template #default="{ row }">
            <template v-if="row.orderNo">
              <el-link type="primary" :underline="false" @click="router.push(`/workorder/${row.workOrderId}`)">
                {{ row.orderNo }}
              </el-link>
              <el-tag size="small" class="ml6" :type="orderStatusTagType(row.orderStatus)">
                {{ row.orderStatusLabel }}
              </el-tag>
            </template>
            <span v-else class="sub">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="提交时间" width="160" />
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.workOrderId"
              link
              type="primary"
              @click="router.push(`/workorder/${row.workOrderId}`)"
            >
              详情
            </el-button>
            <el-button v-if="row.canCancel" link type="danger" @click="cancel(row)">撤销</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @size-change="search"
          @current-change="loadRows"
        />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.title {
  font-size: 16px;
  font-weight: 600;
}
.filter-bar {
  margin-bottom: 4px;
}
.sub {
  color: #909399;
  font-size: 12px;
}
.ml6 {
  margin-left: 6px;
}
.ellipsis {
  display: inline-block;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
</style>
