export type Role = 'ADMIN' | 'EQUIP_MANAGER' | 'TECHNICIAN' | 'OPERATOR'

export interface UserInfo {
  id: number
  username: string
  realName: string
  role: Role
  roleLabel: string
  deptId?: number | null
  deptName?: string | null
  isSupervisor: boolean
}

export interface LoginPayload {
  username: string
  password: string
}

export interface LoginResult {
  token: string
  user: UserInfo
}

export interface DemoAccount {
  username: string
  label: string
  password: string
}

/** 与开发文档 9.1 演示数据一致的 7 个账号 */
export const DEMO_ACCOUNTS: DemoAccount[] = [
  { username: 'admin', label: '系统管理员', password: '123456' },
  { username: 'equip', label: '设备管理员', password: '123456' },
  { username: 'tech01', label: '维修技术员 01', password: '123456' },
  { username: 'tech02', label: '维修技术员 02', password: '123456' },
  { username: 'op01', label: '生产人员（一车间）', password: '123456' },
  { username: 'sup01', label: '生产主管（一车间）', password: '123456' },
  { username: 'op02', label: '生产人员（二车间）', password: '123456' }
]
