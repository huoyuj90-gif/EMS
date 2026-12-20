<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { changeEquipmentStatus, fetchEquipmentDetail, fetchQrCodeBlob } from '@/api/equipment'
import type { Equipment } from '@/types/equipment'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const canEdit = computed(() => auth.user?.role === 'EQUIP_MANAGER')
const id = computed(() => Number(route.params.id))
const loading = ref(false)
const detail = ref<Equipment | null>(null)
const changing = ref(false)

const qrVisible = ref(false)
const qrUrl = ref('')
const qrLoading = ref(false)

async function load() {
  loading.value = true
  try {
    detail.value = await fetchEquipmentDetail(id.value)
  } finally {
    loading.value = false
  }
}

function statusTag(status?: string): 'success' | 'warning' | 'info' | 'danger' {
  if (status === 'RUNNING') return 'success'
  if (status === 'MAINTENANCE') return 'warning'
  if (status === 'SCRAPPED') return 'danger'
  return 'info'
}

const hasActiveOrder = computed(() => Boolean(detail.value?.activeOrder))

const canStop = computed(
  () => detail.value?.status === 'RUNNING' || detail.value?.status === 'MAINTENANCE'
)
const canScrap = computed(() => detail.value?.status !== 'SCRAPPED')
const canResume = computed(
  () =>
    detail.value?.status === 'STOPPED' ||
    (detail.value?.status === 'MAINTENANCE' && Boolean(detail.value?.manualMaintenance))
)

async function changeStatus(target: string) {
  const label = target === 'STOPPED' ? '停用' : target === 'SCRAPPED' ? '报废' : '恢复运行'
  const extra = hasActiveOrder.value && target !== 'RUNNING' ? '当前存在活动工单，服务端可能拒绝。' : ''
  let remark = ''
  try {
    if (target === 'SCRAPPED') {
      const result = await ElMessageBox.prompt(`${extra}请填报废原因：`, '报废设备', {
        inputPlaceholder: '如：主轴报废，无维修价值',
        inputValidator: (value) => (value && value.trim().length >= 2 ? true : '至少 2 个字')
      })
      remark = result.value
    } else {
      await ElMessageBox.confirm(`${extra}确认将设备状态改为「${label}」？`, `${label}设备`, {
        type: 'warning'
      })
    }
  } catch {
    return
  }

  changing.value = true
  try {
    const result = await changeEquipmentStatus(id.value, target, remark || undefined)
    ElMessage.success(`已${label}：${result.statusLabel}`)
    await load()
  } finally {
    changing.value = false
  }
}

