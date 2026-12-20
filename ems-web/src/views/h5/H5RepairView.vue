<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type UploadRequestOptions } from 'element-plus'
import service from '@/api/request'
import { scanEquipment } from '@/api/equipment'
import { submitRepair } from '@/api/repair'
import { submitSupplement } from '@/api/spare'
import type { Equipment, ScanResult } from '@/types/equipment'
import type { RepairSubmitResult } from '@/types/repair'

const route = useRoute()
const router = useRouter()

const code = ref<string>((route.query.code as string) || '')
const manualCode = ref('')
const loading = ref(false)
const scan = ref<ScanResult | null>(null)
const notFound = ref('')
const submitting = ref(false)
const result = ref<RepairSubmitResult | null>(null)
const conflict = ref<{
  orderNo?: string
  statusLabel?: string
  reporterName?: string
  activeOrderId?: number
} | null>(null)

const equipment = computed<Equipment | null>(() => scan.value?.equipment ?? null)
const activeOrder = computed(() => scan.value?.activeOrder ?? null)
const canSubmitForm = computed(() => !!equipment.value && !activeOrder.value && !notFound.value)

const form = reactive({
  faultDesc: '',
  priority: 'NORMAL',
  isDowntime: false,
  photos: [] as string[]
})

const priorities = [
  { value: 'URGENT', label: '紧急' },
  { value: 'NORMAL', label: '一般' },
  { value: 'LOW', label: '低' }
]

async function loadByCode(target: string) {
  if (!target) {
    return
  }
  loading.value = true
  notFound.value = ''
  scan.value = null
  result.value = null
  conflict.value = null
  try {
    scan.value = await scanEquipment(target)
  } catch (error: unknown) {
    const message =
      (error as { response?: { data?: { message?: string } } })?.response?.data?.message || '设备不存在或已报废'
    notFound.value = message
  } finally {
    loading.value = false
  }
}

function submitManualCode() {
  const target = manualCode.value.trim()
  if (!target) {
    ElMessage.warning('请输入设备编码或扫描二维码')
    return
  }
  code.value = target
  void loadByCode(target)
}

async function uploadPhoto(options: UploadRequestOptions) {
  const file = options.file
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('单张照片不能超过 5MB')
    return
  }
  const data = new FormData()
  data.append('file', file)
  try {
    const response = await service.post('/files/upload', data, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
    const url = response.data?.data?.url
    if (url) {
      form.photos.push(url)
      options.onSuccess?.(response.data)
    }
  } catch {
    /* 拦截器已提示 */
  }
}

function removePhoto(index: number) {
  form.photos.splice(index, 1)
}

async function submit() {
  if (!equipment.value) {
    return
  }
  if (!form.faultDesc.trim()) {
    ElMessage.warning('请填写故障描述')
    return
  }
  submitting.value = true
  try {
    const created = await submitRepair({
      equipmentId: equipment.value.id,
      faultDesc: form.faultDesc.trim(),
      priority: form.priority,
      isDowntime: form.isDowntime,
      photos: [...form.photos]
    })
    result.value = created
    scan.value = null
  } catch (error: unknown) {
    const data = (error as { response?: { data?: { data?: typeof conflict.value } } })?.response?.data?.data
    if (data && (data as { conflictType?: string }).conflictType) {
      conflict.value = data
    }
  } finally {
    submitting.value = false
  }
}

// ------------------------------------------------------------------ 补充报修（《03》5.2）
const supplementVisible = ref(false)
const supplementSubmitting = ref(false)
const supplementOrderId = ref<number | null>(null)
const supplementForm = reactive({ desc: '', photos: [] as string[] })

function goSupplement() {
  const orderId = conflict.value?.activeOrderId ?? activeOrder.value?.id
  if (!orderId) {
    ElMessage.warning('未找到活动工单，请重新扫码')
    return
  }
  supplementOrderId.value = orderId
  supplementForm.desc = ''
  supplementForm.photos = []
  supplementVisible.value = true
}

async function uploadSupplementPhoto(options: UploadRequestOptions) {
  const file = options.file
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('单张照片不能超过 5MB')
    return
  }
  const data = new FormData()
  data.append('file', file)
  try {
    const response = await service.post('/files/upload', data, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
    const url = response.data?.data?.url
    if (url) {
      supplementForm.photos.push(url)
      options.onSuccess?.(response.data)
    }
  } catch {
    /* 拦截器已提示 */
  }
}

