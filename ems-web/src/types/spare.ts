import type { PageQuery } from './meta'

/** 备件台账行（《03》8） */
export interface PartRow {
  id: number
  partNo: string
  name: string
  spec?: string | null
  unit: string
  price: number
  stockQty: number
  safetyStock: number
  lowStock: boolean
  createdAt?: string | null
  updatedAt?: string | null
}

export interface PartQuery extends PageQuery {
  keyword?: string
  lowStock?: boolean
}

export interface PartCreatePayload {
  name: string
  spec?: string
  unit?: string
  price: number
  stockQty?: number
  safetyStock?: number
}

export interface PartUpdatePayload {
  name: string
  spec?: string
  unit?: string
  price: number
  safetyStock?: number
}

export interface StockAdjustPayload {
  changeType: 'IN' | 'ADJUST'
  quantity: number
  remark?: string
}

export interface StockLogRow {
  id: number
  partId: number
  partName: string
  changeType: string
  changeTypeLabel: string
  quantity: number
  beforeQty: number
  afterQty: number
  refId?: number | null
  operatorId?: number | null
  operatorName?: string | null
  remark?: string | null
  createdAt: string
}

export interface UsageRow {
  id: number
  workOrderId: number
  workOrderNo?: string | null
  partId: number
  partNo?: string | null
  partName?: string | null
  spec?: string | null
  unit?: string | null
  quantity: number
  unitPrice: number
  amount: number
  usedBy: number
  usedByName?: string | null
  usedAt: string
}

export interface UsageQuery extends PageQuery {
  workOrderId?: number
  partId?: number
  startDate?: string
  endDate?: string
}

export interface UsageCreatePayload {
  workOrderId: number
  partId: number
  quantity: number
}

/** 补充报修（《03》5.2） */
export interface SupplementRow {
  id: number
  supplementNo: string
  workOrderId: number
  orderNo?: string | null
  orderStatus?: string | null
  orderStatusLabel?: string | null
  equipmentId: number
  equipmentCode?: string | null
  equipmentName?: string | null
  deptId?: number | null
  deptName?: string | null
  applicantId: number
  applicantName?: string | null
  reporterId?: number | null
  reporterName?: string | null
  supplementDesc: string
  photos?: string[]
  status: string
  statusLabel: string
  approvedBy?: number | null
  approvedByName?: string | null
  approvedAt?: string | null
  isProxy: boolean
  rejectReason?: string | null
  createdAt: string
  pendingReason?: string | null
  canApprove: boolean
  canReject: boolean
  canWithdraw: boolean
}

export interface SupplementQuery extends PageQuery {
  status?: string
  workOrderId?: number
  applicantId?: number
  keyword?: string
}
