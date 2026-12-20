import { defineStore } from 'pinia'
import { fetchMe, login as loginApi, logout as logoutApi } from '@/api/auth'
import type { LoginPayload, UserInfo } from '@/types/auth'
import { clearAuthCache, getCachedUser, getToken, setCachedUser, setToken } from '@/utils/token'

interface AuthState {
  token: string
  user: UserInfo | null
}

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => ({
    token: getToken(),
    user: getCachedUser<UserInfo>()
  }),

  getters: {
    isLoggedIn: (state) => Boolean(state.token),
    displayName: (state) => state.user?.realName || state.user?.username || '未登录',
    roleLabel: (state) => state.user?.roleLabel || '',
    deptName: (state) => state.user?.deptName || '—',
    isSupervisor: (state) => Boolean(state.user?.isSupervisor),
    isAdmin: (state) => state.user?.role === 'ADMIN'
  },

  actions: {
    async login(payload: LoginPayload) {
      const result = await loginApi(payload)
      this.token = result.token
      this.user = result.user
      setToken(result.token)
      setCachedUser(result.user)
    },

    async loadMe() {
      const user = await fetchMe()
      this.user = user
      setCachedUser(user)
    },

    async logout() {
      try {
        await logoutApi()
      } catch {
        // 服务端不维护黑名单，登出失败不影响本地清理
      }
      this.reset()
    },

    reset() {
      this.token = ''
      this.user = null
      clearAuthCache()
    }
  }
})
