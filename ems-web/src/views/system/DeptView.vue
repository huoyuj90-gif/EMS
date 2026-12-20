<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { createDepartment, deleteDepartment, fetchDepartments, updateDepartment } from '@/api/system'
import type { Department, DepartmentPayload } from '@/types/system'

const loading = ref(false)
const rows = ref<Department[]>([])

async function load() {
  loading.value = true
  try {
    rows.value = await fetchDepartments()
  } finally {
    loading.value = false
  }
}

interface DeptForm {
  id?: number
  name: string
  code: string
  sortOrder: number
  status: number
}

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<DeptForm>({ name: '', code: '', sortOrder: 1, status: 1 })
const isEdit = computed(() => Boolean(form.id))

const rules: FormRules = {
  name: [
    { required: true, message: '请输入车间名称', trigger: 'blur' },
    { min: 2, max: 20, message: '长度 2~20 个字符', trigger: 'blur' }
  ],
  code: [
    { required: true, message: '请输入车间编码', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_-]{1,20}$/, message: '1~20 位字母、数字、下划线或短横线', trigger: 'blur' }
  ]
}

function resetForm() {
  form.id = undefined
  form.name = ''
  form.code = ''
  form.sortOrder = 1
  form.status = 1
  formRef.value?.clearValidate()
}

function openCreate() {
  resetForm()
  dialogVisible.value = true
}

function openEdit(row: Department) {
  resetForm()
  form.id = row.id
  form.name = row.name
  form.code = row.code
  form.sortOrder = row.sortOrder
  form.status = row.status
  dialogVisible.value = true
}

async function submit() {
  const instance = formRef.value
  if (!instance) return
  const valid = await instance.validate().catch(() => false)
  if (!valid) return

  const payload: DepartmentPayload = {
    name: form.name.trim(),
    code: form.code.trim(),
    sortOrder: form.sortOrder,
    status: form.status
  }
  submitting.value = true
  try {
    if (isEdit.value && form.id) {
      await updateDepartment(form.id, payload)
      ElMessage.success('车间已更新')
    } else {
      await createDepartment(payload)
      ElMessage.success('车间已创建')
    }
    dialogVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: Department) {
  try {
    await ElMessageBox.confirm(
      `确认删除车间「${row.name}」？车间下仍有用户或设备时服务端会拒绝。`,
      '删除车间',
      { type: 'warning' }
    )
  } catch {
    return
  }
  await deleteDepartment(row.id)
  ElMessage.success('车间已删除')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="toolbar">
      <div class="tip">
        车间编码创建后不可修改；<strong>二级位置编码需与车间编码一致</strong>（如 D01），设备归属由位置反查车间。
      </div>
      <div class="spacer" />
      <el-button type="primary" @click="openCreate">新增车间</el-button>
    </div>

    <el-table v-loading="loading" :data="rows" border empty-text="暂无车间">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="name" label="车间名称" width="160" />
      <el-table-column prop="code" label="编码" width="110" />
      <el-table-column prop="sortOrder" label="排序" width="80" align="center" />
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small" effect="plain">
            {{ row.status === 1 ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="在册用户" width="100" align="center">
        <template #default="{ row }">{{ row.userCount }}</template>
      </el-table-column>
      <el-table-column prop="createdAt" label="创建时间" width="170" />
      <el-table-column label="操作" min-width="140">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" :disabled="row.userCount > 0" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑车间' : '新增车间'" width="460px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="车间名称" prop="name">
          <el-input v-model="form.name" maxlength="20" />
        </el-form-item>
        <el-form-item label="车间编码" prop="code">
          <el-input v-model="form.code" :disabled="isEdit" placeholder="如 D01" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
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
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.tip {
  font-size: 12px;
  color: #6b7280;
}

.spacer {
  flex: 1;
}
</style>