async function openQr() {
  qrVisible.value = true
  qrLoading.value = true
  if (qrUrl.value) {
    URL.revokeObjectURL(qrUrl.value)
    qrUrl.value = ''
  }
  try {
    const blob = await fetchQrCodeBlob(id.value)
    qrUrl.value = URL.createObjectURL(blob)
  } finally {
    qrLoading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="page-wrap">
    <div class="page-card head">
      <div>
        <h2 class="page-title">{{ detail?.name || '设备详情' }}</h2>
        <p class="page-desc">
          {{ detail?.code }} · {{ detail?.locationPath || '—' }}
        </p>
      </div>
      <div class="head-actions">
        <el-tag v-if="detail" :type="statusTag(detail.status)" effect="dark">{{ detail.statusLabel }}</el-tag>
        <el-tag v-if="detail?.manualMaintenance" type="warning" effect="plain">待恢复确认</el-tag>
        <el-button @click="openQr">二维码</el-button>
        <el-button @click="router.back()">返回</el-button>
      </div>
    </div>

    <el-alert v-if="detail?.manualMaintenance" type="warning" :closable="false" show-icon
      title="设备处于「维修中」且已报完成，等待设备管理员确认恢复运行" />

    <div class="grid">
      <div class="page-card">
        <h3 class="card-title">基础信息</h3>
        <el-descriptions :column="2" size="small" border>
          <el-descriptions-item label="设备编码">{{ detail?.code }}</el-descriptions-item>
          <el-descriptions-item label="设备名称">{{ detail?.name }}</el-descriptions-item>
          <el-descriptions-item label="分类">{{ detail?.categoryName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="所属车间">{{ detail?.deptName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="型号">{{ detail?.model || '—' }}</el-descriptions-item>
          <el-descriptions-item label="制造商">{{ detail?.manufacturer || '—' }}</el-descriptions-item>
          <el-descriptions-item label="购置日期">{{ detail?.purchaseDate || '—' }}</el-descriptions-item>
          <el-descriptions-item label="建档时间">{{ detail?.createdAt }}</el-descriptions-item>
          <el-descriptions-item label="位置路径" :span="2">{{ detail?.locationPath || '—' }}</el-descriptions-item>
          <el-descriptions-item label="备注" :span="2">{{ detail?.remark || '—' }}</el-descriptions-item>
        </el-descriptions>
      </div>

      <div class="page-card">
        <h3 class="card-title">当前活动工单</h3>
        <template v-if="detail?.activeOrder">
          <el-descriptions :column="1" size="small" border>
            <el-descriptions-item label="工单号">{{ detail.activeOrder.orderNo }}</el-descriptions-item>
            <el-descriptions-item label="状态">
              {{ detail.activeOrder.statusLabel }}
              <el-tag v-if="detail.activeOrder.priority === 'URGENT'" type="danger" size="small" effect="plain"
                class="ml">紧急</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="报修人">{{ detail.activeOrder.reporterName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="技术员">{{ detail.activeOrder.assigneeName || '待派工' }}</el-descriptions-item>
            <el-descriptions-item label="故障描述">{{ detail.activeOrder.faultDesc || '—' }}</el-descriptions-item>
            <el-descriptions-item label="提交时间">{{ detail.activeOrder.createdAt }}</el-descriptions-item>
          </el-descriptions>
        </template>
        <el-empty v-else description="暂无活动工单" :image-size="80" />
      </div>
    </div>

    <div v-if="canEdit" class="page-card">
      <h3 class="card-title">状态操作</h3>
      <p class="hint">
        状态流转受活动工单约束：存在活动工单时不能停用 / 报废；「维修中」只能由工单流程产生，报完成后由设备管理员确认恢复。
      </p>
      <div class="actions">
        <el-tooltip :disabled="!hasActiveOrder" content="存在活动工单，需先关闭工单">
          <span>
            <el-button type="warning" :disabled="!canStop || hasActiveOrder" :loading="changing"
              @click="changeStatus('STOPPED')">停用</el-button>
          </span>
        </el-tooltip>
        <el-tooltip :disabled="!hasActiveOrder" content="存在活动工单，需先关闭工单">
          <span>
            <el-button type="danger" :disabled="!canScrap || hasActiveOrder" :loading="changing"
              @click="changeStatus('SCRAPPED')">报废</el-button>
          </span>
        </el-tooltip>
        <el-button type="success" :disabled="!canResume" :loading="changing" @click="changeStatus('RUNNING')">
          恢复运行
        </el-button>
      </div>
    </div>

    <el-dialog v-model="qrVisible" title="设备二维码" width="340px">
      <div class="qr-box" v-loading="qrLoading">
        <img v-if="qrUrl" :src="qrUrl" alt="设备二维码" class="qr-img" />
        <p class="qr-tip">{{ detail?.code }} · 扫码进入 H5 报修</p>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-wrap {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(420px, 1fr));
  gap: 16px;
}

.card-title {
  margin: 0 0 12px;
  font-size: 14px;
  font-weight: 600;
}

.hint {
  margin: 0 0 12px;
  font-size: 12px;
  color: #9ca3af;
  line-height: 1.7;
}

.actions {
  display: flex;
  gap: 12px;
}

.ml {
  margin-left: 6px;
}

.qr-box {
  text-align: center;
}

.qr-img {
  width: 220px;
  height: 220px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.qr-tip {
  margin: 10px 0 0;
  font-size: 12px;
  color: #9ca3af;
}
</style>
