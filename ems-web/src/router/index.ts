import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

/**
 * 路由与菜单。M0 只交付工作台；其余入口按《05 页面与交互设计》1.1 预置，
 * 用占位页承接并标注所属里程碑，避免点空。
 */
export const menuRoutes: RouteRecordRaw[] = [
  {
    path: 'dashboard',
    name: 'dashboard',
    component: () => import('@/views/DashboardView.vue'),
    meta: { title: '工作台', icon: 'HomeFilled' }
  },
  {
    path: 'equipment/list',
    name: 'equipment-list',
    component: () => import('@/views/PlaceholderView.vue'),
    meta: { title: '设备台账', icon: 'Cpu', milestone: 'M1' }
  },
  {
    path: 'repair/list',
    name: 'repair-list',
    component: () => import('@/views/PlaceholderView.vue'),
    meta: { title: '报修单', icon: 'Tickets', milestone: 'M2' }
  },
  {
    path: 'workorder/list',
    name: 'workorder-list',
    component: () => import('@/views/PlaceholderView.vue'),
    meta: { title: '工单管理', icon: 'Tools', milestone: 'M2' }
  },
  {
    path: 'schedule',
    name: 'schedule',
    component: () => import('@/views/PlaceholderView.vue'),
    meta: { title: '值班排班', icon: 'Calendar', milestone: 'M2' }
  },
  {
    path: 'spare/parts',
    name: 'spare-parts',
    component: () => import('@/views/PlaceholderView.vue'),
    meta: { title: '备件台账', icon: 'Box', milestone: 'M3' }
  },
  {
    path: 'stat/fault',
    name: 'stat-fault',
    component: () => import('@/views/PlaceholderView.vue'),
    meta: { title: '统计报表', icon: 'DataLine', milestone: 'M4' }
  },
  {
    path: 'system/users',
    name: 'system-users',
    component: () => import('@/views/PlaceholderView.vue'),
    meta: { title: '系统管理', icon: 'Setting', milestone: 'M1', roles: ['ADMIN'] }
  }
]

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: '登录', public: true }
  },
  {
    path: '/',
    component: () => import('@/layouts/MainLayout.vue'),
    redirect: '/dashboard',
    children: menuRoutes
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/dashboard'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  document.title = to.meta.title ? `${to.meta.title} · EMS` : 'EMS 设备维修管理系统'

  if (to.meta.public) {
    if (to.path === '/login' && auth.isLoggedIn) {
      return { path: '/dashboard' }
    }
    return true
  }

  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (!auth.user) {
    try {
      await auth.loadMe()
    } catch {
      auth.reset()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }

  const allowedRoles = to.meta.roles as string[] | undefined
  if (allowedRoles && auth.user && !allowedRoles.includes(auth.user.role)) {
    return { path: '/dashboard' }
  }

  return true
})

export default router
