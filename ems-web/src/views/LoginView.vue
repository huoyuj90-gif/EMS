<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { DEMO_ACCOUNTS, type DemoAccount, type LoginPayload } from '@/types/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive<LoginPayload>({ username: '', password: '' })

const rules: FormRules<LoginPayload> = {
  username: [{ required: true, message: '请输入登录名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

function fillAccount(account: DemoAccount) {
  form.username = account.username
  form.password = account.password
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    await auth.login({ ...form })
    ElMessage.success(`欢迎回来，${auth.displayName}`)
    const redirect = (route.query.redirect as string) || '/dashboard'
    await router.replace(redirect)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <section class="intro">
      <p class="intro-tag">EMS · 模块化单体</p>
      <h1>设备维修管理系统</h1>
      <p class="intro-text">
        报修、工单、预防性维护与维修数据统计一体化，服务独立制造工厂的设备全生命周期管理。
      </p>
      <ul class="intro-list">
        <li>报修 → 自动派工 → 维修 → 确认关闭，全链路可追溯</li>
        <li>角色与车间数据范围双重隔离</li>
        <li>工单状态机与设备锁保证「一设备一活动工单」</li>
      </ul>
      <p class="intro-foot">当前进度：M0 工程骨架（可登录占位）</p>
    </section>

    <section class="panel">
      <div class="panel-head">
        <h2>登录</h2>
        <p>使用工号 / 账号进入系统</p>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @keyup.enter="submit">
        <el-form-item label="登录名" prop="username">
          <el-input v-model="form.username" placeholder="如 tech01" autocomplete="username">
            <template #prefix><el-icon><User /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="默认 123456"
            show-password
            autocomplete="current-password"
          >
            <template #prefix><el-icon><Lock /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-button type="primary" class="submit" :loading="loading" @click="submit">登录</el-button>
      </el-form>

      <div class="demo">
        <p class="demo-title">演示账号（点击填充，密码均为 123456）</p>
        <div class="demo-list">
          <el-tag
            v-for="account in DEMO_ACCOUNTS"
            :key="account.username"
            class="demo-tag"
            effect="plain"
            @click="fillAccount(account)"
          >
            {{ account.username }} · {{ account.label }}
          </el-tag>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1.1fr 0.9fr;
  background: linear-gradient(135deg, #1f2733 0%, #24405e 55%, #1f6feb 100%);
}

.intro {
  padding: 64px 56px;
  color: #eef2f8;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 18px;
}

.intro-tag {
  margin: 0;
  font-size: 12px;
  letter-spacing: 2px;
  color: #9ec1ff;
  text-transform: uppercase;
}

.intro h1 {
  margin: 0;
  font-size: 34px;
  line-height: 1.25;
}

.intro-text {
  margin: 0;
  max-width: 460px;
  color: #cfd8e6;
  line-height: 1.8;
}

.intro-list {
  margin: 0;
  padding-left: 18px;
  color: #cfd8e6;
  line-height: 2;
  font-size: 14px;
}

.intro-foot {
  margin: 12px 0 0;
  font-size: 12px;
  color: #9ec1ff;
}

.panel {
  background: #fff;
  margin: 48px;
  border-radius: 16px;
  padding: 40px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  box-shadow: 0 24px 48px rgba(15, 23, 42, 0.24);
}

.panel-head h2 {
  margin: 0 0 4px;
  font-size: 24px;
}

.panel-head p {
  margin: 0 0 24px;
  color: #6b7280;
  font-size: 13px;
}

.submit {
  width: 100%;
  height: 42px;
  font-size: 15px;
}

.demo {
  margin-top: 24px;
  border-top: 1px dashed #e5e7eb;
  padding-top: 18px;
}

.demo-title {
  margin: 0 0 10px;
  font-size: 12px;
  color: #6b7280;
}

.demo-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.demo-tag {
  cursor: pointer;
}

@media (max-width: 900px) {
  .login-page {
    grid-template-columns: 1fr;
  }

  .intro {
    display: none;
  }

  .panel {
    margin: 24px;
    padding: 28px;
  }
}
</style>
