/** 与《03 接口设计》1.3 一致的分页响应与公共类型 */

export interface PageResult<T> {
  list: T[]
  total: number
  pageNum: number
  pageSize: number
}

export interface PageQuery {
  pageNum?: number
  pageSize?: number
}

export interface Option {
  value: string
  label: string
}

export type EnumMap = Record<string, Option[]>

/** `/api/meta/enums` 下发的分组名（后端 MetaServiceImpl 固定键） */
export type EnumGroup =
  | 'role'
  | 'workOrderStatus'
  | 'equipmentStatus'
  | 'priority'
  | 'orderType'
  | 'requestStatus'
  | 'supplementStatus'
  | 'locationLevel'
  | 'stockChangeType'
  | 'workOrderAction'

export const ROLE_LABELS: Record<string, string> = {
  ADMIN: '系统管理员',
  EQUIP_MANAGER: '设备管理员',
  TECHNICIAN: '维修技术员',
  OPERATOR: '生产人员'
}
