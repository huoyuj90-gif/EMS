<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { createDictItem, deleteDictItem, fetchDictPage, updateDictItem } from '@/api/system'
import type { DictItem, DictItemPayload } from '@/types/system'

const loading = ref(false)
const rows = ref<DictItem[]>([])
const total = ref(0)

const query = reactive({
  typeCode: '',
  keyword: '',
  pageNum: 1,
  pageSize: 10
})

async function load() {
  loading.value = true
  try {
    const page = await fetchDictPage({
      typeCode: query.typeCode || undefined,
      keyword: query.keyword || undefined,
      pageNum: query.pageNum,
      pageSize: query.pageSize
    })
    rows.value = page.list
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.typeCode = ''
  query.keyword = ''
  query.pageNum = 1
  void load()
}

interface DictForm {
  id?: number
  typeCode: string
  typeName: string
  itemCode: string
  itemLabel: string
  sortOrder: number
  status: number
  remark: string
}

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<DictForm>({
  typeCode: '',
  typeName: '',
  itemCode: '',
  itemLabel: '',
  sortOrder: 1,
  status: 1,
  remark: ''
})
const isEdit = computed(() => Boolean(form.id))

const rules: FormRules = {
  typeCode: [{ required: true, message: '请输入字典类型编码', trigger: 'blur' }],
  typeName: [{ required: true, message: '请输入字典类型名称', trigger: 'blur' }],
  itemCode: [{ required: true, message: '请输入字典项编码', trigger: 'blur' }],
  itemLabel: [{ required: true, message: '请输入显示名称', trigger: 'blur' }]
}

function resetForm() {
  form.id = undefined
  form.typeCode = ''
  form.typeName = ''
  form.itemCode = ''
  form.itemLabel = ''
  form.sortOrder = 1
  form.status = 1
  form.remark = ''
  formRef.value?.clearValidate()
}

function openCreate() {
  resetForm()
  dialogVisible.value = true
}

function openEdit(row: DictItem) {
  resetForm()
  form.id = row.id
  form.typeCode = row.typeCode
  form.typeName = row.typeName
  form.itemCode = row.itemCode
  form.itemLabel = row.itemLabel
  form.sortOrder = row.sortOrder
  form.status = row.status
  form.remark = row.remark ?? ''
  dialogVisible.value = true
}

async function submit() {
  const instance = formRef.value
  if (!instance) return
  const valid = await instance.validate().catch(() => false)
  if (!valid) return

  const payload: DictItemPayload = {
    typeCode: form.typeCode.trim(),
    typeName: form.typeName.trim(),
    itemCode: form.itemCode.trim(),
    itemLabel: form.itemLabel.trim(),
    sortOrder: form.sortOrder,
    status: form.status,
    remark: form.remark.trim() || undefined
  }
  submitting.value = true
  try {
    if (isEdit.value && form.id) {
      await updateDictItem(form.id, payload)
      ElMessage.success('字典项已更新')
    } else {
      await createDictItem(payload)
      ElMessage.success('字典项已创建')
    }
    dialogVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: DictItem) {
  try {
    await ElMessageBox.confirm(`确认删除字典项「${row.typeName} / ${row.itemLabel}」？`, '删除字典项', {
      type: 'warning'
    })
  } catch {
    return
  }
  await deleteDictItem(row.id)
  ElMessage.success('字典项已删除')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page-wrap">
    <div class="page-card">
      <div class="toolbar">
        <el-input v-model="query.typeCode" placeholder="字典类型编码，如 FAULT_TYPE" clearable style="width: 220px"
          @keyup.enter="query.pageNum = 1; load()" />
        <el-input v-model="query.keyword" placeholder="编码 / 名称关键字" clearable style="width: 200px"
          @keyup.enter="query.pageNum = 1; load()" />
        <el-button type="primary" @click="query.pageNum = 1; load()">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <div class="spacer" />
        <el-button type="primary" @click="openCreate">新增字典项</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border empty-text="暂无字典项">
        <el-table-column prop="typeCode" label="类型编码" width="160" />
        <el-table-column prop="typeName" label="类型名称" width="150" />
        <el-table-column prop="itemCode" label="项编码" width="140" />
        <el-table-column prop="itemLabel" label="显示名称" width="150" />
        <el-table-column prop="sortOrder" label="排序" width="80" align="center" />
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small" effect="plain">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="160">
          <template #default="{ row }">{{ row.remark || '—' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" class="pager"
        :total="total" :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next, jumper"
        @current-change="load" @size-change="query.pageNum = 1; load()" />
    </div>

    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑字典项' : '新增字典项'" width="520px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="类型编码" prop="typeCode">
          <el-input v-model="form.typeCode" maxlength="40" />
        </el-form-item>
        <el-form-item label="类型名称" prop="typeName">
          <el-input v-model="form.typeName" maxlength="40" />
        </el-form-item>
        <el-form-item label="字典项编码" prop="itemCode">
          <el-input v-model="form.itemCode" maxlength="40" />
        </el-form-item>
        <el-form-item label="显示名称" prop="itemLabel">
          <el-input v-model="form.itemLabel" maxlength="40" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="200" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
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
</style>
