<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { changePassword } from '@/api/auth'

const auth = useAuthStore()
const router = useRouter()

const formRef = ref<FormInstance>()
const submitting = ref(false)
const form = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const rules: FormRules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 32, message: '长度 6~32 位', trigger: 'blur' }
  ],
  confirmPassword: [
    {
      validator: (_rule, value, callback) => {
        if (!value) {
          callback(new Error('请再次输入新密码'))
          return
        }
        if (value !== form.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

async function submit() {
  const instance = formRef.value
  if (!instance) return
  const valid = await instance.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    await changePassword(form.oldPassword, form.newPassword)
    ElMessage.success('密码已修改，请使用新密码重新登录')
    await auth.logout()
    void router.replace('/login')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="page-wrap">
    <div class="page-card">
      <h2 class="page-title">个人中心</h2>
      <p class="page-desc">查看当前账号信息并修改密码；密码修改后旧 token 仍有效直至过期，建议重新登录。</p>
      <el-descriptions :column="2" size="small" border>
        <el-descriptions-item label="登录账号">{{ auth.user?.username }}</el-descriptions-item>
        <el-descriptions-item label="姓名">{{ auth.user?.realName }}</el-descriptions-item>
        <el-descriptions-item label="角色">{{ auth.roleLabel }}</el-descriptions-item>
        <el-descriptions-item label="所属车间">{{ auth.deptName }}</el-descriptions-item>
        <el-descriptions-item label="生产主管">{{ auth.isSupervisor ? '是' : '否' }}</el-descriptions-item>
        <el-descriptions-item label="账号状态">启用</el-descriptions-item>
      </el-descriptions>
    </div>

    <div class="page-card narrow">
      <h3 class="card-title">修改密码</h3>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="当前密码" prop="oldPassword">
          <el-input v-model="form.oldPassword" type="password" show-password autocomplete="current-password" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="form.newPassword" type="password" show-password autocomplete="new-password" />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" show-password autocomplete="new-password" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="submitting" @click="submit">提交</el-button>
          <el-button @click="formRef?.resetFields()">重置</el-button>
        </el-form-item>
      </el-form>
    </div>
  </div>
</template>

<style scoped>
.page-wrap {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.narrow {
  max-width: 560px;
}

.card-title {
  margin: 0 0 12px;
  font-size: 14px;
  font-weight: 600;
}
</style>
