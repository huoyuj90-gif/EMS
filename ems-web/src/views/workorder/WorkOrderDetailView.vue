<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { fetchTechnicians } from '@/api/meta'
import {
  acceptWorkOrder,
  assignWorkOrder,
  cancelWorkOrder,
  completeWorkOrder,
  confirmWorkOrder,
  fetchWorkOrderDetail,
  reassignWorkOrder,
  rejectWorkOrder,
  shortageWorkOrder,
  updateWorkOrderPriority
} from '@/api/repair'
import { createUsage, fetchParts } from '@/api/spare'
import type { WorkOrderDetail } from '@/types/repair'
import type { PartRow } from '@/types/spare'
import type { MetaUser } from '@/types/system'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const meta = useMetaStore()

const id = Number(route.params.id)
const loading = ref(false)
const detail = ref<WorkOrderDetail | null>(null)
const technicians = ref<MetaUser[]>([])

/** 停机状态：取消时必须显式选择「设备已恢复运行 / 保持维修中」（《05》3.4 操作区） */
const startedStatuses = ['IN_PROGRESS', 'WAITING_CONFIRM']

const canCancel = computed(() => detail.value?.allowedActions.includes('CANCEL') ?? false)
const canAssign = computed(() => detail.value?.allowedActions.includes('ASSIGN') ?? false)
const canReassign = computed(() => detail.value?.allowedActions.includes('REASSIGN') ?? false)
const canAccept = computed(() => detail.value?.allowedActions.includes('ACCEPT') ?? false)
const canComplete = computed(() => detail.value?.allowedActions.includes('COMPLETE') ?? false)
const canConfirm = computed(() => detail.value?.allowedActions.includes('CONFIRM') ?? false)
const canReject = computed(() => detail.value?.allowedActions.includes('REJECT') ?? false)
const canShortage = computed(() => detail.value?.allowedActions.includes('SHORTAGE') ?? false)
const canPriority = computed(() => detail.value?.allowedActions.includes('PRIORITY_CHANGE') ?? false)
/** 领用备件：仅本人工单且在维修中/待确认（《开发文档》6.9） */
const canUsePart = computed(
  () =>
    auth.user?.role === 'TECHNICIAN' &&
    detail.value?.assigneeId === auth.user?.id &&
    ['IN_PROGRESS', 'WAITING_CONFIRM'].includes(detail.value?.status ?? '')
)

function statusTagType(status?: string): 'success' | 'warning' | 'info' | 'danger' | 'primary' {
  if (status === 'PENDING') return 'info'
  if (status === 'ASSIGNED') return 'primary'
  if (status === 'IN_PROGRESS') return 'warning'
  if (status === 'WAITING_CONFIRM') return 'danger'
  if (status === 'CLOSED') return 'success'
  return 'info'
}

function priorityTagType(priority?: string): 'danger' | 'primary' | 'info' {
  if (priority === 'URGENT') return 'danger'
  if (priority === 'NORMAL') return 'primary'
  return 'info'
}

async function load() {
  loading.value = true
  try {
    detail.value = await fetchWorkOrderDetail(id)
  } finally {
    loading.value = false
  }
}

// ------------------------------------------------------------------ 派工 / 转派
const dispatchVisible = ref(false)
const dispatchMode = ref<'assign' | 'reassign'>('assign')
const dispatchForm = reactive({ assigneeId: undefined as number | undefined, remark: '' })
const submitting = ref(false)

function openDispatch(mode: 'assign' | 'reassign') {
  dispatchMode.value = mode
  dispatchForm.assigneeId = mode === 'reassign' ? (detail.value?.assigneeId ?? undefined) : undefined
  dispatchForm.remark = ''
  dispatchVisible.value = true
}

async function submitDispatch() {
  if (!dispatchForm.assigneeId) {
    ElMessage.warning('请选择技术员')
    return
  }
  submitting.value = true
  try {
    if (dispatchMode.value === 'assign') {
      await assignWorkOrder(id, dispatchForm.assigneeId, dispatchForm.remark)
      ElMessage.success('已派工')
    } else {
      await reassignWorkOrder(id, dispatchForm.assigneeId, dispatchForm.remark)
      ElMessage.success('已转派')
    }
    dispatchVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示；409 时由用户手动刷新 */
  } finally {
    submitting.value = false
  }
}

