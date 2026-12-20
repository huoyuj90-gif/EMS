<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import { menuTree, visibleMenuTree } from '@/router/menus'

const auth = useAuthStore()
const meta = useMetaStore()
const router = useRouter()
const route = useRoute()
const collapsed = ref(false)

/** 侧边栏按角色/主管标记过滤；服务端仍会二次校验 */
const menus = computed(() => visibleMenuTree(menuTree, auth.user?.role, auth.isSupervisor))

/** 默认展开全部分组，避免进入隐藏子页（如设备详情）时二级菜单收起 */
const openedGroups = computed(() =>
  menus.value.filter((node) => node.kind === 'group').map((node) => node.key),
)

const currentTitle = computed(() => (route.meta.title as string) || '工作台')

async function handleCommand(command: string) {
  if (command === 'logout') {
    await auth.logout()
    ElMessage.success('已退出登录')
    void router.replace('/login')
  }
  if (command === 'profile') {
    void router.push('/profile')
  }
}

onMounted(() => {
  void meta.ensureLoaded().catch(() => {
    ElMessage.warning('枚举字典加载失败，部分标签暂时显示原始值')
  })
})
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
        :default-openeds="openedGroups"
        background-color="#1f2733"
        text-color="#c7cdd6"
        active-text-color="#ffffff"
        router
      >
        <template v-for="node in menus" :key="node.kind === 'group' ? node.key : node.path">
          <el-sub-menu v-if="node.kind === 'group'" :index="node.key">
            <template #title>
              <el-icon><component :is="node.icon" /></el-icon>
              <span>{{ node.title }}</span>
            </template>
            <el-menu-item v-for="child in node.children" :key="child.path" :index="child.path">
              <el-icon><component :is="child.icon" /></el-icon>
              <template #title>{{ child.title }}</template>
            </el-menu-item>
          </el-sub-menu>
          <el-menu-item v-else :index="node.path">
            <el-icon><component :is="node.icon" /></el-icon>
            <template #title>{{ node.title }}</template>
          </el-menu-item>
        </template>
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
                <el-dropdown-item divided command="profile">个人中心 / 修改密码</el-dropdown-item>
                <el-dropdown-item command="logout">退出登录</el-dropdown-item>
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
