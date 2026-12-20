<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { createLocation, deleteLocation, fetchLocationTree, updateLocation } from '@/api/equipment'
import type { LocationNode, LocationPayload } from '@/types/equipment'

const loading = ref(false)
const tree = ref<LocationNode[]>([])

async function load() {
  loading.value = true
  try {
    tree.value = await fetchLocationTree()
  } finally {
    loading.value = false
  }
}

interface FlatOption {
  id: number
  label: string
  level: number
}

function flatten(nodes: LocationNode[], acc: FlatOption[] = [], depth = 0): FlatOption[] {
  for (const node of nodes) {
    acc.push({ id: node.id, label: `${'　'.repeat(depth)}${node.name}（${node.levelLabel}）`, level: node.level })
    if (node.children?.length) {
      flatten(node.children, acc, depth + 1)
    }
  }
  return acc
}

const parentOptions = computed(() => flatten(tree.value))

interface LocationForm {
  id?: number
  parentId: number
  name: string
  code: string
  sortOrder: number
}

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<LocationForm>({ parentId: 0, name: '', code: '', sortOrder: 1 })
const isEdit = computed(() => Boolean(form.id))

const rules: FormRules = {
  name: [
    { required: true, message: '请输入名称', trigger: 'blur' },
    { min: 1, max: 30, message: '长度 1~30 个字符', trigger: 'blur' }
  ],
  code: [
    { required: true, message: '请输入编码', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_-]{1,30}$/, message: '1~30 位字母、数字、下划线或短横线', trigger: 'blur' }
  ]
}

function resetForm() {
  form.id = undefined
  form.parentId = 0
  form.name = ''
  form.code = ''
  form.sortOrder = 1
  formRef.value?.clearValidate()
}

function openCreateRoot() {
  resetForm()
  dialogVisible.value = true
}

function openCreateChild(row: LocationNode) {
  resetForm()
  if (row.level >= 3) {
    ElMessage.warning('位置最多三级（厂区 / 车间 / 产线），产线下不能再建子级')
    return
  }
  form.parentId = row.id
  dialogVisible.value = true
}

function openEdit(row: LocationNode) {
  resetForm()
  form.id = row.id
  form.parentId = row.parentId
  form.name = row.name
  form.code = row.code
  form.sortOrder = row.sortOrder
  dialogVisible.value = true
}

async function submit() {
  const instance = formRef.value
  if (!instance) return
  const valid = await instance.validate().catch(() => false)
  if (!valid) return

  const payload: LocationPayload = {
    parentId: form.parentId,
    name: form.name.trim(),
    code: form.code.trim(),
    sortOrder: form.sortOrder
  }
  submitting.value = true
  try {
    if (isEdit.value && form.id) {
      await updateLocation(form.id, payload)
      ElMessage.success('位置已更新')
    } else {
      await createLocation(payload)
      ElMessage.success('位置已创建')
    }
    dialogVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: LocationNode) {
  try {
    await ElMessageBox.confirm(
      `确认删除位置「${row.name}」？存在下级位置或已挂设备时服务端会拒绝。`,
      '删除位置',
      { type: 'warning' }
    )
  } catch {
    return
  }
  await deleteLocation(row.id)
  ElMessage.success('位置已删除')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page-card">
    <div class="toolbar">
      <div class="tip">
        三级结构：厂区 → 车间 → 产线。设备只能挂在<strong>产线</strong>上；二级车间编码需与「车间管理」中的编码一致（如 D01）。
      </div>
      <div class="spacer" />
      <el-button type="primary" @click="openCreateRoot">新增厂区</el-button>
    </div>

    <el-table v-loading="loading" :data="tree" row-key="id" border default-expand-all
      :tree-props="{ children: 'children' }" empty-text="暂无位置">
      <el-table-column prop="name" label="名称" min-width="220" />
      <el-table-column prop="code" label="编码" width="150" />
      <el-table-column prop="levelLabel" label="层级" width="100" align="center" />
      <el-table-column label="设备数" width="90" align="center">
        <template #default="{ row }">{{ row.equipmentCount }}</template>
      </el-table-column>
      <el-table-column prop="sortOrder" label="排序" width="80" align="center" />
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.level < 3" link type="primary" @click="openCreateChild(row)">新增子级</el-button>
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑位置' : '新增位置'" width="480px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="上级位置">
          <el-select v-model="form.parentId" :disabled="isEdit" style="width: 100%">
            <el-option label="（无，作为厂区）" :value="0" />
            <el-option v-for="item in parentOptions.filter((o) => o.level < 3)" :key="item.id" :label="item.label"
              :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" maxlength="30" />
        </el-form-item>
        <el-form-item label="编码" prop="code">
          <el-input v-model="form.code" maxlength="30" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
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
