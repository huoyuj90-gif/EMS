<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { fetchTechnicians } from '@/api/meta'
import {
  acceptWorkOrder,
  assignWorkOrder,
  cancelWorkOrder,
  fetchMyWorkOrders,
  fetchWorkOrderPage,
  reassignWorkOrder
} from '@/api/repair'
import type { WorkOrderQuery, WorkOrderRow } from '@/types/repair'
import type { MetaUser } from '@/types/system'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const meta = useMetaStore()

/** 我的工单与全部工单共用同一张表，仅数据源不同（《05》1.1） */
const myMode = computed(() => route.name === 'workorder-my')
const canDispatch = computed(() => auth.user?.role === 'EQUIP_MANAGER')
const canAccept = computed(() => auth.user?.role === 'TECHNICIAN')

const loading = ref(false)
const rows = ref<WorkOrderRow[]>([])
const total = ref(0)
const technicians = ref<MetaUser[]>([])
const now = ref(Date.now())

const query = reactive({
  orderNo: '',
  equipmentKeyword: '',
  status: [] as string[],
  priority: '',
  assigneeId: undefined as number | undefined,
  overdueOnly: false,
  pageNum: 1,
  pageSize: 10
})

const statusOptions = computed(() => meta.options('workOrderStatus'))
const priorityOptions = computed(() => meta.options('priority'))

let timer: number | undefined

/** 超时判定在前端实时重算，只刷新当前时间，不重拉列表（《05》3.3 规则 1） */
function isOverdue(row: WorkOrderRow): boolean {
  if (row.priority !== 'URGENT' || row.status !== 'ASSIGNED' || !row.assignedAt) {
    return false
  }
  return now.value - new Date(row.assignedAt.replace(/-/g, '/')).getTime() > 2 * 60 * 60 * 1000
}

const overdueCount = computed(() => rows.value.filter((row) => isOverdue(row)).length)

function rowClassName({ row }: { row: WorkOrderRow }): string {
  return isOverdue(row) ? 'overdue-row' : ''
}

function statusTagType(status: string): 'success' | 'warning' | 'info' | 'danger' | 'primary' {
  if (status === 'PENDING') return 'info'
  if (status === 'ASSIGNED') return 'primary'
  if (status === 'IN_PROGRESS') return 'warning'
  if (status === 'WAITING_CONFIRM') return 'danger'
  if (status === 'CLOSED') return 'success'
  return 'info'
}

function priorityTagType(priority: string): 'danger' | 'primary' | 'info' {
  if (priority === 'URGENT') return 'danger'
  if (priority === 'NORMAL') return 'primary'
  return 'info'
}

function cleanParams(source: Record<string, unknown>): Record<string, unknown> {
  return Object.fromEntries(
    Object.entries(source).filter(([, value]) => {
      if (Array.isArray(value)) return value.length > 0
      return value !== '' && value !== undefined && value !== null && value !== false
    })
  )
}

