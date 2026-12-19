export interface ApiResponse<T> {
  code: number
  message: string
  data: T
  timestamp: number
}

export interface PageResult<T> {
  list: T[]
  page: number
  pageSize: number
  total: number
}

export interface Repository {
  id: number
  fullName: string
  description?: string
  htmlUrl: string
  language?: string
  stars: number
  forks: number
  topics: string[]
  createdAt?: string
  updatedAt?: string
  categoryKey?: string
  categoryName?: string
}

export interface RankingItem {
  rank: number
  repository: Repository
  metric: { value: number; label: string }
  trend: Array<{ date: string; value: number }>
  dataSource: string
  dataCoverage: string
  updatedAt: string
}

export interface RankingMeta {
  type: RankingType
  title: string
  description: string
  source: string
  defaultPeriod: string
  periods: string[]
}

export type RankingType = 'all-stars' | 'new-repos' | 'trending-weekly' | 'star-growth'

export interface Category {
  id: number
  categoryKey: string
  categoryName: string
  description: string
  sortNo: number
  enabled: boolean
}

export interface DashboardOverview {
  rankings: Array<RankingMeta & { top?: RankingItem; total: number }>
  repositoryCount: number
  categoryCount: number
  historyCoveredRepositories: number
  curated: RankingItem[]
  generatedAt: string
}

export interface DailyDigestItem {
  rank: number
  repositoryId: number
  fullName: string
  description?: string
  htmlUrl: string
  language?: string
  stars: number
  growth7d: number
  topics: string[]
  openRadarUrl: string
}

export interface DailyDigest {
  digestDate: string
  periodDays: number
  periodLabel: string
  generatedAt: string
  itemCount: number
  deliveryStatus: string
  items: DailyDigestItem[]
}

export interface RepositoryDetail extends Repository {
  githubId: number
  homepage?: string
  openIssues: number
  license?: string
  metadataSyncedAt?: string
  growth7d: { value: number; coverage: string }
  growth30d: { value: number; coverage: string }
  rankings: Array<{ type: string; period: string; rank: number; metricValue: number; calculatedAt: string }>
}

export interface HistoryView {
  range: string
  metric: string
  coverage: string
  dataSource: string
  updatedAt?: string
  notice: string
  points: Array<{ date: string; daily: number; cumulative?: number | null }>
}

export interface CollectTask {
  id: number
  taskNo: string
  taskType: string
  taskParams?: string
  taskStatus: string
  totalCount: number
  successCount: number
  failedCount: number
  startedAt?: string
  finishedAt?: string
  errorMessage?: string
  createdAt: string
}
