<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { menuRoutes } from '@/router'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const collapsed = ref(false)

interface MenuItem {
  path: string
  title: string
  icon: string
}

const menus = computed<MenuItem[]>(() =>
  menuRoutes
    .filter((item) => {
      const roles = item.meta?.roles as string[] | undefined
      if (!roles) return true
      return auth.user ? roles.includes(auth.user.role) : false
    })
    .map((item) => ({
      path: '/' + item.path,
      title: String(item.meta?.title ?? ''),
      icon: String(item.meta?.icon ?? 'Menu')
    }))
)

const currentTitle = computed(() => (route.meta.title as string) || '工作台')

async function handleCommand(command: string) {
  if (command === 'logout') {
    await auth.logout()
    ElMessage.success('已退出登录')
    void router.replace('/login')
  }
}
</script>

<template>
  <el-container class="layout">
    <el-aside :width="collapsed ? '64px' : '220px'" class="aside">
      <div class="brand">
        <span class="brand-mark">EMS</span>
        <span v-if="!collapsed" class="brand-text">设备维修管理</span>
      </div>
      <el-menu
        :collapse="collapsed"
        :default-active="route.path"
        background-color="#1f2733"
        text-color="#c7cdd6"
        active-text-color="#ffffff"
        router
      >
        <el-menu-item v-for="item in menus" :key="item.path" :index="item.path">
          <el-icon><component :is="item.icon" /></el-icon>
          <template #title>{{ item.title }}</template>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="header">
        <div class="header-left">
          <el-icon class="collapse-btn" @click="collapsed = !collapsed">
            <component :is="collapsed ? 'Expand' : 'Fold'" />
          </el-icon>
          <span class="header-title">{{ currentTitle }}</span>
        </div>

        <div class="header-right">
          <el-tooltip content="未读通知（M3 交付）" placement="bottom">
            <el-badge :value="0" :show-zero="false" class="bell">
              <el-icon size="18"><Bell /></el-icon>
            </el-badge>
          </el-tooltip>

          <el-dropdown trigger="click" @command="handleCommand">
            <span class="user">
              <el-avatar :size="28">{{ auth.displayName.slice(0, 1) }}</el-avatar>
              <span class="user-meta">
                <span class="user-name">{{ auth.displayName }}</span>
                <span class="user-role">
                  {{ auth.roleLabel }}<template v-if="auth.isSupervisor"> · 主管</template>
                </span>
              </span>
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item disabled>所属车间：{{ auth.deptName }}</el-dropdown-item>
                <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  height: 100vh;
}

.aside {
  background: #1f2733;
  transition: width 0.2s ease;
  overflow: hidden;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 56px;
  padding: 0 16px;
  color: #fff;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.brand-mark {
  font-weight: 700;
  letter-spacing: 1px;
}

.brand-text {
  font-size: 14px;
  color: #c7cdd6;
}

.aside :deep(.el-menu) {
  border-right: none;
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: #fff;
  border-bottom: 1px solid #e8ebf0;
  height: 56px;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.collapse-btn {
  cursor: pointer;
  font-size: 18px;
  color: #4b5563;
}

.header-title {
  font-size: 15px;
  font-weight: 600;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 20px;
}

.bell {
  cursor: pointer;
  color: #4b5563;
}

.user {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}

.user-meta {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.user-name {
  font-size: 13px;
  font-weight: 600;
}

.user-role {
  font-size: 11px;
  color: #6b7280;
}

.main {
  padding: 20px;
  background: #f4f6fa;
}
</style>
