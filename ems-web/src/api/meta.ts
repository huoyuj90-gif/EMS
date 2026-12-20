import { get } from './request'
import type { EnumMap } from '@/types/meta'
import type { DictItem, MetaUser } from '@/types/system'

/** 《03》2 元数据接口：登录即可访问 */
export function fetchEnums(): Promise<EnumMap> {
  return get<EnumMap>('/meta/enums')
}

export function fetchDicts(typeCode?: string): Promise<DictItem[]> {
  return get<DictItem[]>('/meta/dicts', typeCode ? { typeCode } : undefined)
}

export function fetchTechnicians(): Promise<MetaUser[]> {
  return get<MetaUser[]>('/meta/technicians')
}

export function fetchSupervisors(deptId?: number): Promise<MetaUser[]> {
  return get<MetaUser[]>('/meta/supervisors', deptId ? { deptId } : undefined)
}
