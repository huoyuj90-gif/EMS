import { del, get, post, put } from './request'
import type { PageResult } from '@/types/meta'
import type {
  Department,
  DepartmentPayload,
  DictItem,
  DictItemPayload,
  DictQuery,
  UserCreatePayload,
  UserQuery,
  UserRow,
  UserUpdatePayload
} from '@/types/system'

/** 《03》3.1 用户管理（ADMIN） */
export function fetchUserPage(query: UserQuery): Promise<PageResult<UserRow>> {
  return get<PageResult<UserRow>>('/system/users', query)
}

export function createUser(payload: UserCreatePayload): Promise<UserRow> {
  return post<UserRow>('/system/users', payload)
}

export function updateUser(id: number, payload: UserUpdatePayload): Promise<UserRow> {
  return put<UserRow>(`/system/users/${id}`, payload)
}

export function updateUserStatus(id: number, status: number): Promise<void> {
  return put<void>(`/system/users/${id}/status`, { status })
}

export function resetUserPassword(id: number): Promise<void> {
  return put<void>(`/system/users/${id}/reset-password`)
}

export function deleteUser(id: number): Promise<void> {
  return del<void>(`/system/users/${id}`)
}

/** 《03》3.2 车间 */
export function fetchDepartments(): Promise<Department[]> {
  return get<Department[]>('/system/departments')
}

export function createDepartment(payload: DepartmentPayload): Promise<Department> {
  return post<Department>('/system/departments', payload)
}

export function updateDepartment(id: number, payload: DepartmentPayload): Promise<Department> {
  return put<Department>(`/system/departments/${id}`, payload)
}

export function deleteDepartment(id: number): Promise<void> {
  return del<void>(`/system/departments/${id}`)
}

/** 《03》3.3 数据字典 */
export function fetchDictPage(query: DictQuery): Promise<PageResult<DictItem>> {
  return get<PageResult<DictItem>>('/system/dicts', query)
}

export function createDictItem(payload: DictItemPayload): Promise<DictItem> {
  return post<DictItem>('/system/dicts', payload)
}

export function updateDictItem(id: number, payload: DictItemPayload): Promise<DictItem> {
  return put<DictItem>(`/system/dicts/${id}`, payload)
}

export function deleteDictItem(id: number): Promise<void> {
  return del<void>(`/system/dicts/${id}`)
}
