<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { useMetaStore } from '@/stores/meta'
import { useAuthStore } from '@/stores/auth'
import {
  createUser,
  deleteUser,
  fetchDepartments,
  fetchUserPage,
  resetUserPassword,
  updateUser,
  updateUserStatus
} from '@/api/system'
import type { Department, UserCreatePayload, UserRow, UserUpdatePayload } from '@/types/system'
import type { Role } from '@/types/auth'

const meta = useMetaStore()
const auth = useAuthStore()

const loading = ref(false)
const rows = ref<UserRow[]>([])
const total = ref(0)
const departments = ref<Department[]>([])

const query = reactive({
  keyword: '',
  role: '',
  deptId: undefined as number | undefined,
  status: undefined as number | undefined,
  pageNum: 1,
  pageSize: 10
})

function cleanParams(source: Record<string, unknown>): Record<string, unknown> {
  return Object.fromEntries(
    Object.entries(source).filter(([, value]) => value !== '' && value !== undefined && value !== null)
  )
}

async function load() {
  loading.value = true
  try {
    const page = await fetchUserPage(cleanParams({ ...query }))
    rows.value = page.list
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.keyword = ''
  query.role = ''
  query.deptId = undefined
  query.status = undefined
  query.pageNum = 1
  void load()
}

// ------------------------------------------------------------------ 新增/编辑

interface UserForm {
  id?: number
  username: string
  realName: string
  phone: string
  role: Role | ''
  deptId: number | null
  isSupervisor: boolean
  password: string
}

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<UserForm>({
  username: '',
  realName: '',
  phone: '',
  role: '',
  deptId: null,
  isSupervisor: false,
  password: ''
})

const isEdit = computed(() => Boolean(form.id))
const needDept = computed(() => form.role === 'TECHNICIAN' || form.role === 'OPERATOR')
/** is_supervisor 仅 OPERATOR 可设（《02》sys_user 约束） */
const allowSupervisor = computed(() => form.role === 'OPERATOR')

const roleOptions = computed(() => meta.options('role'))

const rules = computed<FormRules>(() => ({
  username: [
    { required: true, message: '请输入登录账号', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{4,20}$/, message: '4~20 位字母、数字或下划线', trigger: 'blur' }
  ],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  phone: [{ pattern: /^\d{6,20}$/, message: '手机号格式不正确', trigger: 'blur' }],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }],
  deptId: [
    {
      validator: (_rule, value, callback) => {
        if (needDept.value && !value) {
          callback(new Error('技术员 / 生产人员必须归属车间'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  password: [
    {
      validator: (_rule, value, callback) => {
        if (!isEdit.value && String(value ?? '').length < 6) {
          callback(new Error('初始密码至少 6 位'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}))

function resetForm() {
  form.id = undefined
  form.username = ''
  form.realName = ''
  form.phone = ''
  form.role = ''
  form.deptId = null
  form.isSupervisor = false
  form.password = ''
  formRef.value?.clearValidate()
}

function openCreate() {
  resetForm()
  dialogVisible.value = true
}

function openEdit(row: UserRow) {
  resetForm()
  form.id = row.id
  form.username = row.username
  form.realName = row.realName
  form.phone = row.phone ?? ''
  form.role = row.role
  form.deptId = row.deptId ?? null
  form.isSupervisor = row.isSupervisor
  form.password = ''
  dialogVisible.value = true
}

async function submit() {
  const instance = formRef.value
  if (!instance) return
  const valid = await instance.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    if (isEdit.value && form.id) {
      const payload: UserUpdatePayload = {
        realName: form.realName.trim(),
        phone: form.phone.trim() || undefined,
        role: form.role as Role,
        deptId: needDept.value ? form.deptId : null,
        isSupervisor: allowSupervisor.value ? form.isSupervisor : false
      }
      await updateUser(form.id, payload)
      ElMessage.success('用户已更新')
    } else {
      const payload: UserCreatePayload = {
        username: form.username.trim(),
        realName: form.realName.trim(),
        phone: form.phone.trim() || undefined,
        role: form.role as Role,
        deptId: needDept.value ? form.deptId : null,
        isSupervisor: allowSupervisor.value ? form.isSupervisor : false,
        password: form.password || '123456'
      }
      await createUser(payload)
      ElMessage.success('用户已创建')
    }
    dialogVisible.value = false
    await load()
  } finally {
    submitting.value = false
  }
}

// ------------------------------------------------------------------ 行操作

async function toggleStatus(row: UserRow) {
  const target = row.status === 1 ? 0 : 1
  const action = target === 1 ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(`确认${action}账号「${row.realName}（${row.username}）」？`, `${action}账号`, {
      type: 'warning'
    })
  } catch {
    return
  }
  await updateUserStatus(row.id, target)
  ElMessage.success(`已${action}`)
  await load()
}

async function handleResetPassword(row: UserRow) {
  try {
    await ElMessageBox.confirm(`确认将「${row.realName}」的密码重置为 123456？`, '重置密码', { type: 'warning' })
  } catch {
    return
  }
  await resetUserPassword(row.id)
  ElMessage.success('密码已重置为 123456')
}

async function handleDelete(row: UserRow) {
  try {
    await ElMessageBox.confirm(
      `确认删除账号「${row.realName}（${row.username}）」？存在未完成工单引用时服务端会拒绝。`,
      '删除用户',
      { type: 'warning' }
    )
  } catch {
    return
  }
  await deleteUser(row.id)
  ElMessage.success('用户已删除')
  await load()
}

function roleLabel(row: UserRow) {
  return row.roleLabel || meta.labelOf('role', row.role)
}

function isSelf(row: UserRow) {
  return auth.user?.id === row.id
}

onMounted(async () => {
  await meta.ensureLoaded()
  departments.value = await fetchDepartments()
  await load()
})
</script>

<template>
  <div class="page-wrap">
    <div class="page-card">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="账号 / 姓名 / 手机号" clearable style="width: 220px"
          @keyup.enter="query.pageNum = 1; load()" />
        <el-select v-model="query.role" placeholder="角色" clearable style="width: 150px">
          <el-option v-for="item in roleOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-select v-model="query.deptId" placeholder="车间" clearable style="width: 150px">
          <el-option v-for="dept in departments" :key="dept.id" :label="dept.name" :value="dept.id" />
        </el-select>
        <el-select v-model="query.status" placeholder="状态" clearable style="width: 120px">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button type="primary" @click="query.pageNum = 1; load()">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <div class="spacer" />
        <el-button type="primary" @click="openCreate">新增用户</el-button>
      </div>

      <el-table v-loading="loading" :data="rows" border size="default" empty-text="暂无用户">
        <el-table-column prop="username" label="登录账号" width="130" />
        <el-table-column prop="realName" label="姓名" width="110" />
        <el-table-column prop="phone" label="手机号" width="130">
          <template #default="{ row }">{{ row.phone || '—' }}</template>
        </el-table-column>
        <el-table-column label="角色" width="120">
          <template #default="{ row }">{{ roleLabel(row) }}</template>
        </el-table-column>
        <el-table-column label="车间" width="120">
          <template #default="{ row }">{{ row.deptName || '—' }}</template>
        </el-table-column>
        <el-table-column label="主管" width="80" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.isSupervisor" type="warning" size="small" effect="plain">主管</el-tag>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90" align="center">
          <template #default="{ row }">
            <el-switch :model-value="row.status === 1" :disabled="isSelf(row)" @change="toggleStatus(row)" />
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="创建时间" width="170" />
        <el-table-column label="操作" min-width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="handleResetPassword(row)">重置密码</el-button>
            <el-button link type="danger" :disabled="isSelf(row)" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination v-model:current-page="query.pageNum" v-model:page-size="query.pageSize" class="pager"
        :total="total" :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next, jumper"
        @current-change="load" @size-change="query.pageNum = 1; load()" />
    </div>

    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑用户' : '新增用户'" width="520px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="92px">
        <el-form-item label="登录账号" prop="username">
          <el-input v-model="form.username" :disabled="isEdit" placeholder="4~20 位字母/数字/下划线" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="form.realName" maxlength="20" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" maxlength="20" />
        </el-form-item>
        <el-form-item label="角色" prop="role">
          <el-select v-model="form.role" placeholder="请选择角色" style="width: 100%" @change="form.isSupervisor = false">
            <el-option v-for="item in roleOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="needDept" label="所属车间" prop="deptId">
          <el-select v-model="form.deptId" placeholder="请选择车间" style="width: 100%">
            <el-option v-for="dept in departments.filter((d) => d.status === 1)" :key="dept.id" :label="dept.name"
              :value="dept.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="所属车间">
          <span class="muted">全局角色，不归属车间（由服务端置空）</span>
        </el-form-item>
        <el-form-item v-if="allowSupervisor" label="生产主管">
          <el-switch v-model="form.isSupervisor" />
          <span class="muted inline">仅 OPERATOR 可标记，主管可审本车间工单</span>
        </el-form-item>
        <el-form-item v-if="!isEdit" label="初始密码" prop="password">
          <el-input v-model="form.password" placeholder="留空则使用 123456" show-password />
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

.muted {
  color: #9ca3af;
  font-size: 12px;
}

.muted.inline {
  margin-left: 10px;
}
</style>
