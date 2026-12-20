<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { fetchDepartments } from '@/api/system'
import {
  createEquipment,
  deleteEquipment,
  fetchCategoryTree,
  fetchEquipmentPage,
  fetchLocationTree,
  fetchQrCodeBlob,
  updateEquipment
} from '@/api/equipment'
import type { CategoryNode, Equipment, EquipmentPayload, LocationNode } from '@/types/equipment'
import type { Department } from '@/types/system'

const router = useRouter()
const auth = useAuthStore()
const meta = useMetaStore()

const canEdit = computed(() => auth.user?.role === 'EQUIP_MANAGER')

const loading = ref(false)
const rows = ref<Equipment[]>([])
const total = ref(0)
const departments = ref<Department[]>([])
const categoryTree = ref<CategoryNode[]>([])
const locationTree = ref<LocationNode[]>([])

const query = reactive({
  keyword: '',
  deptId: undefined as number | undefined,
  categoryId: undefined as number | undefined,
  status: '',
  pageNum: 1,
  pageSize: 10
})

const statusOptions = computed(() => meta.options('equipmentStatus'))

function cleanParams(source: Record<string, unknown>): Record<string, unknown> {
  return Object.fromEntries(
    Object.entries(source).filter(([, value]) => value !== '' && value !== undefined && value !== null)
  )
}

