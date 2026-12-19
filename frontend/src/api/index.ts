import { queryString, request } from './client'
import type {
  Category, CollectTask, DailyDigest, DashboardOverview, HistoryView, PageResult, RankingItem, RankingMeta,
  RankingType, RepositoryDetail,
} from '../types'

export const api = {
  overview: () => request<DashboardOverview>('/api/v1/dashboard/overview'),
  categories: () => request<Category[]>('/api/v1/categories'),
  rankingMeta: () => request<RankingMeta[]>('/api/v1/rankings/meta'),
  rankings: (type: RankingType | string, params: Record<string, string | number | undefined>) =>
    request<PageResult<RankingItem>>(`/api/v1/rankings/${type}${queryString(params)}`),
  languages: () => request<string[]>('/api/v1/repositories/languages'),
  search: (params: Record<string, string | number | boolean | undefined>) =>
    request<PageResult<any>>(`/api/v1/repositories/search${queryString(params)}`),
  repository: (owner: string, name: string) =>
    request<RepositoryDetail>(`/api/v1/repositories/${encodeURIComponent(owner)}/${encodeURIComponent(name)}`),
  history: (owner: string, name: string, range: string, metric: string) =>
    request<HistoryView>(`/api/v1/repositories/${encodeURIComponent(owner)}/${encodeURIComponent(name)}/star-history${queryString({ range, metric })}`),
  dataStatus: () => request<any>('/api/v1/system/data-status'),
  latestDigest: () => request<DailyDigest | null>('/api/v1/digests/latest'),
  adminOverview: () => request<any>('/api/v1/admin/overview'),
  adminTasks: (params: Record<string, string | number | undefined>) =>
    request<PageResult<CollectTask>>(`/api/v1/admin/tasks${queryString(params)}`),
  adminTask: (id: number) => request<any>(`/api/v1/admin/tasks/${id}`),
  adminTrigger: (type: string, params: Record<string, any> = {}) =>
    request<CollectTask>('/api/v1/admin/tasks/trigger', { method: 'POST', body: JSON.stringify({ type, params }) }),
  adminRetry: (id: number) => request<CollectTask>(`/api/v1/admin/tasks/${id}/retry`, { method: 'POST' }),
  adminCancel: (id: number) => request<void>(`/api/v1/admin/tasks/${id}/cancel`, { method: 'POST' }),
  adminLogs: (params: Record<string, string | number | undefined>) =>
    request<PageResult<any>>(`/api/v1/admin/task-logs${queryString(params)}`),
  adminRules: () => request<any[]>('/api/v1/admin/category-rules'),
  adminCreateRule: (payload: Record<string, any>) =>
    request<any>('/api/v1/admin/category-rules', { method: 'POST', body: JSON.stringify(payload) }),
  adminUpdateRule: (id: number, payload: Record<string, any>) =>
    request<void>(`/api/v1/admin/category-rules/${id}`, { method: 'PUT', body: JSON.stringify(payload) }),
  adminDeleteRule: (id: number) => request<void>(`/api/v1/admin/category-rules/${id}`, { method: 'DELETE' }),
  adminRecalculateCategories: () => request<any>('/api/v1/admin/category-rules/recalculate', { method: 'POST' }),
  adminConfig: () => request<any[]>('/api/v1/admin/config'),
  adminUpdateConfig: (payload: Record<string, any>) =>
    request<any>('/api/v1/admin/config', { method: 'PUT', body: JSON.stringify(payload) }),
}
