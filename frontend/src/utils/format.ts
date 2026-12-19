export function formatNumber(value: number | null | undefined) {
  if (value === null || value === undefined || Number.isNaN(value)) return '—'
  return new Intl.NumberFormat('en-US').format(value)
}

export function compactNumber(value: number | null | undefined) {
  if (value === null || value === undefined || Number.isNaN(value)) return '—'
  if (Math.abs(value) < 10_000) return formatNumber(value)
  return new Intl.NumberFormat('en-US', { notation: 'compact', maximumFractionDigits: 1 }).format(value)
}

export function relativeTime(value?: string | null) {
  if (!value) return '尚未更新'
  const time = new Date(value).getTime()
  if (Number.isNaN(time)) return '尚未更新'
  const minutes = Math.max(0, Math.floor((Date.now() - time) / 60_000))
  if (minutes < 1) return '刚刚更新'
  if (minutes < 60) return `${minutes} 分钟前`
  if (minutes < 1440) return `${Math.floor(minutes / 60)} 小时前`
  return `${Math.floor(minutes / 1440)} 天前`
}

export function formatDate(value?: string | null) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return new Intl.DateTimeFormat('zh-CN', { year: 'numeric', month: '2-digit', day: '2-digit' }).format(date)
}

export function formatDateTime(value?: string | null) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false,
  }).format(date)
}

export function sourceLabel(source: string) {
  return ({
    GITHUB_SEARCH: 'GitHub Search',
    TRENDING: 'Trending',
    STAR_HISTORY: 'Official History',
  } as Record<string, string>)[source] || source
}

export function statusLabel(status: string) {
  return ({
    PENDING: '待执行', RUNNING: '运行中', SUCCESS: '成功', PARTIAL_SUCCESS: '部分成功',
    FAILED: '失败', CANCELLED: '已取消', COMPLETE: '完整', PARTIAL: '部分数据',
    NONE: '暂无数据', STALE: '数据过期',
  } as Record<string, string>)[status] || status
}

export async function copyText(text: string) {
  if (navigator.clipboard?.writeText) {
    await navigator.clipboard.writeText(text)
    return
  }
  const input = document.createElement('textarea')
  input.value = text
  input.style.position = 'fixed'
  input.style.opacity = '0'
  document.body.appendChild(input)
  input.select()
  document.execCommand('copy')
  input.remove()
}

export function languageColor(language?: string) {
  const colors: Record<string, string> = {
    TypeScript: '#3178c6', JavaScript: '#d4b830', Python: '#3572a5', Go: '#00add8',
    Rust: '#dea584', Java: '#b07219', 'C++': '#f34b7d', C: '#777777', Ruby: '#701516',
    Vue: '#41b883', Kotlin: '#a97bff', Swift: '#f05138',
  }
  return language && colors[language] ? colors[language] : '#6f7782'
}
