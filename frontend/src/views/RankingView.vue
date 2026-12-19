<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import type { Category, PageResult, RankingItem, RankingMeta } from '../types'
import { compactNumber, formatDateTime, relativeTime } from '../utils/format'
import RepositoryIdentity from '../components/RepositoryIdentity.vue'
import DataBadge from '../components/DataBadge.vue'
import Sparkline from '../components/Sparkline.vue'
import LoadingRows from '../components/LoadingRows.vue'
import EmptyState from '../components/EmptyState.vue'

const route = useRoute(), router = useRouter()
const meta = ref<RankingMeta[]>([]), categories = ref<Category[]>([]), languages = ref<string[]>([])
const result = ref<PageResult<RankingItem>>({ list: [], page: 1, pageSize: 20, total: 0 })
const loading = ref(true), error = ref(''), showMethod = ref(false), filterOpen = ref(false)
const type = computed(() => String(route.params.type))
const current = computed(() => meta.value.find(m => m.type === type.value))
const q = computed(() => ({
  period: String(route.query.period || current.value?.defaultPeriod || '7D'),
  category: String(route.query.category || ''), language: String(route.query.language || ''),
  keyword: String(route.query.keyword || ''), page: Number(route.query.page || 1),
  pageSize: Number(route.query.pageSize || 20),
}))
const periodLabels: Record<string, string> = { '7D': '7 天', '30D': '30 天', '90D': '90 天', ALL: '全部时间' }

async function bootstrap() {
  try {
    const [m, c, l] = await Promise.all([api.rankingMeta(), api.categories(), api.languages()])
    meta.value = m; categories.value = c.filter(x => x.enabled); languages.value = l
  } catch (e: any) { error.value = e.message }
}
async function load() {
  if (!['all-stars','new-repos','trending-weekly','star-growth'].includes(type.value)) {
    error.value = '不支持的榜单类型'; loading.value = false; return
  }
  loading.value = true; error.value = ''
  try {
    result.value = await api.rankings(type.value, {
      period: q.value.period, category: q.value.category || undefined, language: q.value.language || undefined,
      keyword: q.value.keyword || undefined, page: q.value.page, pageSize: q.value.pageSize,
    })
  } catch (e: any) { error.value = e.message } finally { loading.value = false }
}
function update(patch: Record<string, string | number | undefined>, resetPage = true) {
  const next: Record<string, any> = { ...route.query, ...patch }
  if (resetPage) next.page = 1
  Object.keys(next).forEach(key => { if (next[key] === '' || next[key] === undefined) delete next[key] })
  router.replace({ path: route.path, query: next })
}
function changeType(next: string) {
  const query: Record<string, any> = {}
  if (q.value.category) query.category = q.value.category
  router.replace({ path: `/rankings/${next}`, query })
}
function reset() { update({ category: undefined, language: undefined, keyword: undefined, page: 1 }, false); filterOpen.value = false }
const pages = computed(() => Math.max(1, Math.ceil(result.value.total / result.value.pageSize)))
onMounted(async () => { await bootstrap(); await load() })
watch(() => route.fullPath, load)
watch(type, () => { filterOpen.value = false })
</script>