async function submitSupplementForm() {
  if (!supplementOrderId.value) return
  if (supplementForm.desc.trim().length < 5) {
    ElMessage.warning('补充说明不少于 5 个字符')
    return
  }
  supplementSubmitting.value = true
  try {
    await submitSupplement({
      workOrderId: supplementOrderId.value,
      supplementDesc: supplementForm.desc.trim(),
      photos: [...supplementForm.photos]
    })
    supplementVisible.value = false
    ElMessage.success('已提交补充报修，等待主报修人确认')
  } catch {
    /* 拦截器已提示 */
  } finally {
    supplementSubmitting.value = false
  }
}

onMounted(() => {
  if (code.value) {
    void loadByCode(code.value)
  }
})
</script>

<template>
  <div class="h5-page">
    <header class="h5-header">
      <span class="back" @click="router.push('/h5/my')">←</span>
      <span class="title">设备报修</span>
      <span class="placeholder" />
    </header>

    <main class="h5-body" v-loading="loading">
      <!-- 结果页 -->
      <section v-if="result" class="result">
        <div class="result-icon">✓</div>
        <h3>报修成功</h3>
        <p class="result-line">工单号 <strong>{{ result.orderNo }}</strong></p>
        <p class="result-line">
          {{ result.assigneeName ? `已派给 ${result.assigneeName}` : '暂无值班人员，已通知设备管理员待调度' }}
        </p>
        <el-button type="primary" class="full" @click="router.push('/h5/my')">查看我的报修</el-button>
      </section>

      <template v-else>
        <!-- 无扫码参数时手输 -->
        <section v-if="!equipment && !notFound" class="manual-scan">
          <p class="hint">请扫描设备二维码，或输入设备编码</p>
          <el-input v-model="manualCode" placeholder="EQ-CNC-0001" clearable />
          <el-button type="primary" class="full mt12" @click="submitManualCode">查询设备</el-button>
        </section>

        <el-alert v-if="notFound" :title="notFound" type="error" :closable="false" show-icon />

        <!-- 设备卡片 -->
        <section v-if="equipment" class="equip-card">
          <div class="equip-name">{{ equipment.name }}</div>
          <div class="equip-code">{{ equipment.code }}</div>
          <div class="equip-loc">{{ equipment.locationPath || '—' }}</div>
          <el-tag size="small" :type="equipment.status === 'RUNNING' ? 'success' : 'warning'" effect="dark">
            {{ equipment.statusLabel }}
          </el-tag>
        </section>

        <!-- 已有活动工单：只显示摘要 + 补充报修 -->
        <section v-if="activeOrder" class="order-card">
          <div class="order-head">
            <span>{{ activeOrder.orderNo }}</span>
            <el-tag size="small" type="primary">{{ activeOrder.statusLabel }}</el-tag>
          </div>
          <p class="order-line">报修人：{{ activeOrder.reporterName }}</p>
          <p class="order-line">故障描述：{{ activeOrder.faultDesc }}</p>
          <p class="order-line">技术员：{{ activeOrder.assigneeName || '待调度' }}</p>
          <el-alert
            title="该设备已有报修在处理中，可提交补充报修"
            type="warning"
            :closable="false"
            show-icon
          />
          <el-button type="primary" class="full mt12" @click="goSupplement">补充报修</el-button>
        </section>

        <!-- 报修表单 -->
        <section v-if="canSubmitForm" class="form">
          <label class="label">故障描述 <span class="req">*</span></label>
          <el-input
            v-model="form.faultDesc"
            type="textarea"
            :rows="4"
            maxlength="1000"
            show-word-limit
            placeholder="请描述故障现象…"
          />

          <label class="label">紧急程度</label>
          <el-radio-group v-model="form.priority" class="prio">
            <el-radio-button v-for="item in priorities" :key="item.value" :value="item.value">
              {{ item.label }}
            </el-radio-button>
          </el-radio-group>

          <el-checkbox v-model="form.isDowntime" class="downtime">设备已停机</el-checkbox>

          <label class="label">现场照片（最多 3 张）</label>
          <div class="photo-row">
            <div v-for="(url, index) in form.photos" :key="url" class="photo-item">
              <el-image :src="url" fit="cover" class="photo" />
              <span class="remove" @click="removePhoto(index)">×</span>
            </div>
            <el-upload
              v-if="form.photos.length < 3"
              :show-file-list="false"
              :http-request="uploadPhoto"
              accept="image/png,image/jpeg"
            >
              <div class="photo-add">＋</div>
            </el-upload>
          </div>

          <el-button type="primary" class="full submit" :loading="submitting" @click="submit">
            提交报修
          </el-button>
        </section>

        <!-- 409 冲突引导 -->
        <section v-if="conflict" class="order-card">
          <el-alert title="该设备已有报修在处理中" type="warning" :closable="false" show-icon />
          <p v-if="conflict.orderNo" class="order-line">工单号：{{ conflict.orderNo }}</p>
          <p v-if="conflict.statusLabel" class="order-line">状态：{{ conflict.statusLabel }}</p>
          <p v-if="conflict.reporterName" class="order-line">报修人：{{ conflict.reporterName }}</p>
          <el-button type="primary" class="full mt12" @click="goSupplement">提交补充报修</el-button>
        </section>
      </template>
    </main>

    <el-dialog v-model="supplementVisible" title="提交补充报修" width="92%">
      <p class="hint">补充报修不会新建工单，也不会重置超时计时；需主报修人同意后并入工单。</p>
      <el-input
        v-model="supplementForm.desc"
        type="textarea"
        :rows="4"
        maxlength="1000"
        show-word-limit
        placeholder="请补充新发现的故障现象或信息（不少于 5 个字）"
      />
      <div class="mt12">
        <el-upload
          :show-file-list="false"
          accept="image/jpeg,image/png"
          :http-request="uploadSupplementPhoto"
        >
          <el-button plain>上传照片</el-button>
        </el-upload>
        <div v-if="supplementForm.photos.length" class="photos mt12">
          <el-image
            v-for="(url, index) in supplementForm.photos"
            :key="index"
            :src="url"
            :preview-src-list="supplementForm.photos"
            :initial-index="index"
            fit="cover"
            class="photo"
          />
        </div>
      </div>
      <template #footer>
        <el-button @click="supplementVisible = false">取消</el-button>
        <el-button type="primary" :loading="supplementSubmitting" @click="submitSupplementForm">
          提交
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.h5-page {
  min-height: 100vh;
  background: #f5f6f8;
  max-width: 640px;
  margin: 0 auto;
}
.h5-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 48px;
  padding: 0 12px;
  background: #fff;
  border-bottom: 1px solid #ebeef5;
  position: sticky;
  top: 0;
  z-index: 10;
}
.title {
  font-size: 16px;
  font-weight: 600;
}
.back,
.placeholder {
  width: 32px;
  font-size: 18px;
  color: #606266;
  cursor: pointer;
}
.h5-body {
  padding: 12px;
}
.hint {
  color: #909399;
  font-size: 13px;
  margin-bottom: 8px;
}
.full {
  width: 100%;
}
.mt12 {
  margin-top: 12px;
}
.equip-card {
  background: #fff;
  border-radius: 8px;
  padding: 14px;
  margin-bottom: 12px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04);
}
.equip-name {
  font-size: 16px;
  font-weight: 600;
}
.equip-code {
  color: #409eff;
  font-size: 13px;
  margin: 2px 0;
}
.equip-loc {
  color: #909399;
  font-size: 12px;
  margin-bottom: 6px;
}
.order-card,
.form,
.manual-scan,
.result {
  background: #fff;
  border-radius: 8px;
  padding: 14px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04);
}
.order-card {
  margin-bottom: 12px;
}
.order-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-weight: 600;
  margin-bottom: 6px;
}
.order-line {
  font-size: 13px;
  color: #606266;
  margin: 2px 0;
}
.label {
  display: block;
  font-size: 13px;
  color: #303133;
  margin: 12px 0 6px;
}
.req {
  color: #f56c6c;
}
.prio,
.downtime {
  margin-top: 4px;
}
.photo-row {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.photo-item {
  position: relative;
}
.photos {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.photo {
  width: 72px;
  height: 72px;
  border-radius: 6px;
}
.remove {
  position: absolute;
  top: -6px;
  right: -6px;
  width: 18px;
  height: 18px;
  line-height: 16px;
  text-align: center;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.6);
  color: #fff;
  font-size: 12px;
  cursor: pointer;
}
.photo-add {
  width: 72px;
  height: 72px;
  border: 1px dashed #dcdfe6;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #909399;
  font-size: 22px;
}
.submit {
  margin-top: 20px;
}
.result {
  text-align: center;
  padding: 32px 16px;
}
.result-icon {
  width: 48px;
  height: 48px;
  margin: 0 auto 12px;
  border-radius: 50%;
  background: #67c23a;
  color: #fff;
  font-size: 26px;
  line-height: 48px;
}
.result-line {
  color: #606266;
  font-size: 14px;
  margin: 6px 0;
}
</style>
