import type { ApiResponse } from '../types'

let adminToken = ''
export function setAdminToken(value: string) {
  adminToken = value
}
export function hasAdminToken() {
  return Boolean(adminToken)
}

export class ApiError extends Error {
  status: number
  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

export async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  if (options.body && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
  if (path.startsWith('/api/v1/admin') && adminToken) headers.set('X-Admin-Token', adminToken)
  let response: Response
  try {
    response = await fetch(path, { ...options, headers })
  } catch {
    throw new ApiError(0, '无法连接服务，请确认后端已启动')
  }
  let payload: ApiResponse<T> | null = null
  try {
    payload = await response.json()
  } catch {
    // The status code still provides a useful, non-leaking error.
  }
  if (!response.ok || !payload || payload.code !== 200) {
    throw new ApiError(response.status, payload?.message || '请求失败，请稍后重试')
  }
  return payload.data
}

export function queryString(params: Record<string, string | number | boolean | undefined | null>) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') search.set(key, String(value))
  })
  const value = search.toString()
  return value ? `?${value}` : ''
}
