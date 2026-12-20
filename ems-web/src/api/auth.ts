import { get, post, put } from './request'
import type { LoginPayload, LoginResult, UserInfo } from '@/types/auth'

/** 对应《03 接口设计》第 2 节 */
export function login(payload: LoginPayload): Promise<LoginResult> {
  return post<LoginResult>('/auth/login', payload)
}

export function fetchMe(): Promise<UserInfo> {
  return get<UserInfo>('/auth/me')
}

export function logout(): Promise<void> {
  return post<void>('/auth/logout')
}

export function changePassword(oldPassword: string, newPassword: string): Promise<void> {
  return put<void>('/auth/password', { oldPassword, newPassword })
}
