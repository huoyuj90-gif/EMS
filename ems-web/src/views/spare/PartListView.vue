<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import {
  adjustStock,
  createPart,
  deletePart,
  fetchParts,
  fetchStockLogs,
  updatePart
} from '@/api/spare'
import type { PartRow, StockLogRow } from '@/types/spare'

const auth = useAuthStore()
const canManage = computed(() => auth.user?.role === 'EQUIP_MANAGER')

const loading = ref(false)
const rows = ref<PartRow[]>([])
const total = ref(0)
const query = reactive({
  keyword: '',
  lowStock: false,
  pageNum: 1,
  pageSize: 10
})

async function load() {
  loading.value = true
  try {
    const page = await fetchParts({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      lowStock: query.lowStock || undefined
    })
    rows.value = page.list
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.lowStock = false
  query.pageNum = 1
  void load()
}

// ------------------------------------------------------------------ 新增 / 编辑
const formRef = ref<FormInstance>()
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const form = reactive({
  name: '',
  spec: '',
  unit: '个',
  price: 0,
  stockQty: 0,
  safetyStock: 0
})

const rules: FormRules = {
  name: [{ required: true, message: '请填写备件名称', trigger: 'blur' }],
  price: [{ required: true, message: '请填写单价', trigger: 'blur' }]
}

function openCreate() {
  editingId.value = null
  form.name = ''
  form.spec = ''
  form.unit = '个'
  form.price = 0
  form.stockQty = 0
  form.safetyStock = 0
  dialogVisible.value = true
}

function openEdit(row: PartRow) {
  editingId.value = row.id
  form.name = row.name
  form.spec = row.spec ?? ''
  form.unit = row.unit
  form.price = row.price
  form.stockQty = row.stockQty
  form.safetyStock = row.safetyStock
  dialogVisible.value = true
}

async function submitForm() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    if (editingId.value == null) {
      await createPart({
        name: form.name.trim(),
        spec: form.spec.trim() || undefined,
        unit: form.unit.trim() || undefined,
        price: form.price,
        stockQty: form.stockQty,
        safetyStock: form.safetyStock
      })
      ElMessage.success('备件已新增')
    } else {
      await updatePart(editingId.value, {
        name: form.name.trim(),
        spec: form.spec.trim() || undefined,
        unit: form.unit.trim() || undefined,
        price: form.price,
        safetyStock: form.safetyStock
      })
      ElMessage.success('备件已更新')
    }
    dialogVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

async function remove(row: PartRow) {
  try {
    await ElMessageBox.confirm(`确认删除备件「${row.name}」？有领用记录的备件不可删除。`, '删除确认', {
      type: 'warning'
    })
  } catch {
    return
  }
  try {
    await deletePart(row.id)
    ElMessage.success('已删除')
    await load()
  } catch {
    /* 拦截器已提示 */
  }
}

// ------------------------------------------------------------------ 库存调整
const adjustVisible = ref(false)
const adjustTarget = ref<PartRow | null>(null)
const adjustForm = reactive({ changeType: 'IN' as 'IN' | 'ADJUST', quantity: 1, remark: '' })

function openAdjust(row: PartRow) {
  adjustTarget.value = row
  adjustForm.changeType = 'IN'
  adjustForm.quantity = 1
  adjustForm.remark = ''
  adjustVisible.value = true
}

async function submitAdjust() {
  if (!adjustTarget.value) return
  if (!adjustForm.quantity) {
    ElMessage.warning('请填写调整数量')
    return
  }
  submitting.value = true
  try {
    await adjustStock(adjustTarget.value.id, {
      changeType: adjustForm.changeType,
      quantity: Number(adjustForm.quantity),
      remark: adjustForm.remark.trim() || undefined
    })
    ElMessage.success('库存已调整')
    adjustVisible.value = false
    await load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

// ------------------------------------------------------------------ 流水抽屉
const logsVisible = ref(false)
const logsLoading = ref(false)
const logs = ref<StockLogRow[]>([])
const logsTotal = ref(0)
const logsPart = ref<PartRow | null>(null)
const logsPage = reactive({ pageNum: 1, pageSize: 20 })

async function openLogs(row: PartRow) {
  logsPart.value = row
  logsPage.pageNum = 1
  logsVisible.value = true
  await loadLogs()
}

async function loadLogs() {
  if (!logsPart.value) return
  logsLoading.value = true
  try {
    const page = await fetchStockLogs(logsPart.value.id, logsPage.pageNum, logsPage.pageSize)
    logs.value = page.list
    logsTotal.value = page.total
  } finally {
    logsLoading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <el-card shadow="never">
      <div class="toolbar">
        <el-input
          v-model="query.keyword"
          placeholder="备件名称 / 编号 / 规格"
          clearable
          style="width: 240px"
          @keyup.enter="query.pageNum = 1; load()"
        />
        <el-checkbox v-model="query.lowStock" @change="query.pageNum = 1; load()">仅看低于安全库存</el-checkbox>
        <el-button type="primary" @click="query.pageNum = 1; load()">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <div class="spacer" />
        <el-button v-if="canManage" type="primary" @click="openCreate">新增备件</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border stripe>
        <el-table-column prop="partNo" label="编号" width="110" />
        <el-table-column prop="name" label="名称" min-width="150" />
        <el-table-column prop="spec" label="规格型号" min-width="150" />
        <el-table-column prop="unit" label="单位" width="70" />
        <el-table-column prop="price" label="单价(元)" width="100" align="right" />
        <el-table-column prop="stockQty" label="当前库存" width="100" align="right">
          <template #default="{ row }">
            <span :class="{ danger: row.lowStock }">{{ row.stockQty }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="safetyStock" label="安全库存" width="100" align="right" />
        <el-table-column label="库存状态" width="110">
          <template #default="{ row }">
            <el-tag v-if="row.lowStock" type="danger" size="small">库存不足</el-tag>
            <el-tag v-else type="success" size="small">正常</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openLogs(row)">流水</el-button>
            <template v-if="canManage">
              <el-button link type="primary" @click="openAdjust(row)">库存调整</el-button>
              <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button link type="danger" @click="remove(row)">删除</el-button>
            </template>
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
          @current-change="load"
          @size-change="query.pageNum = 1; load()"
        />
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId == null ? '新增备件' : '编辑备件'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" maxlength="64" />
        </el-form-item>
        <el-form-item label="规格型号">
          <el-input v-model="form.spec" maxlength="128" />
        </el-form-item>
        <el-form-item label="单位">
          <el-input v-model="form.unit" maxlength="16" />
        </el-form-item>
        <el-form-item label="单价(元)" prop="price">
          <el-input-number v-model="form.price" :min="0" :precision="2" :step="10" style="width: 100%" />
        </el-form-item>
        <el-form-item v-if="editingId == null" label="初始库存">
          <el-input-number v-model="form.stockQty" :min="0" :step="1" style="width: 100%" />
          <span class="sub">大于 0 时自动写入一条入库流水</span>
        </el-form-item>
        <el-form-item label="安全库存">
          <el-input-number v-model="form.safetyStock" :min="0" :step="1" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="adjustVisible" title="库存调整" width="480px">
      <el-form label-width="90px">
        <el-form-item label="备件">
          <span>{{ adjustTarget?.name }}（当前库存 {{ adjustTarget?.stockQty }}）</span>
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="adjustForm.changeType">
            <el-radio value="IN">入库</el-radio>
            <el-radio value="ADJUST">盘盈盘亏</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="adjustForm.changeType === 'IN' ? '入库数量' : '调整差值'">
          <el-input-number v-model="adjustForm.quantity" :min="adjustForm.changeType === 'IN' ? 1 : -9999" :step="1" style="width: 100%" />
          <span v-if="adjustForm.changeType === 'ADJUST'" class="sub">可正可负，调整后库存不得为负</span>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="adjustForm.remark" type="textarea" :rows="2" maxlength="200" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adjustVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitAdjust">确认调整</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="logsVisible" :title="`库存流水 · ${logsPart?.name ?? ''}`" size="52%">
      <el-table v-loading="logsLoading" :data="logs" border stripe>
        <el-table-column prop="createdAt" label="时间" width="170" />
        <el-table-column prop="changeTypeLabel" label="类型" width="100" />
        <el-table-column prop="quantity" label="数量" width="80" align="right" />
        <el-table-column label="变动" width="120" align="center">
          <template #default="{ row }">{{ row.beforeQty }} → {{ row.afterQty }}</template>
        </el-table-column>
        <el-table-column prop="operatorName" label="操作人" width="110" />
        <el-table-column prop="remark" label="备注" min-width="160" />
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="logsPage.pageNum"
          v-model:page-size="logsPage.pageSize"
          :total="logsTotal"
          layout="total, prev, pager, next"
          @current-change="loadLogs"
        />
      </div>
    </el-drawer>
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
  gap: 12px;
  margin-bottom: 12px;
}
.spacer {
  flex: 1;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
.danger {
  color: #f56c6c;
  font-weight: 600;
}
.sub {
  color: #909399;
  font-size: 12px;
  margin-left: 8px;
}
</style>
