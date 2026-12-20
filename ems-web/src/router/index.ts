import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { menuLeaves, type MenuLeaf } from './menus'

/** 组件注册表：menus.ts 只描述菜单，具体视图在此绑定，避免两处维护路径 */
const viewRegistry: Record<string, RouteRecordRaw['component']> = {
  dashboard: () => import('@/views/DashboardView.vue'),
  'equipment-list': () => import('@/views/equipment/EquipmentListView.vue'),
  'equipment-location': () => import('@/views/equipment/LocationView.vue'),
  'equipment-category': () => import('@/views/equipment/CategoryView.vue'),
  'workorder-list': () => import('@/views/workorder/WorkOrderListView.vue'),
  'workorder-my': () => import('@/views/workorder/WorkOrderListView.vue'),
  'repair-list': () => import('@/views/repair/RepairListView.vue'),
  'supplement-list': () => import('@/views/supplement/SupplementListView.vue'),
  'spare-parts': () => import('@/views/spare/PartListView.vue'),
  'spare-usages': () => import('@/views/spare/UsageListView.vue'),
  'spare-logs': () => import('@/views/spare/StockLogView.vue'),
  schedule: () => import('@/views/schedule/ScheduleView.vue'),
  'stat-report': () => import('@/views/stat/StatReportView.vue'),
  'system-users': () => import('@/views/system/UserListView.vue'),
  'system-depts': () => import('@/views/system/DeptView.vue'),
  'system-dicts': () => import('@/views/system/DictView.vue'),
  profile: () => import('@/views/ProfileView.vue')
}

const placeholder = () => import('@/views/PlaceholderView.vue')

/** 菜单路由：与《05》1.1 一一对应，未交付页面落到占位页并标注里程碑 */
function toRoute(item: MenuLeaf): RouteRecordRaw {
  return {
    path: item.path.replace(/^\//, ''),
    name: item.name,
    component: (item.component ? viewRegistry[item.component] : undefined) ?? placeholder,
    meta: {
      title: item.title,
      icon: item.icon,
      roles: item.roles,
      supervisorOnly: item.supervisorOnly,
      milestone: item.milestone
    }
  }
}

export const menuRoutes: RouteRecordRaw[] = menuLeaves.map(toRoute)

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
    children: [
      ...menuRoutes,
      {
        path: 'equipment/:id(\\d+)',
        name: 'equipment-detail',
        component: () => import('@/views/equipment/EquipmentDetailView.vue'),
        meta: { title: '设备详情' }
      },
      {
        path: 'workorder/:id(\\d+)',
        name: 'workorder-detail',
        component: () => import('@/views/workorder/WorkOrderDetailView.vue'),
        meta: { title: '工单详情' }
      }
    ]
  },
  {
    path: '/h5/repair',
    name: 'h5-repair',
    component: () => import('@/views/h5/H5RepairView.vue'),
    meta: { title: '设备报修' }
  },
  {
    path: '/h5/my',
    name: 'h5-my',
    component: () => import('@/views/h5/H5MyRepairView.vue'),
    meta: { title: '我的报修' }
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
  if (to.meta.supervisorOnly && auth.user && !auth.user.isSupervisor) {
    return { path: '/dashboard' }
  }

  return true
})

export default router
