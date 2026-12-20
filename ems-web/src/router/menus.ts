import type { Role } from '@/types/auth'

/**
 * 菜单与路由的单一来源，对应《05 页面与交互设计》1.1。
 * 未授权菜单不渲染，未授权路由由守卫拦回工作台（服务端权限为准）。
 */
export interface MenuLeaf {
  kind: 'leaf'
  path: string
  name: string
  title: string
  icon: string
  /** 组件注册键；缺省时渲染 PlaceholderView（尚未交付的里程碑） */
  component?: string
  roles?: Role[]
  supervisorOnly?: boolean
  milestone?: string
  /** 仅通过右上角入口进入，不在侧边栏展示 */
  hidden?: boolean
}

export interface MenuGroup {
  kind: 'group'
  key: string
  title: string
  icon: string
  roles?: Role[]
  children: MenuLeaf[]
}

export type MenuNode = MenuLeaf | MenuGroup

function leaf(config: Omit<MenuLeaf, 'kind'>): MenuLeaf {
  return { kind: 'leaf', ...config }
}

export const menuTree: MenuNode[] = [
  leaf({ path: '/dashboard', name: 'dashboard', title: '工作台', icon: 'HomeFilled', component: 'dashboard' }),
  {
    kind: 'group',
    key: 'equipment',
    title: '设备台账',
    icon: 'Cpu',
    children: [
      leaf({
        path: '/equipment/list',
        name: 'equipment-list',
        title: '设备列表',
        icon: 'List',
        component: 'equipment-list'
      }),
      leaf({
        path: '/equipment/location',
        name: 'equipment-location',
        title: '位置管理',
        icon: 'Place',
        component: 'equipment-location',
        roles: ['EQUIP_MANAGER', 'ADMIN']
      }),
      leaf({
        path: '/equipment/category',
        name: 'equipment-category',
        title: '设备分类',
        icon: 'Files',
        component: 'equipment-category',
        roles: ['EQUIP_MANAGER', 'ADMIN']
      })
    ]
  },
  leaf({
    path: '/workorder/list',
    name: 'workorder-list',
    title: '工单管理',
    icon: 'Tools',
    component: 'workorder-list',
    roles: ['EQUIP_MANAGER', 'ADMIN', 'OPERATOR']
  }),
  leaf({
    path: '/workorder/my',
    name: 'workorder-my',
    title: '我的工单',
    icon: 'Tickets',
    component: 'workorder-my',
    roles: ['TECHNICIAN']
  }),
  leaf({
    path: '/repair/list',
    name: 'repair-list',
    title: '报修单',
    icon: 'Document',
    component: 'repair-list',
    roles: ['EQUIP_MANAGER', 'ADMIN', 'OPERATOR']
  }),
  leaf({
    path: '/supplement/list',
    name: 'supplement-list',
    title: '补充报修',
    icon: 'DocumentAdd',
    component: 'supplement-list',
    roles: ['EQUIP_MANAGER', 'ADMIN', 'OPERATOR']
  }),
  leaf({
    path: '/schedule',
    name: 'schedule',
    title: '值班排班',
    icon: 'Calendar',
    component: 'schedule',
    roles: ['EQUIP_MANAGER', 'ADMIN']
  }),
  {
    kind: 'group',
    key: 'spare',
    title: '备件管理',
    icon: 'Box',
    roles: ['EQUIP_MANAGER', 'ADMIN', 'TECHNICIAN'],
    children: [
      leaf({
        path: '/spare/parts',
        name: 'spare-parts',
        title: '备件台账',
        icon: 'Box',
        component: 'spare-parts'
      }),
      leaf({
        path: '/spare/usages',
        name: 'spare-usages',
        title: '领用记录',
        icon: 'Tickets',
        component: 'spare-usages'
      }),
      leaf({
        path: '/spare/logs',
        name: 'spare-logs',
        title: '库存流水',
        icon: 'DataLine',
        component: 'spare-logs',
        roles: ['EQUIP_MANAGER', 'ADMIN']
      })
    ]
  },
  leaf({
    path: '/stat/fault',
    name: 'stat-fault',
    title: '统计报表',
    icon: 'TrendCharts',
    component: 'stat-report',
    roles: ['EQUIP_MANAGER', 'ADMIN']
  }),
  {
    kind: 'group',
    key: 'system',
    title: '系统管理',
    icon: 'Setting',
    roles: ['ADMIN'],
    children: [
      leaf({
        path: '/system/users',
        name: 'system-users',
        title: '用户管理',
        icon: 'User',
        component: 'system-users',
        roles: ['ADMIN']
      }),
      leaf({
        path: '/system/depts',
        name: 'system-depts',
        title: '车间管理',
        icon: 'OfficeBuilding',
        component: 'system-depts',
        roles: ['ADMIN']
      }),
      leaf({
        path: '/system/dicts',
        name: 'system-dicts',
        title: '数据字典',
        icon: 'Collection',
        component: 'system-dicts',
        roles: ['ADMIN']
      })
    ]
  },
  leaf({
    path: '/profile',
    name: 'profile',
    title: '个人中心',
    icon: 'Avatar',
    component: 'profile',
    hidden: true
  })
]

/** 展平为路由用列表（保持定义顺序） */
export const menuLeaves: MenuLeaf[] = menuTree.flatMap((node) =>
  node.kind === 'leaf' ? [node] : node.children
)

export function canSee(leaf: MenuLeaf, role?: string, isSupervisor = false): boolean {
  if (leaf.roles && (!role || !leaf.roles.includes(role as Role))) {
    return false
  }
  if (leaf.supervisorOnly && !isSupervisor) {
    return false
  }
  return true
}

/** 侧边栏可见节点：组内一个可见子项都没有时整组隐藏 */
export function visibleMenuTree(nodes: MenuNode[], role?: string, isSupervisor = false): MenuNode[] {
  const result: MenuNode[] = []
  for (const node of nodes) {
    if (node.kind === 'leaf') {
      if (!node.hidden && canSee(node, role, isSupervisor)) {
        result.push(node)
      }
      continue
    }
    if (node.roles && (!role || !node.roles.includes(role as Role))) {
      continue
    }
    const children = node.children.filter((child) => canSee(child, role, isSupervisor))
    if (children.length > 0) {
      result.push({ ...node, children })
    }
  }
  return result
}
