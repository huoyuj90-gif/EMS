import { del, get, post } from './request'

export interface DutyRow {
  id: number
  dutyDate: string
  technicianId: number
  technicianName: string
  remark?: string | null
  editable: boolean
  createdAt: string
}

export interface DutyCopyResult {
  inserted: number
  skipped: number
}

/** 《03》7 排班区间查询（登录即可） */
export function fetchDuties(startDate: string, endDate: string): Promise<DutyRow[]> {
  return get<DutyRow[]>('/schedules', { startDate, endDate })
}

export function fetchTodayDuties(): Promise<DutyRow[]> {
  return get<DutyRow[]>('/schedules/today')
}

export function createDuties(dutyDate: string, technicianIds: number[], remark?: string): Promise<DutyRow[]> {
  return post<DutyRow[]>('/schedules', { dutyDate, technicianIds, remark })
}

export function deleteDuty(id: number): Promise<void> {
  return del<void>(`/schedules/${id}`)
}

export function copyWeek(fromWeekStart: string, toWeekStart: string): Promise<DutyCopyResult> {
  return post<DutyCopyResult>('/schedules/copy', { fromWeekStart, toWeekStart })
}
