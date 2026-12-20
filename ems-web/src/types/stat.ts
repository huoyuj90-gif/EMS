/** 统计报表类型（对应《03》§10 接口契约） */

export type FaultDimension = 'EQUIPMENT' | 'CATEGORY' | 'DEPT'

export interface StatQuery {
  startDate?: string
  endDate?: string
  deptId?: number
  categoryId?: number
  dimension?: FaultDimension
}

export interface FaultSummary {
  faultCount: number
  equipmentCount: number
  /** 分母为 0 时后端返回 null，前端统一显示「—」 */
  faultRate: number | null
  totalDowntimeMinutes: number
  mttrHours: number | null
  mtbfHours: number | null
  responseHours: number | null
}

export interface FaultRow {
  dimensionId: number
  dimensionName: string
  dimensionCode: string
  faultCount: number
  faultRate: number | null
  downtimeMinutes: number
  mtbfHours: number | null
  mttrHours: number | null
  responseHours: number | null
}

export interface FaultStat {
  summary: FaultSummary
  rows: FaultRow[]
}

export interface WorkloadRow {
  userId: number
  userName: string
  acceptedCount: number
  completedCount: number
  closedCount: number
  rejectCount: number
  workHours: number | null
}

export interface PartsRow {
  partId: number
  partNo: string
  partName: string
  spec: string
  unit: string
  quantity: number
  amount: number
}

export interface PartsStat {
  summary: {
    totalQuantity: number
    totalAmount: number
    shortageOrderCount: number
  }
  rows: PartsRow[]
}

export interface Overview {
  equipmentTotal: number
  equipmentMaintenance: number
  activeOrderCount: number
  todayNewOrderCount: number
  waitingConfirmCount: number
  monthClosedCount: number
  faultCount30d: number
  lowStockPartCount: number
}
