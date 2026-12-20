import { defineStore } from 'pinia'
import { fetchEnums } from '@/api/meta'
import { ROLE_LABELS, type EnumMap, type Option } from '@/types/meta'

interface MetaState {
  enums: EnumMap
  loaded: boolean
  pending: Promise<void> | null
}

/**
 * 枚举缓存：`/api/meta/enums` 只请求一次，页面渲染 label 统一走 labelOf()，
 * 后端新增枚举值时前端无需改代码（《05》9 约定）。
 */
export const useMetaStore = defineStore('meta', {
  state: (): MetaState => ({
    enums: {},
    loaded: false,
    pending: null
  }),

  getters: {
    options() {
      return (group: string): Option[] => this.enums[group] ?? []
    }
  },

  actions: {
    async ensureLoaded(force = false): Promise<void> {
      if (this.loaded && !force) {
        return
      }
      if (this.pending) {
        return this.pending
      }
      this.pending = fetchEnums()
        .then((data) => {
          this.enums = data
          this.loaded = true
        })
        .finally(() => {
          this.pending = null
        })
      return this.pending
    },

    labelOf(group: string, value?: string | null): string {
      if (!value) {
        return '—'
      }
      const hit = (this.enums[group] ?? []).find((item) => item.value === value)
      if (hit) {
        return hit.label
      }
      if (group === 'role') {
        return ROLE_LABELS[value] ?? value
      }
      return value
    }
  }
})