async function load() {
  loading.value = true
  try {
    const page = await fetchEquipmentPage(cleanParams({ ...query }))
    rows.value = page.list
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.deptId = undefined
  query.categoryId = undefined
  query.status = ''
  query.pageNum = 1
  void load()
}

function statusTag(status: string): 'success' | 'warning' | 'info' | 'danger' {
  if (status === 'RUNNING') return 'success'
  if (status === 'MAINTENANCE') return 'warning'
  if (status === 'SCRAPPED') return 'danger'
  return 'info'
}

// --------------------------------------------------------------- 下拉树数据

interface SelectNode {
  id: number
  name: string
  disabled?: boolean
  children?: SelectNode[]
}

function toLocationNodes(nodes: LocationNode[]): SelectNode[] {
  return nodes.map((node) => ({
    id: node.id,
    name: node.code ? `${node.name}（${node.code}）` : node.name,
    disabled: node.level !== 3,
    children: node.children?.length ? toLocationNodes(node.children) : undefined
  }))
}

function toCategoryNodes(nodes: CategoryNode[]): SelectNode[] {
  return nodes.map((node) => ({
    id: node.id,
    name: node.name,
    children: node.children?.length ? toCategoryNodes(node.children) : undefined
  }))
}

const locationOptions = computed(() => toLocationNodes(locationTree.value))
const categoryOptions = computed(() => toCategoryNodes(categoryTree.value))

// ---------------------------------------------------------------- 新增/编辑

interface EquipmentForm {
  id?: number
  name: string
  categoryId: number | null
  locationId: number | null
  model: string
  manufacturer: string
  purchaseDate: string
  remark: string
}

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<EquipmentForm>({
  name: '',
  categoryId: null,
  locationId: null,
  model: '',
  manufacturer: '',
  purchaseDate: '',
  remark: ''
})
const isEdit = computed(() => Boolean(form.id))

const rules: FormRules = {
  name: [
    { required: true, message: '请输入设备名称', trigger: 'blur' },
    { min: 2, max: 40, message: '长度 2~40 个字符', trigger: 'blur' }
  ],
  categoryId: [{ required: true, message: '请选择设备分类', trigger: 'change' }],
  locationId: [{ required: true, message: '请选择产线位置', trigger: 'change' }]
}

function resetForm() {
  form.id = undefined
  form.name = ''
  form.categoryId = null
  form.locationId = null
  form.model = ''
  form.manufacturer = ''
  form.purchaseDate = ''
  form.remark = ''
  formRef.value?.clearValidate()
}

function openCreate() {
  resetForm()
  dialogVisible.value = true
}

function openEdit(row: Equipment) {
  resetForm()
  form.id = row.id
  form.name = row.name
  form.categoryId = row.categoryId
  form.locationId = row.locationId
  form.model = row.model ?? ''
  form.manufacturer = row.manufacturer ?? ''
  form.purchaseDate = row.purchaseDate ?? ''
  form.remark = row.remark ?? ''
  dialogVisible.value = true
}

async function submit() {
  const instance = formRef.value
  if (!instance) return
  const valid = await instance.validate().catch(() => false)
  if (!valid) return

  const payload: EquipmentPayload = {
    name: form.name.trim(),
    categoryId: form.categoryId,
    locationId: form.locationId,
    model: form.model.trim() || undefined,
    manufacturer: form.manufacturer.trim() || undefined,
    purchaseDate: form.purchaseDate || null,
    remark: form.remark.trim() || undefined
  }
  submitting.value = true
  try {
    if (isEdit.value && form.id) {
      await updateEquipment(form.id, payload)
      ElMessage.success('设备已更新')
    } else {
      const created = await createEquipment(payload)
      ElMessage.success(`设备已创建：${created.code}`)
    }
    dialogVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: Equipment) {
  try {
    await ElMessageBox.confirm(
      `确认删除设备「${row.name}（${row.code}）」？存在活动工单时服务端会拒绝。`,
      '删除设备',
      { type: 'warning' }
    )
  } catch {
    return
  }
  await deleteEquipment(row.id)
  ElMessage.success('设备已删除')
  await load()
}

// ------------------------------------------------------------------ 二维码

const qrVisible = ref(false)
const qrTitle = ref('')
const qrUrl = ref('')
const qrLoading = ref(false)
const qrCode = ref('')

async function openQr(row: Equipment) {
  qrTitle.value = `${row.name}（${row.code}）`
  qrCode.value = row.code
  qrVisible.value = true
  qrLoading.value = true
  if (qrUrl.value) {
    URL.revokeObjectURL(qrUrl.value)
    qrUrl.value = ''
  }
  try {
    const blob = await fetchQrCodeBlob(row.id)
    qrUrl.value = URL.createObjectURL(blob)
  } finally {
    qrLoading.value = false
  }
}

function downloadQr() {
  if (!qrUrl.value) return
  const link = document.createElement('a')
  link.href = qrUrl.value
  link.download = `${qrCode.value}.png`
  link.click()
}

function goDetail(row: Equipment) {
  void router.push(`/equipment/${row.id}`)
}

onMounted(async () => {
  await meta.ensureLoaded()
  const [depts, categories, locations] = await Promise.all([
    fetchDepartments(),
    fetchCategoryTree(),
    fetchLocationTree()
  ])
  departments.value = depts
  categoryTree.value = categories
  locationTree.value = locations
  await load()
})
</script>

<template>
  <div class="page-wrap">
    <div class="page-card">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="设备编码 / 名称 / 型号" clearable style="width: 220px"
          @keyup.enter="query.pageNum = 1; load()" />
        <el-select v-model="query.deptId" placeholder="车间" clearable style="width: 140px">
          <el-option v-for="dept in departments" :key="dept.id" :label="dept.name" :value="dept.id" />
        </el-select>
        <el-select v-model="query.categoryId" placeholder="分类" clearable style="width: 140px">
          <el-option v-for="item in categoryTree" :key="item.id" :label="item.name" :value="item.id" />
        </el-select>
        <el-select v-model="query.status" placeholder="状态" clearable style="width: 130px">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-button type="primary" @click="query.pageNum = 1; load()">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <div class="spacer" />
        <el-button v-if="canEdit" type="primary" @click="openCreate">新增设备</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border empty-text="暂无设备">
        <el-table-column prop="code" label="设备编码" width="150" />
        <el-table-column prop="name" label="设备名称" min-width="150" />
        <el-table-column prop="locationPath" label="位置路径" min-width="200">
          <template #default="{ row }">{{ row.locationPath || '—' }}</template>
        </el-table-column>
        <el-table-column prop="categoryName" label="分类" width="120" />
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small">{{ row.statusLabel }}</el-tag>
            <el-tag v-if="row.manualMaintenance" class="warn-tag" type="warning" size="small" effect="plain">
              待恢复
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="goDetail(row)">详情</el-button>
            <el-button link type="primary" @click="openQr(row)">二维码</el-button>
            <template v-if="canEdit">
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" class="pager"
        :total="total" :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next, jumper"
        @current-change="load" @size-change="query.pageNum = 1; load()" />
    </div>

    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑设备' : '新增设备'" width="560px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="设备名称" prop="name">
          <el-input v-model="form.name" maxlength="40" />
        </el-form-item>
        <el-form-item label="设备分类" prop="categoryId">
          <el-tree-select v-model="form.categoryId" :data="categoryOptions" node-key="id" check-strictly
            :props="{ label: 'name', children: 'children' }" default-expand-all :render-after-expand="false"
            placeholder="请选择分类" style="width: 100%" />
        </el-form-item>
        <el-form-item label="产线位置" prop="locationId">
          <el-tree-select v-model="form.locationId" :data="locationOptions" node-key="id" check-strictly
            :props="{ label: 'name', children: 'children', disabled: 'disabled' }" default-expand-all
            :render-after-expand="false" placeholder="只能选择三级产线" style="width: 100%" />
        </el-form-item>
        <el-form-item label="型号">
          <el-input v-model="form.model" maxlength="40" />
        </el-form-item>
        <el-form-item label="制造商">
          <el-input v-model="form.manufacturer" maxlength="60" />
        </el-form-item>
        <el-form-item label="购置日期">
          <el-date-picker v-model="form.purchaseDate" type="date" value-format="YYYY-MM-DD" placeholder="选择日期"
            style="width: 100%" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="200" show-word-limit />
        </el-form-item>
        <el-alert v-if="!isEdit" type="info" :closable="false" show-icon
          title="设备编码由后端按「EQ-分类码-4位序号」自动生成，状态默认运行中。" />
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="qrVisible" title="设备二维码" width="360px">
      <div class="qr-box" v-loading="qrLoading">
        <p class="qr-title">{{ qrTitle }}</p>
        <img v-if="qrUrl" :src="qrUrl" alt="设备二维码" class="qr-img" />
        <p class="qr-tip">扫码进入 H5 报修入口，二维码内容为 EMS_QR_ENTRY_URL + 设备编码。</p>
      </div>
      <template #footer>
        <el-button @click="qrVisible = false">关闭</el-button>
        <el-button type="primary" :disabled="!qrUrl" @click="downloadQr">下载 PNG</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-wrap {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.spacer {
  flex: 1;
}

.pager {
  margin-top: 14px;
  justify-content: flex-end;
}

.warn-tag {
  margin-left: 4px;
}

.qr-box {
  text-align: center;
}

.qr-title {
  margin: 0 0 12px;
  font-size: 14px;
  font-weight: 600;
}

.qr-img {
  width: 220px;
  height: 220px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
}

.qr-tip {
  margin: 12px 0 0;
  font-size: 12px;
  color: #9ca3af;
  line-height: 1.7;
}
</style>
