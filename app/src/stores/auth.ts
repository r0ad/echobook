import { defineStore } from 'pinia'
import { api } from '../api/client'
import {
  clearSession,
  getStoredUser,
  getToken,
  setSession,
  type SessionUser,
} from '../lib/session'

interface AuthState {
  token: string
  user: SessionUser | null
  loading: boolean
  error: string
}

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => ({
    token: getToken(),
    user: getStoredUser(),
    loading: false,
    error: '',
  }),

  getters: {
    isAuthenticated: (state) => Boolean(state.token),
  },

  actions: {
    async login(email: string, password: string) {
      this.loading = true
      this.error = ''
      try {
        const session = await api.login(email, password)
        this.apply(session.token, session.user)
      } catch (err) {
        this.error = (err as Error).message || '登录失败'
        throw err
      } finally {
        this.loading = false
      }
    },

    async register(email: string, password: string, displayName: string) {
      this.loading = true
      this.error = ''
      try {
        const session = await api.register(email, password, displayName)
        this.apply(session.token, session.user)
      } catch (err) {
        this.error = (err as Error).message || '注册失败'
        throw err
      } finally {
        this.loading = false
      }
    },

    async loadMe() {
      if (!this.token) return
      try {
        const user = await api.me()
        this.user = user
        setSession(this.token, user)
      } catch (err) {
        this.clear()
        throw err
      }
    },

    async logout() {
      try {
        if (this.token) await api.logout()
      } catch {
        // 登出接口失败也要清本地态。
      } finally {
        this.clear()
      }
    },

    async deleteAccount(password: string) {
      this.loading = true
      this.error = ''
      try {
        const result = await api.deleteAccount(password)
        this.clear()
        return result
      } catch (err) {
        this.error = (err as Error).message || '注销失败'
        throw err
      } finally {
        this.loading = false
      }
    },

    async restoreAccount(email: string, password: string) {
      this.loading = true
      this.error = ''
      try {
        const session = await api.restoreAccount(email, password)
        this.apply(session.token, session.user)
      } catch (err) {
        this.error = (err as Error).message || '恢复账号失败'
        throw err
      } finally {
        this.loading = false
      }
    },

    clear() {
      this.token = ''
      this.user = null
      clearSession()
    },

    apply(token: string, user: SessionUser) {
      this.token = token
      this.user = user
      setSession(token, user)
    },
  },
})
