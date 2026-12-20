import { del, get, post, put } from './request'
import service from './request'
import type { PageResult } from '@/types/meta'
import type {
  CategoryNode,
  CategoryPayload,
  Equipment,
  EquipmentPayload,
  EquipmentQuery,
  EquipmentStatusResult,
  LocationNode,
  LocationPayload,
  ScanResult
} from '@/types/equipment'

/** 《03》4.1 位置树 */
export function fetchLocationTree(): Promise<LocationNode[]> {
  return get<LocationNode[]>('/locations/tree')
}

export function createLocation(payload: LocationPayload): Promise<LocationNode> {
  return post<LocationNode>('/locations', payload)
}

export function updateLocation(id: number, payload: LocationPayload): Promise<LocationNode> {
  return put<LocationNode>(`/locations/${id}`, payload)
}

export function deleteLocation(id: number): Promise<void> {
  return del<void>(`/locations/${id}`)
}

/** 《03》4.1 设备分类 */
export function fetchCategoryTree(): Promise<CategoryNode[]> {
  return get<CategoryNode[]>('/categories')
}

export function createCategory(payload: CategoryPayload): Promise<CategoryNode> {
  return post<CategoryNode>('/categories', payload)
}

export function updateCategory(id: number, payload: CategoryPayload): Promise<CategoryNode> {
  return put<CategoryNode>(`/categories/${id}`, payload)
}

export function deleteCategory(id: number): Promise<void> {
  return del<void>(`/categories/${id}`)
}

/** 《03》4.2 设备台账 */
export function fetchEquipmentPage(query: EquipmentQuery): Promise<PageResult<Equipment>> {
  return get<PageResult<Equipment>>('/equipments', query)
}

export function fetchEquipmentDetail(id: number): Promise<Equipment> {
  return get<Equipment>(`/equipments/${id}`)
}

export function createEquipment(payload: EquipmentPayload): Promise<Equipment> {
  return post<Equipment>('/equipments', payload)
}

export function updateEquipment(id: number, payload: EquipmentPayload): Promise<Equipment> {
  return put<Equipment>(`/equipments/${id}`, payload)
}

export function deleteEquipment(id: number): Promise<void> {
  return del<void>(`/equipments/${id}`)
}

export function changeEquipmentStatus(
  id: number,
  targetStatus: string,
  remark?: string
): Promise<EquipmentStatusResult> {
  return put<EquipmentStatusResult>(`/equipments/${id}/status`, { targetStatus, remark })
}

export function scanEquipment(code: string): Promise<ScanResult> {
  return get<ScanResult>('/equipments/scan', { code })
}

/** 二维码是图片流，需带 token，故用 blob 再转 objectURL */
export async function fetchQrCodeBlob(id: number): Promise<Blob> {
  const response = await service.get<Blob>(`/equipments/${id}/qrcode`, { responseType: 'blob' })
  return response.data
}