async function accept() {
  try {
    await ElMessageBox.confirm('确认接单并开始维修？', '接单确认', {
      type: 'warning',
      confirmButtonText: '确认接单',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    await acceptWorkOrder(id)
    ElMessage.success('已接单')
    await load()
  } catch {
    /* 拦截器已提示 */
  }
}

// ------------------------------------------------------------------ 取消
const cancelVisible = ref(false)
const cancelForm = reactive({ reason: '', equipmentRestored: true })

function openCancel() {
  cancelForm.reason = ''
  cancelForm.equipmentRestored = true
  cancelVisible.value = true
}

async function submitCancel() {
  if (!cancelForm.reason.trim()) {
    ElMessage.warning('请填写取消原因')
    return
  }
  submitting.value = true
  try {
    await cancelWorkOrder(id, {
      reason: cancelForm.reason.trim(),
      equipmentRestored: startedStatuses.includes(detail.value?.status ?? '') ? cancelForm.equipmentRestored : undefined
    })
    ElMessage.success('工单已取消')
    cancelVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

// ------------------------------------------------------------------ 报完成
const completeVisible = ref(false)
const completeForm = reactive({
  faultCause: '',
  repairAction: '',
  workHours: 1,
  recoveryTime: ''
})

function openComplete() {
  completeForm.faultCause = ''
  completeForm.repairAction = ''
  completeForm.workHours = 1
  completeForm.recoveryTime = ''
  completeVisible.value = true
}

async function submitComplete() {
  if (completeForm.faultCause.trim().length < 5) {
    ElMessage.warning('故障原因不少于 5 个字符')
    return
  }
  if (completeForm.repairAction.trim().length < 5) {
    ElMessage.warning('处理措施不少于 5 个字符')
    return
  }
  if (!completeForm.workHours || completeForm.workHours <= 0 || completeForm.workHours > 720) {
    ElMessage.warning('实际工时必须大于 0 且不超过 720 小时')
    return
  }
  if (detail.value?.request.isDowntime && !completeForm.recoveryTime) {
    ElMessage.warning('该工单勾选了停机，请填写设备恢复时间')
    return
  }
  submitting.value = true
  try {
    const result = await completeWorkOrder(id, {
      faultCause: completeForm.faultCause.trim(),
      repairAction: completeForm.repairAction.trim(),
      workHours: Number(completeForm.workHours),
      recoveryTime: detail.value?.request.isDowntime ? completeForm.recoveryTime : undefined
    })
    ElMessage.success(
      result.downtimeMinutes == null ? '已报完成，等待确认' : `已报完成，停机 ${result.downtimeMinutes} 分钟`
    )
    completeVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

// ------------------------------------------------------------------ 确认 / 驳回
async function confirm() {
  try {
    await ElMessageBox.confirm('确认维修完成并关闭工单？关闭后设备锁将释放。', '确认关闭', {
      type: 'warning',
      confirmButtonText: '确认关闭'
    })
  } catch {
    return
  }
  try {
    await confirmWorkOrder(id)
    ElMessage.success('工单已关闭')
    await load()
  } catch {
    /* 拦截器已提示 */
  }
}

const rejectVisible = ref(false)
const rejectForm = reactive({ reason: '' })

function openReject() {
  rejectForm.reason = ''
  rejectVisible.value = true
}

async function submitReject() {
  if (!rejectForm.reason.trim()) {
    ElMessage.warning('请填写驳回原因')
    return
  }
  submitting.value = true
  try {
    await rejectWorkOrder(id, rejectForm.reason.trim())
    ElMessage.success('已驳回，工单回到维修中')
    rejectVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

// ------------------------------------------------------------------ 缺件标记
const shortageVisible = ref(false)
const shortageForm = reactive({ flag: true, remark: '' })

function openShortage() {
  shortageForm.flag = !detail.value?.shortage
  shortageForm.remark = ''
  shortageVisible.value = true
}

async function submitShortage() {
  submitting.value = true
  try {
    await shortageWorkOrder(id, shortageForm.flag, shortageForm.remark.trim() || undefined)
    ElMessage.success(shortageForm.flag ? '已标记缺件，设备管理员将收到提醒' : '已取消缺件标记')
    shortageVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

// ------------------------------------------------------------------ 优先级
const priorityVisible = ref(false)
const priorityForm = reactive({ priority: 'NORMAL', reason: '' })

function openPriority() {
  priorityForm.priority = detail.value?.priority ?? 'NORMAL'
  priorityForm.reason = ''
  priorityVisible.value = true
}

async function submitPriority() {
  submitting.value = true
  try {
    await updateWorkOrderPriority(id, priorityForm.priority, priorityForm.reason.trim() || undefined)
    ElMessage.success('优先级已调整')
    priorityVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

// ------------------------------------------------------------------ 领用备件
const usageVisible = ref(false)
const usageParts = ref<PartRow[]>([])
const usageForm = reactive({ partId: undefined as number | undefined, quantity: 1 })

async function openUsage() {
  usageForm.partId = undefined
  usageForm.quantity = 1
  usageVisible.value = true
  const page = await fetchParts({ pageNum: 1, pageSize: 100 })
  usageParts.value = page.list
}

async function submitUsage() {
  if (!usageForm.partId) {
    ElMessage.warning('请选择备件')
    return
  }
  submitting.value = true
  try {
    const result = await createUsage({
      workOrderId: id,
      partId: usageForm.partId,
      quantity: Number(usageForm.quantity)
    })
    ElMessage.success(`已领用 ${result.partName} × ${result.quantity}，金额 ¥${result.amount}，库存已扣减`)
    usageVisible.value = false
    await load()
  } catch {
    /* 库存不足等错误由拦截器提示 */
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await meta.ensureLoaded()
  if (auth.user?.role === 'EQUIP_MANAGER') {
    technicians.value = await fetchTechnicians()
  }
  await load()
})
</script>

<template>
  <div v-loading="loading" class="workorder-detail">
    <template v-if="detail">
      <el-card shadow="never" class="header-card">
        <div class="header">
          <div class="header-left">
            <span class="order-no">{{ detail.orderNo }}</span>
            <el-tag :type="statusTagType(detail.status)">{{ detail.statusLabel }}</el-tag>
            <el-tag :type="priorityTagType(detail.priority)" effect="plain">{{ detail.priorityLabel }}</el-tag>
            <el-tag v-if="detail.overdue" type="danger" effect="dark">超时</el-tag>
            <el-tag v-if="detail.shortage" type="warning" effect="plain">缺件</el-tag>
          </div>
          <div class="header-right">
            <el-button v-if="canAssign" type="primary" @click="openDispatch('assign')">派工</el-button>
            <el-button v-if="canReassign" type="primary" @click="openDispatch('reassign')">转派</el-button>
            <el-button v-if="canAccept" type="success" @click="accept">接单</el-button>
            <el-button v-if="canComplete" type="success" @click="openComplete">报完成</el-button>
            <el-button v-if="canUsePart" type="primary" plain @click="openUsage">领用备件</el-button>
            <el-button v-if="canShortage" type="warning" plain @click="openShortage">
              {{ detail.shortage ? '取消缺件标记' : '缺件标记' }}
            </el-button>
            <el-button v-if="canConfirm" type="success" @click="confirm">确认关闭</el-button>
            <el-button v-if="canReject" type="danger" plain @click="openReject">驳回</el-button>
            <el-button v-if="canPriority" @click="openPriority">调整优先级</el-button>
            <el-button v-if="canCancel" type="danger" plain @click="openCancel">取消工单</el-button>
            <el-button @click="router.push('/workorder/list')">返回列表</el-button>
          </div>
        </div>
      </el-card>

      <el-row :gutter="16">
        <el-col :span="15">
          <el-card shadow="never" class="block">
            <template #header><span class="block-title">基本信息</span></template>
            <el-descriptions :column="2" border>
              <el-descriptions-item label="设备">
                <el-link type="primary" :underline="false" @click="router.push(`/equipment/${detail.equipment.id}`)">
                  {{ detail.equipment.name }}
                </el-link>
                <span class="sub">（{{ detail.equipment.code }}）</span>
              </el-descriptions-item>
              <el-descriptions-item label="车间">{{ detail.deptName || '—' }}</el-descriptions-item>
              <el-descriptions-item label="报修人">
                {{ detail.request.reporterName }}
                <span class="sub">（{{ detail.request.requestNo }}）</span>
              </el-descriptions-item>
              <el-descriptions-item label="提交时间">{{ detail.request.createdAt }}</el-descriptions-item>
              <el-descriptions-item label="故障描述" :span="2">
                {{ detail.request.faultDesc }}
              </el-descriptions-item>
              <el-descriptions-item label="是否停机">
                <el-tag v-if="detail.request.isDowntime" type="warning" size="small">停机</el-tag>
                <span v-else>否</span>
              </el-descriptions-item>
              <el-descriptions-item label="派工时间">{{ detail.assignedAt || '—' }}</el-descriptions-item>
              <el-descriptions-item label="技术员">{{ detail.assigneeName || '待调度' }}</el-descriptions-item>
              <el-descriptions-item label="接单时间">{{ detail.acceptedAt || '—' }}</el-descriptions-item>
              <el-descriptions-item label="照片" :span="2">
                <div v-if="detail.request.photos && detail.request.photos.length" class="photos">
                  <el-image
                    v-for="(url, index) in detail.request.photos"
                    :key="index"
                    :src="url"
                    :preview-src-list="detail.request.photos"
                    :initial-index="index"
                    fit="cover"
                    class="photo"
                  />
                </div>
                <span v-else class="sub">无</span>
              </el-descriptions-item>
            </el-descriptions>
          </el-card>

          <el-card v-if="detail.status === 'CLOSED' || detail.faultCause" shadow="never" class="block">
            <template #header><span class="block-title">维修记录</span></template>
            <el-descriptions :column="2" border>
              <el-descriptions-item label="故障原因">{{ detail.faultCause || '—' }}</el-descriptions-item>
              <el-descriptions-item label="处理措施">{{ detail.repairAction || '—' }}</el-descriptions-item>
              <el-descriptions-item label="实际工时">{{ detail.workHours ?? '—' }} h</el-descriptions-item>
              <el-descriptions-item label="恢复时间">{{ detail.recoveryTime || '—' }}</el-descriptions-item>
              <el-descriptions-item label="停机时长">
                {{ detail.downtimeMinutes == null ? '—' : detail.downtimeMinutes + ' 分钟' }}
              </el-descriptions-item>
              <el-descriptions-item label="关闭时间">{{ detail.closedAt || '—' }}</el-descriptions-item>
            </el-descriptions>
          </el-card>
        </el-col>

        <el-col :span="9">
          <el-card shadow="never" class="block">
            <template #header><span class="block-title">设备</span></template>
            <div class="equip-name">{{ detail.equipment.name }}</div>
            <div class="sub">{{ detail.equipment.code }}</div>
            <el-divider />
            <div class="kv"><span class="k">位置</span><span>{{ detail.equipment.locationPath || '—' }}</span></div>
            <div class="kv">
              <span class="k">当前状态</span>
              <el-tag size="small" type="warning" effect="plain">{{ detail.equipment.statusLabel }}</el-tag>
            </div>
            <el-divider />
            <div class="block-title small">补充说明（{{ detail.supplements.length }}）</div>
            <el-empty v-if="!detail.supplements.length" description="暂无补充报修" :image-size="60" />
            <div v-for="item in detail.supplements" :key="item.id" class="supplement">
              <div class="supplement-head">
                <span>{{ item.applicantName }}</span>
                <el-tag size="small" effect="plain">{{ item.statusLabel }}</el-tag>
              </div>
              <div class="supplement-desc">{{ item.supplementDesc }}</div>
              <div class="sub">{{ item.createdAt }}</div>
            </div>
          </el-card>
        </el-col>
      </el-row>

      <el-card shadow="never" class="block">
        <template #header>
          <span class="block-title">备件领用（{{ detail.usages.length }}）</span>
        </template>
        <el-table v-if="detail.usages.length" :data="detail.usages" border stripe size="small">
          <el-table-column prop="partNo" label="编号" width="110" />
          <el-table-column prop="partName" label="备件" min-width="140" />
          <el-table-column prop="spec" label="规格" min-width="120" />
          <el-table-column prop="quantity" label="数量" width="80" align="right" />
          <el-table-column prop="unitPrice" label="单价" width="90" align="right" />
          <el-table-column prop="amount" label="金额" width="100" align="right" />
          <el-table-column prop="usedByName" label="领用人" width="110" />
          <el-table-column prop="usedAt" label="领用时间" width="170" />
        </el-table>
        <el-empty v-else description="暂无备件领用" :image-size="60" />
      </el-card>

      <el-card shadow="never" class="block">
        <template #header><span class="block-title">时间线</span></template>
        <el-timeline>
          <el-timeline-item
            v-for="log in detail.logs"
            :key="log.id"
            :timestamp="log.createdAt"
            placement="top"
          >
            <span class="log-action">{{ log.actionLabel }}</span>
            <span class="log-operator">{{ log.operatorName || '系统' }}</span>
            <span v-if="log.remark" class="sub">— {{ log.remark }}</span>
          </el-timeline-item>
        </el-timeline>
      </el-card>

      <el-dialog v-model="dispatchVisible" :title="dispatchMode === 'assign' ? '派工' : '转派'" width="420px">
        <el-form label-width="80px">
          <el-form-item label="技术员" required>
            <el-select v-model="dispatchForm.assigneeId" placeholder="请选择启用中的技术员" style="width: 100%">
              <el-option
                v-for="item in technicians.filter((t) => dispatchMode === 'assign' || t.id !== detail?.assigneeId)"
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

      <el-dialog v-model="cancelVisible" title="取消工单" width="460px">
        <el-form label-width="90px">
          <el-form-item label="取消原因" required>
            <el-input v-model="cancelForm.reason" type="textarea" :rows="3" maxlength="200" show-word-limit />
          </el-form-item>
          <el-form-item v-if="startedStatuses.includes(detail.status)" label="设备状态">
            <el-radio-group v-model="cancelForm.equipmentRestored">
              <el-radio :value="true">设备已恢复运行</el-radio>
              <el-radio :value="false">保持维修中</el-radio>
            </el-radio-group>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="cancelVisible = false">返回</el-button>
          <el-button type="danger" :loading="submitting" @click="submitCancel">确认取消</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="completeVisible" title="报完成" width="560px">
        <el-form label-width="100px">
          <el-form-item label="故障原因" required>
            <el-input
              v-model="completeForm.faultCause"
              type="textarea"
              :rows="2"
              maxlength="500"
              show-word-limit
              placeholder="不少于 5 个字符，如：主轴前轴承磨损导致异响"
            />
          </el-form-item>
          <el-form-item label="处理措施" required>
            <el-input
              v-model="completeForm.repairAction"
              type="textarea"
              :rows="3"
              maxlength="1000"
              show-word-limit
              placeholder="不少于 5 个字符，如：更换主轴前轴承并试运行 30 分钟"
            />
          </el-form-item>
          <el-form-item label="实际工时" required>
            <el-input-number v-model="completeForm.workHours" :min="0.5" :max="720" :step="0.5" :precision="1" />
            <span class="sub">小时，上限 720</span>
          </el-form-item>
          <el-form-item v-if="detail.request.isDowntime" label="设备恢复时间" required>
            <el-date-picker
              v-model="completeForm.recoveryTime"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              placeholder="不早于停机开始时间，且不晚于当前时间"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item v-else label="设备恢复时间">
            <span class="sub">该工单未勾选停机，无需填写</span>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="completeVisible = false">取消</el-button>
          <el-button type="primary" :loading="submitting" @click="submitComplete">提交报完成</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="rejectVisible" title="驳回工单" width="460px">
        <el-form label-width="90px">
          <el-form-item label="驳回原因" required>
            <el-input v-model="rejectForm.reason" type="textarea" :rows="3" maxlength="200" show-word-limit />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="rejectVisible = false">取消</el-button>
          <el-button type="danger" :loading="submitting" @click="submitReject">确认驳回</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="shortageVisible" title="缺件标记" width="460px">
        <el-form label-width="90px">
          <el-form-item label="是否缺件">
            <el-switch v-model="shortageForm.flag" active-text="缺件待补" inactive-text="备件齐全" />
          </el-form-item>
          <el-form-item label="说明">
            <el-input
              v-model="shortageForm.remark"
              type="textarea"
              :rows="2"
              maxlength="200"
              show-word-limit
              placeholder="如：缺少主轴轴承，预计 3 天到货"
            />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="shortageVisible = false">取消</el-button>
          <el-button type="warning" :loading="submitting" @click="submitShortage">确定</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="priorityVisible" title="调整优先级" width="460px">
        <el-form label-width="90px">
          <el-form-item label="优先级">
            <el-radio-group v-model="priorityForm.priority">
              <el-radio value="URGENT">紧急</el-radio>
              <el-radio value="NORMAL">一般</el-radio>
              <el-radio value="LOW">低</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="调整原因">
            <el-input v-model="priorityForm.reason" type="textarea" :rows="2" maxlength="200" show-word-limit />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="priorityVisible = false">取消</el-button>
          <el-button type="primary" :loading="submitting" @click="submitPriority">确定</el-button>
        </template>
      </el-dialog>

      <el-dialog v-model="usageVisible" title="领用备件" width="480px">
        <el-form label-width="90px">
          <el-form-item label="备件" required>
            <el-select v-model="usageForm.partId" filterable placeholder="请选择备件" style="width: 100%">
              <el-option
                v-for="part in usageParts"
                :key="part.id"
                :label="`${part.name}（库存 ${part.stockQty}）`"
                :value="part.id"
                :disabled="part.stockQty <= 0"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="领用数量" required>
            <el-input-number v-model="usageForm.quantity" :min="1" :step="1" />
          </el-form-item>
          <el-form-item label="说明">
            <span class="sub">领用后立即扣减库存并写库存流水；库存不足会被拒绝</span>
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="usageVisible = false">取消</el-button>
          <el-button type="primary" :loading="submitting" @click="submitUsage">确认领用</el-button>
        </template>
      </el-dialog>
    </template>

    <el-empty v-else-if="!loading" description="工单不存在或无权查看">
      <el-button @click="router.push('/workorder/list')">返回列表</el-button>
    </el-empty>
  </div>
</template>

<style scoped>
.workorder-detail {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.header-card :deep(.el-card__body) {
  padding: 12px 16px;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.header-left {
  display: flex;
  align-items: center;
  gap: 8px;
}
.order-no {
  font-size: 18px;
  font-weight: 600;
}
.block-title {
  font-weight: 600;
}
.block-title.small {
  font-size: 13px;
}
.sub {
  color: #909399;
  font-size: 12px;
  margin-left: 4px;
}
.photos {
  display: flex;
  gap: 8px;
}
.photo {
  width: 68px;
  height: 68px;
  border-radius: 4px;
}
.equip-name {
  font-size: 15px;
  font-weight: 600;
}
.kv {
  display: flex;
  justify-content: space-between;
  padding: 4px 0;
}
.k {
  color: #909399;
}
.supplement {
  border-left: 3px solid #e4e7ed;
  padding: 4px 0 4px 8px;
  margin-bottom: 8px;
}
.supplement-head {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
}
.supplement-desc {
  font-size: 13px;
  margin: 2px 0;
}
.log-action {
  font-weight: 600;
  margin-right: 8px;
}
.log-operator {
  color: #606266;
}
</style>
