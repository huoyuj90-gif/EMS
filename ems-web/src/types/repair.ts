import type { PageQuery } from './meta'

export interface RepairRow {
  id: number
  requestNo: string
  equipmentId: number
  equipmentCode: string
  equipmentName: string
  deptId?: number | null
  deptName?: string | null
  reporterId: number
  reporterName: string
  faultDesc: string
  priority: string
  priorityLabel: string
  isDowntime: boolean
  status: string
  statusLabel: string
  createdAt: string
  workOrderId?: number | null
  orderNo?: string | null
  orderStatus?: string | null
  orderStatusLabel?: string | null
  canCancel: boolean
  photos?: string[]
}

export interface RepairQuery extends PageQuery {
  keyword?: string
  status?: string[]
  priority?: string
  deptId?: number
  equipmentKeyword?: string
  startDate?: string
  endDate?: string
}

export interface RepairSubmitPayload {
  equipmentId: number
  faultDesc: string
  priority?: string
  isDowntime?: boolean
  photos?: string[]
}

export interface RepairSubmitResult {
  requestId: number
  requestNo: string
  workOrderId: number
  orderNo: string
  status: string
  statusLabel: string
  assigneeName?: string | null
}

export interface WorkOrderRow {
  id: number
  orderNo: string
  orderType: string
  equipmentId: number
  equipmentName: string
  equipmentCode: string
  deptId?: number | null
  deptName?: string | null
  status: string
  statusLabel: string
  priority: string
  priorityLabel: string
  assigneeId?: number | null
  assigneeName?: string | null
  assignedAt?: string | null
  createdAt: string
  downtime: boolean
  overdue: boolean
  shortage: boolean
}

export interface WorkOrderQuery extends PageQuery {
  orderNo?: string
  status?: string[]
  priority?: string
  assigneeId?: number
  deptId?: number
  equipmentKeyword?: string
  startDate?: string
  endDate?: string
  overdueOnly?: boolean
  sort?: string
}

export interface WorkOrderAction {
  id: number
  orderNo: string
  status: string
  statusLabel: string
  priority?: string
  priorityLabel?: string
  assigneeId?: number | null
  assigneeName?: string | null
  overdue?: boolean
  version: number
  downtimeMinutes?: number | null
}

export interface WorkOrderLogRow {
  id: number
  action: string
  actionLabel: string
  fromStatus?: string | null
  toStatus?: string | null
  operatorId?: number | null
  operatorName?: string | null
  remark?: string | null
  createdAt: string
}

export interface WorkOrderDetail extends WorkOrderRow {
  version: number
  acceptedAt?: string | null
  completedAt?: string | null
  confirmedAt?: string | null
  closedAt?: string | null
  cancelledAt?: string | null
  faultCause?: string | null
  repairAction?: string | null
  workHours?: number | null
  recoveryTime?: string | null
  downtimeMinutes?: number | null
  rejectCount: number
  rejectReason?: string | null
  cancelReason?: string | null
  equipmentRestored?: boolean | null
  equipment: {
    id: number
    code: string
    name: string
    deptName?: string | null
    status: string
    statusLabel: string
    locationPath?: string | null
  }
  request: {
    id: number
    requestNo: string
    reporterId: number
    reporterName: string
    faultDesc: string
    priority: string
    isDowntime: boolean
    downtimeStart?: string | null
    photos?: string[]
    photosText?: string | null
    createdAt: string
  }
  supplements: Array<{
    id: number
    supplementNo: string
    applicantId: number
    applicantName: string
    supplementDesc: string
    status: string
    statusLabel: string
    isProxy: boolean
    approvedByName?: string | null
    rejectReason?: string | null
    createdAt: string
    photos?: string[]
  }>
  usages: Array<{
    id: number
    partId: number
    partName: string
    quantity: number
    unitPrice: number
    amount: number
    usedAt: string
  }>
  logs: WorkOrderLogRow[]
  allowedActions: string[]
}

export interface NotificationRow {
  id: number
  msgType: string
  title: string
  content: string
  refType?: string | null
  refId?: number | null
  isRead: boolean
  createdAt: string
}