async function load() {
  loading.value = true
  try {
    now.value = Date.now()
    const params = cleanParams({ ...query }) as WorkOrderQuery
    const page = myMode.value ? await fetchMyWorkOrders(params) : await fetchWorkOrderPage(params)
    rows.value = page.list
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNum = 1
  void load()
}

function resetQuery() {
  query.orderNo = ''
  query.equipmentKeyword = ''
  query.status = []
  query.priority = ''
  query.assigneeId = undefined
  query.overdueOnly = false
  query.pageNum = 1
  void load()
}

function openDetail(row: WorkOrderRow) {
  void router.push(`/workorder/${row.id}`)
}

// ------------------------------------------------------------------ 行内动作

const dispatchVisible = ref(false)
const dispatchMode = ref<'assign' | 'reassign'>('assign')
const dispatchTarget = ref<WorkOrderRow | null>(null)
const dispatchForm = reactive({ assigneeId: undefined as number | undefined, remark: '' })
const submitting = ref(false)

function openDispatch(row: WorkOrderRow, mode: 'assign' | 'reassign') {
  dispatchTarget.value = row
  dispatchMode.value = mode
  dispatchForm.assigneeId = mode === 'reassign' ? (row.assigneeId ?? undefined) : undefined
  dispatchForm.remark = ''
  dispatchVisible.value = true
}

async function submitDispatch() {
  if (!dispatchTarget.value || !dispatchForm.assigneeId) {
    ElMessage.warning('请选择技术员')
    return
  }
  submitting.value = true
  try {
    if (dispatchMode.value === 'assign') {
      await assignWorkOrder(dispatchTarget.value.id, dispatchForm.assigneeId, dispatchForm.remark)
      ElMessage.success('已派工')
    } else {
      await reassignWorkOrder(dispatchTarget.value.id, dispatchForm.assigneeId, dispatchForm.remark)
      ElMessage.success('已转派')
    }
    dispatchVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

async function accept(row: WorkOrderRow) {
  try {
    await ElMessageBox.confirm(`确认接单并开始维修？工单 ${row.orderNo}`, '接单确认', {
      type: 'warning',
      confirmButtonText: '确认接单',
      cancelButtonText: '再看看'
    })
  } catch {
    return
  }
  try {
    await acceptWorkOrder(row.id)
    ElMessage.success('已接单，工单进入维修中')
    await load()
  } catch {
    /* 拦截器已提示 */
  }
}

async function cancel(row: WorkOrderRow) {
  let reason = ''
  try {
    const result = await ElMessageBox.prompt('请填写取消原因', `取消工单 ${row.orderNo}`, {
      confirmButtonText: '确认取消',
      cancelButtonText: '返回',
      inputPattern: /\S+/,
      inputErrorMessage: '取消原因不能为空'
    })
    reason = result.value
  } catch {
    return
  }
  try {
    await cancelWorkOrder(row.id, { reason })
    ElMessage.success('工单已取消')
    await load()
  } catch {
    /* 拦截器已提示 */
  }
}

function canCancelRow(row: WorkOrderRow): boolean {
  if (!['PENDING', 'ASSIGNED', 'IN_PROGRESS', 'WAITING_CONFIRM'].includes(row.status)) return false
  if (canDispatch.value) return true
  return auth.user?.role === 'OPERATOR' && ['PENDING', 'ASSIGNED'].includes(row.status)
}

onMounted(async () => {
  await meta.ensureLoaded()
  if (canDispatch.value) {
    technicians.value = await fetchTechnicians()
  }
  await load()
  timer = window.setInterval(() => {
    now.value = Date.now()
  }, 30000)
})

onBeforeUnmount(() => {
  if (timer) window.clearInterval(timer)
})
</script>

<template>
  <div class="workorder-list">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <div>
            <span class="title">{{ myMode ? '我的工单' : '工单管理' }}</span>
            <el-tag v-if="overdueCount > 0" type="danger" effect="dark" class="ml8">
              {{ overdueCount }} 张超时
            </el-tag>
          </div>
          <el-button :icon="'Refresh'" @click="load">刷新</el-button>
        </div>
      </template>

      <el-form :inline="true" class="filter-bar" @submit.prevent>
        <el-form-item label="工单号">
          <el-input v-model="query.orderNo" placeholder="GD-…" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item label="设备">
          <el-input v-model="query.equipmentKeyword" placeholder="名称或编码" clearable style="width: 160px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" multiple collapse-tags placeholder="全部" style="width: 180px">
            <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-select v-model="query.priority" clearable placeholder="全部" style="width: 110px">
            <el-option v-for="item in priorityOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="canDispatch" label="技术员">
          <el-select v-model="query.assigneeId" clearable placeholder="全部" style="width: 130px">
            <el-option v-for="item in technicians" :key="item.id" :label="item.realName" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-checkbox v-model="query.overdueOnly">仅超时</el-checkbox>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <el-table
        v-loading="loading"
        :data="rows"
        :row-class-name="rowClassName"
        border
        stripe
        empty-text="暂无工单"
        @row-dblclick="openDetail"
      >
        <el-table-column width="46" align="center">
          <template #default="{ row }">
            <span v-if="isOverdue(row)" class="overdue-flag" title="已超过 2 小时未接单">❗</span>
          </template>
        </el-table-column>
        <el-table-column prop="orderNo" label="工单号" width="170">
          <template #default="{ row }">
            <el-link type="primary" :underline="false" @click="openDetail(row)">{{ row.orderNo }}</el-link>
            <el-tag v-if="isOverdue(row)" type="danger" size="small" class="ml6">超时</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="设备 / 车间" min-width="200">
          <template #default="{ row }">
            <div>{{ row.equipmentName }}</div>
            <div class="sub">{{ row.equipmentCode }} · {{ row.deptName || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="优先级" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="priorityTagType(row.priority)" size="small" effect="plain">
              {{ row.priorityLabel }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">{{ row.statusLabel }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="停机" width="70" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.downtime" type="warning" size="small" effect="plain">停机</el-tag>
            <span v-else class="sub">—</span>
          </template>
        </el-table-column>
        <el-table-column label="技术员" width="110">
          <template #default="{ row }">{{ row.assigneeName || '待调度' }}</template>
        </el-table-column>
        <el-table-column label="派工时间" width="150">
          <template #default="{ row }">{{ row.assignedAt || '—' }}</template>
        </el-table-column>
        <el-table-column label="提交时间" width="150">
          <template #default="{ row }">{{ row.createdAt }}</template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button
              v-if="canDispatch && row.status === 'PENDING'"
              link
              type="primary"
              @click="openDispatch(row, 'assign')"
            >
              派工
            </el-button>
            <el-button
              v-if="canDispatch && row.status === 'ASSIGNED'"
              link
              type="primary"
              @click="openDispatch(row, 'reassign')"
            >
              转派
            </el-button>
            <el-button
              v-if="canAccept && row.status === 'ASSIGNED' && row.assigneeId === auth.user?.id"
              link
              type="success"
              @click="accept(row)"
            >
              接单
            </el-button>
            <el-button v-if="canCancelRow(row)" link type="danger" @click="cancel(row)">取消</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination
          v-model:current-page="query.pageNum"
          v-model:page-size="query.pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="search"
          @current-change="load"
        />
      </div>
    </el-card>

    <el-dialog
      v-model="dispatchVisible"
      :title="dispatchMode === 'assign' ? '派工' : '转派'"
      width="420px"
    >
      <el-form label-width="80px">
        <el-form-item label="工单">
          <span>{{ dispatchTarget?.orderNo }}</span>
        </el-form-item>
        <el-form-item label="技术员" required>
          <el-select v-model="dispatchForm.assigneeId" placeholder="请选择启用中的技术员" style="width: 100%">
            <el-option
              v-for="item in technicians.filter((t) => dispatchMode === 'assign' || t.id !== dispatchTarget?.assigneeId)"
              :key="item.id"
              :label="item.realName"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="dispatchForm.remark" type="textarea" :rows="2" maxlength="200" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dispatchVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitDispatch">确定</el-button>
      </template>
    </el-dialog>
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
.ml6 {
  margin-left: 6px;
}
.ml8 {
  margin-left: 8px;
}
.filter-bar {
  margin-bottom: 4px;
}
.sub {
  color: #909399;
  font-size: 12px;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
.overdue-flag {
  color: #f56c6c;
}
:deep(.overdue-row) {
  background-color: #fef0f0;
}
:deep(.overdue-row td) {
  color: #c45656;
}
</style>