<template>
  <div class="ranking-page">
    <div class="page-container">
      <nav class="breadcrumbs" aria-label="面包屑"><RouterLink to="/">发现</RouterLink><span>/</span><span>榜单</span><span>/</span><strong>{{ current?.title || '榜单' }}</strong></nav>
      <header class="ranking-hero">
        <div>
          <div class="eyebrow"><span></span>{{ current?.source || 'DATA SOURCE' }}</div>
          <h1>{{ current?.title || '开源项目榜单' }}</h1>
          <p>{{ current?.description || '按独立指标比较 GitHub 开源项目。' }}</p>
          <div class="hero-meta" v-if="result.list.length">
            <DataBadge :value="current?.source || ''"/><DataBadge :value="result.list[0].dataCoverage" kind="coverage"/>
            <span>{{ relativeTime(result.list[0].updatedAt) }} · {{ formatDateTime(result.list[0].updatedAt) }}</span>
            <button class="method-link" @click="showMethod = true">口径说明</button>
          </div>
        </div>
        <div class="ranking-total"><strong>{{ compactNumber(result.total) }}</strong><span>个有效排名</span></div>
      </header>
    </div>

    <div class="page-container ranking-switcher" role="tablist" aria-label="榜单类型">
      <button v-for="item in meta" :key="item.type" role="tab" :aria-selected="type === item.type" :class="{ active: type === item.type }" @click="changeType(item.type)">{{ item.title }}</button>
    </div>

    <section class="page-container results-surface">
      <div class="result-tools">
        <div class="period-tabs" v-if="current?.periods.length">
          <button v-for="period in current.periods" :key="period" :class="{ active: q.period === period }" @click="update({ period })">{{ periodLabels[period] || period }}</button>
        </div>
        <div class="desktop-filters">
          <select :value="q.category" aria-label="分类" @change="update({ category: ($event.target as HTMLSelectElement).value })"><option value="">全部分类</option><option v-for="c in categories" :key="c.id" :value="c.categoryKey">{{ c.categoryName }}</option></select>
          <select :value="q.language" aria-label="语言" @change="update({ language: ($event.target as HTMLSelectElement).value })"><option value="">全部语言</option><option v-for="l in languages" :key="l">{{ l }}</option></select>
          <form class="compact-search" @submit.prevent="update({ keyword: q.keyword })"><input v-model="q.keyword" placeholder="筛选项目"><button>↵</button></form>
          <button class="text-button" @click="reset">重置</button>
        </div>
        <button class="mobile-filter-button" @click="filterOpen = true">筛选 <span>⌄</span></button>
      </div>

      <div v-if="loading" class="ranking-table"><LoadingRows :rows="8"/></div>
      <div v-else-if="error" class="error-panel"><p>{{ error }}</p><button class="button secondary" @click="load">重试</button></div>
      <EmptyState v-else-if="!result.list.length" title="没有符合条件的项目" description="可以重置筛选，或等待下一轮采集完成。" action="重置筛选" @action="reset"/>
      <template v-else>
        <div class="ranking-table desktop-ranking-table">
          <div class="table-head"><span>排名</span><span>项目</span><span>语言</span><span>Stars</span><span>榜单指标</span><span>趋势</span><span>操作</span></div>
          <article v-for="item in result.list" :key="item.repository.id" class="ranking-row">
            <span class="rank-number" :class="{ podium: item.rank <= 3 }">{{ String(item.rank).padStart(2, '0') }}</span>
            <RepositoryIdentity :repository="item.repository" :collapsible="type === 'all-stars'"/>
            <span class="language-label"><i :style="{ background: '#75808c' }"></i>{{ item.repository.language || 'Unknown' }}</span>
            <strong class="number-cell">{{ compactNumber(item.repository.stars) }}</strong>
            <div class="metric-cell"><strong>{{ ['all-stars','new-repos'].includes(type) ? compactNumber(item.metric.value) : `+${compactNumber(item.metric.value)}` }}</strong><small>{{ item.metric.label }}</small></div>
            <Sparkline :points="item.trend"/>
            <div class="row-actions"><RouterLink :to="`/repo/${item.repository.fullName}`">详情</RouterLink><a :href="item.repository.htmlUrl" target="_blank" rel="noopener noreferrer" aria-label="GitHub">↗</a></div>
          </article>
        </div>
        <div class="mobile-ranking-cards">
          <article v-for="item in result.list" :key="item.repository.id" class="mobile-repo-card">
            <div class="mobile-card-top"><span class="rank-number podium">{{ item.rank }}</span><DataBadge :value="item.dataSource"/><a :href="item.repository.htmlUrl" target="_blank" rel="noopener noreferrer">↗</a></div>
            <RepositoryIdentity :repository="item.repository" :collapsible="type === 'all-stars'"/>
            <div class="mobile-metrics"><div><small>当前 Stars</small><strong>{{ compactNumber(item.repository.stars) }}</strong></div><div><small>{{ item.metric.label }}</small><strong :class="{ growth: !['all-stars','new-repos'].includes(type) }">{{ ['all-stars','new-repos'].includes(type) ? compactNumber(item.metric.value) : `+${compactNumber(item.metric.value)}` }}</strong></div></div>
            <RouterLink :to="`/repo/${item.repository.fullName}`" class="card-detail-link">查看项目详情 →</RouterLink>
          </article>
        </div>
      </template>

      <footer v-if="!loading && !error && result.total > result.pageSize" class="pagination-bar">
        <span>共 {{ result.total }} 项</span>
        <div><button :disabled="q.page <= 1" @click="update({ page: q.page - 1 }, false)">← 上一页</button><span>{{ q.page }} / {{ pages }}</span><button :disabled="q.page >= pages" @click="update({ page: q.page + 1 }, false)">下一页 →</button></div>
        <select :value="q.pageSize" @change="update({ pageSize: Number(($event.target as HTMLSelectElement).value) })"><option :value="20">20 / 页</option><option :value="50">50 / 页</option><option :value="100">100 / 页</option></select>
      </footer>
    </section>

    <Transition name="fade"><div v-if="showMethod" class="modal-backdrop" @click.self="showMethod = false"><div class="method-modal" role="dialog" aria-modal="true"><button class="modal-close" @click="showMethod = false">×</button><span class="section-index">METHODOLOGY</span><h2>{{ current?.title }}如何计算</h2><p>{{ current?.description }}</p><div class="method-note"><b>数据来源</b><span>{{ current?.source }}</span></div><div class="method-note"><b>可切换周期</b><span>{{ current?.periods.map((p: string) => periodLabels[p] || p).join('、') }}</span></div><p class="method-warning">无法解析、覆盖不完整或未通过校验的数据不会进入该榜单；页面不会用仓库总 Star 或快照差分冒充周期增长。</p></div></div></Transition>
    <Transition name="drawer"><div v-if="filterOpen" class="drawer-backdrop" @click.self="filterOpen = false"><aside class="filter-drawer"><div class="drawer-head"><h2>筛选项目</h2><button @click="filterOpen = false">×</button></div><label>技术分类<select v-model="q.category" @change="update({ category: q.category })"><option value="">全部分类</option><option v-for="c in categories" :key="c.id" :value="c.categoryKey">{{ c.categoryName }}</option></select></label><label>编程语言<select v-model="q.language" @change="update({ language: q.language })"><option value="">全部语言</option><option v-for="l in languages" :key="l">{{ l }}</option></select></label><label>项目关键词<input v-model="q.keyword" @keyup.enter="update({ keyword: q.keyword }); filterOpen = false"></label><button class="button primary" @click="update({ keyword: q.keyword }); filterOpen = false">应用筛选</button><button class="button ghost" @click="reset">重置</button></aside></div></Transition>
  </div>
</template>
