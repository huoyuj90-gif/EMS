import { del, get, post, put } from './request'
import type { PageResult } from '@/types/meta'
import type {
  PartCreatePayload,
  PartQuery,
  PartRow,
  PartUpdatePayload,
  StockAdjustPayload,
  StockLogRow,
  SupplementQuery,
  SupplementRow,
  UsageCreatePayload,
  UsageQuery,
  UsageRow
} from '@/types/spare'

/** 《03》8 备件台账 */
export function fetchParts(query: PartQuery): Promise<PageResult<PartRow>> {
  return get<PageResult<PartRow>>('/parts', query)
}

export function createPart(payload: PartCreatePayload): Promise<PartRow> {
  return post<PartRow>('/parts', payload)
}

export function updatePart(id: number, payload: PartUpdatePayload): Promise<PartRow> {
  return put<PartRow>(`/parts/${id}`, payload)
}

export function deletePart(id: number): Promise<void> {
  return del<void>(`/parts/${id}`)
}

export function adjustStock(id: number, payload: StockAdjustPayload): Promise<PartRow> {
  return post<PartRow>(`/parts/${id}/stock-adjust`, payload)
}

export function fetchStockLogs(id: number, pageNum = 1, pageSize = 20): Promise<PageResult<StockLogRow>> {
  return get<PageResult<StockLogRow>>(`/parts/${id}/logs`, { pageNum, pageSize })
}

export function fetchUsages(query: UsageQuery): Promise<PageResult<UsageRow>> {
  return get<PageResult<UsageRow>>('/spare-usages', query)
}

export function createUsage(payload: UsageCreatePayload): Promise<UsageRow> {
  return post<UsageRow>('/spare-usages', payload)
}

/** 《03》5.2 补充报修 */
export function submitSupplement(payload: {
  workOrderId: number
  supplementDesc: string
  photos?: string[]
}): Promise<SupplementRow> {
  return post<SupplementRow>('/supplements', payload)
}

export function fetchSupplements(query: SupplementQuery): Promise<PageResult<SupplementRow>> {
  return get<PageResult<SupplementRow>>('/supplements', query)
}

export function fetchPendingSupplements(): Promise<SupplementRow[]> {
  return get<SupplementRow[]>('/supplements/pending')
}

export function fetchSupplementDetail(id: number): Promise<SupplementRow> {
  return get<SupplementRow>(`/supplements/${id}`)
}

export function approveSupplement(id: number): Promise<SupplementRow> {
  return post<SupplementRow>(`/supplements/${id}/approve`)
}

export function rejectSupplement(id: number, reason: string): Promise<SupplementRow> {
  return post<SupplementRow>(`/supplements/${id}/reject`, { reason })
}

export function withdrawSupplement(id: number): Promise<SupplementRow> {
  return post<SupplementRow>(`/supplements/${id}/withdraw`)
}
