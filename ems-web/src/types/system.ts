import type { Role } from './auth'
import type { PageQuery } from './meta'

export interface UserRow {
  id: number
  username: string
  realName: string
  phone?: string | null
  role: Role
  roleLabel: string
  deptId?: number | null
  deptName?: string | null
  isSupervisor: boolean
  status: number
  createdAt: string
}

export interface UserQuery extends PageQuery {
  keyword?: string
  role?: string
  deptId?: number
  status?: number
}

export interface UserCreatePayload {
  username: string
  realName: string
  phone?: string
  role: Role
  deptId?: number | null
  isSupervisor?: boolean
  password?: string
}

export interface UserUpdatePayload {
  realName: string
  phone?: string
  role: Role
  deptId?: number | null
  isSupervisor?: boolean
}

export interface Department {
  id: number
  name: string
  code: string
  sortOrder: number
  status: number
  userCount: number
  createdAt: string
}

export interface DepartmentPayload {
  name: string
  code: string
  sortOrder: number
  status: number
}

export interface DictItem {
  id: number
  typeCode: string
  typeName: string
  itemCode: string
  itemLabel: string
  sortOrder: number
  status: number
  remark?: string | null
}

export interface DictQuery extends PageQuery {
  typeCode?: string
  keyword?: string
}

export type DictItemPayload = Omit<DictItem, 'id'> & { remark?: string }

export interface MetaUser {
  id: number
  username: string
  realName: string
  deptId?: number | null
  deptName?: string | null
}
