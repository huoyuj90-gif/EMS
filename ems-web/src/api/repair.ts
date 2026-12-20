import { get, post, put } from './request'
import type { PageResult } from '@/types/meta'
import type {
  NotificationRow,
  RepairQuery,
  RepairRow,
  RepairSubmitPayload,
  RepairSubmitResult,
  WorkOrderAction,
  WorkOrderDetail,
  WorkOrderQuery,
  WorkOrderRow
} from '@/types/repair'

/** 《03》5.1 提交报修（仅 OPERATOR） */
export function submitRepair(payload: RepairSubmitPayload): Promise<RepairSubmitResult> {
  return post<RepairSubmitResult>('/repairs', payload)
}

/** 《03》5.1 报修单列表（ADMIN / EQUIP_MANAGER / OPERATOR，按范围过滤） */
export function fetchRepairPage(query: RepairQuery): Promise<PageResult<RepairRow>> {
  return get<PageResult<RepairRow>>('/repairs', query)
}

/** 我的报修（登录即可） */
export function fetchMyRepairs(query: RepairQuery): Promise<PageResult<RepairRow>> {
  return get<PageResult<RepairRow>>('/repairs/my', query)
}

export function fetchRepairDetail(id: number): Promise<RepairRow> {
  return get<RepairRow>(`/repairs/${id}`)
}

export function cancelRepair(id: number, reason?: string): Promise<WorkOrderAction> {
  return post<WorkOrderAction>(`/repairs/${id}/cancel`, { reason })
}

/** 《03》6.1 工单列表 */
export function fetchWorkOrderPage(query: WorkOrderQuery): Promise<PageResult<WorkOrderRow>> {
  return get<PageResult<WorkOrderRow>>('/work-orders', query)
}

/** 我的工单（技术员仅本人） */
export function fetchMyWorkOrders(query: WorkOrderQuery): Promise<PageResult<WorkOrderRow>> {
  return get<PageResult<WorkOrderRow>>('/work-orders/my', query)
}

export function fetchWorkOrderDetail(id: number): Promise<WorkOrderDetail> {
  return get<WorkOrderDetail>(`/work-orders/${id}`)
}

export function assignWorkOrder(id: number, assigneeId: number, remark?: string): Promise<WorkOrderAction> {
  return post<WorkOrderAction>(`/work-orders/${id}/assign`, { assigneeId, remark })
}

export function reassignWorkOrder(id: number, assigneeId: number, remark?: string): Promise<WorkOrderAction> {
  return post<WorkOrderAction>(`/work-orders/${id}/reassign`, { assigneeId, remark })
}

export function acceptWorkOrder(id: number): Promise<WorkOrderAction> {
  return post<WorkOrderAction>(`/work-orders/${id}/accept`)
}

export function cancelWorkOrder(
  id: number,
  payload: { reason?: string; equipmentRestored?: boolean }
): Promise<WorkOrderAction> {
  return post<WorkOrderAction>(`/work-orders/${id}/cancel`, payload)
}

/** 《03》6.2 报完成：故障原因/处理措施各 ≥5 字，工时 ∈ (0,720]，停机工单必须给恢复时间 */
export function completeWorkOrder(
  id: number,
  payload: {
    faultCause: string
    repairAction: string
    workHours: number
    recoveryTime?: string
  }
): Promise<WorkOrderAction> {
  return post<WorkOrderAction>(`/work-orders/${id}/complete`, payload)
}

export function confirmWorkOrder(id: number, remark?: string): Promise<WorkOrderAction> {
  return post<WorkOrderAction>(`/work-orders/${id}/confirm`, { remark })
}

export function rejectWorkOrder(id: number, reason: string): Promise<WorkOrderAction> {
  return post<WorkOrderAction>(`/work-orders/${id}/reject`, { reason })
}

export function shortageWorkOrder(id: number, flag: boolean, remark?: string): Promise<WorkOrderAction> {
  return post<WorkOrderAction>(`/work-orders/${id}/shortage`, { flag, remark })
}

export function updateWorkOrderPriority(
  id: number,
  priority: string,
  reason?: string
): Promise<WorkOrderAction> {
  return put<WorkOrderAction>(`/work-orders/${id}/priority`, { priority, reason })
}

/** 《03》9 站内信 */
export function fetchNotifications(
  pageNum = 1,
  pageSize = 20,
  unreadOnly?: boolean
): Promise<PageResult<NotificationRow>> {
  return get<PageResult<NotificationRow>>('/notifications', { pageNum, pageSize, unreadOnly })
}

export function fetchUnreadCount(): Promise<{ count: number }> {
  return get<{ count: number }>('/notifications/unread-count')
}

export function markNotificationRead(id: number): Promise<void> {
  return post<void>(`/notifications/${id}/read`)
}

export function markAllNotificationsRead(): Promise<void> {
  return post<void>('/notifications/read-all')
}
