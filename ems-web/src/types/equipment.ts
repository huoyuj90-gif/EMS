import type { PageQuery } from './meta'

export interface LocationNode {
  id: number
  parentId: number
  level: number
  levelLabel: string
  name: string
  code: string
  sortOrder: number
  equipmentCount: number
  children: LocationNode[]
}

export interface LocationPayload {
  parentId: number
  name: string
  code: string
  sortOrder: number
}

export interface CategoryNode {
  id: number
  parentId: number
  name: string
  code: string
  sortOrder: number
  equipmentCount: number
  children: CategoryNode[]
}

export interface CategoryPayload {
  parentId: number
  name: string
  code: string
  sortOrder: number
}

export interface ActiveOrderBrief {
  id: number
  orderNo: string
  status: string
  statusLabel: string
  priority: string
  priorityLabel: string
  reporterName: string
  faultDesc: string
  createdAt: string
  assigneeName?: string | null
}

export interface Equipment {
  id: number
  code: string
  name: string
  categoryId: number
  categoryName?: string | null
  locationId: number
  locationPath?: string | null
  deptId?: number | null
  deptName?: string | null
  model?: string | null
  manufacturer?: string | null
  purchaseDate?: string | null
  status: string
  statusLabel: string
  manualMaintenance: boolean
  qrCodeUrl?: string | null
  remark?: string | null
  createdAt: string
  activeOrder?: ActiveOrderBrief | null
}

export interface EquipmentQuery extends PageQuery {
  keyword?: string
  deptId?: number
  categoryId?: number
  locationId?: number
  status?: string
}

export interface EquipmentPayload {
  name: string
  categoryId?: number | null
  locationId?: number | null
  model?: string
  manufacturer?: string
  purchaseDate?: string | null
  remark?: string
}

export interface EquipmentStatusResult {
  id: number
  code: string
  status: string
  statusLabel: string
  manualMaintenance: boolean
}

export interface ScanResult {
  equipment: Equipment
  activeOrder?: ActiveOrderBrief | null
}
