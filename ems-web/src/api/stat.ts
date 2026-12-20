import { get } from './request'
import type { FaultStat, Overview, PartsStat, StatQuery, WorkloadRow } from '@/types/stat'

/** 《03》§10 统计报表 */
export function fetchFaultStat(query: StatQuery): Promise<FaultStat> {
  return get<FaultStat>('/stat/fault', query)
}

export function fetchWorkloadStat(query: StatQuery): Promise<WorkloadRow[]> {
  return get<WorkloadRow[]>('/stat/workload', query)
}

export function fetchPartsStat(query: StatQuery): Promise<PartsStat> {
  return get<PartsStat>('/stat/parts', query)
}

export function fetchOverview(): Promise<Overview> {
  return get<Overview>('/stat/overview')
}
