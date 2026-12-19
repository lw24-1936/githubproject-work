<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import type { Category, PageResult } from '../types'
import { compactNumber, formatDate } from '../utils/format'
import LoadingRows from '../components/LoadingRows.vue'
import EmptyState from '../components/EmptyState.vue'

const route = useRoute(), router = useRouter()
const categories = ref<Category[]>([]), languages = ref<string[]>([])
const result = ref<PageResult<any>>({ list: [], page: 1, pageSize: 20, total: 0 })
const loading = ref(true), error = ref('')
const filters = reactive({ keyword: '', category: '', language: '', sort: 'stars', includeFork: false, includeArchived: false })
let debounce: number | undefined
const page = computed(() => Number(route.query.page || 1)), pageSize = computed(() => Number(route.query.pageSize || 20))
const pages = computed(() => Math.max(1, Math.ceil(result.value.total / result.value.pageSize)))

function hydrate() {
  const q = route.query
  filters.keyword = String(q.keyword || ''); filters.category = String(q.category || '')
  filters.language = String(q.language || ''); filters.sort = String(q.sort || 'stars')
  filters.includeFork = q.includeFork === 'true'; filters.includeArchived = q.includeArchived === 'true'
}
async function bootstrap() {
  try { [categories.value, languages.value] = await Promise.all([api.categories(), api.languages()]) } catch {}
}
async function load() {
  loading.value = true; error.value = ''
  try {
    result.value = await api.search({ ...filters, keyword: filters.keyword || undefined, category: filters.category || undefined,
      language: filters.language || undefined, page: page.value, pageSize: pageSize.value })
  } catch (e: any) { error.value = e.message } finally { loading.value = false }
}
function apply(reset = true) {
  window.clearTimeout(debounce)
  debounce = window.setTimeout(() => {
    const query: Record<string, any> = {}
    Object.entries(filters).forEach(([key, value]) => { if (value && value !== 'stars' || (key === 'sort' && value !== 'stars')) query[key] = String(value) })
    if (!reset) query.page = page.value
    router.replace({ path: '/search', query })
  }, 300)
}
function goPage(next: number) { router.replace({ path: '/search', query: { ...route.query, page: next } }) }
function setPageSize(next: number) { router.replace({ path: '/search', query: { ...route.query, page: 1, pageSize: next } }) }
function reset() { Object.assign(filters, { keyword: '', category: '', language: '', sort: 'stars', includeFork: false, includeArchived: false }); apply() }
onMounted(async () => { hydrate(); await bootstrap(); await load() })
watch(() => route.fullPath, () => { hydrate(); load() })
</script>

<template>
  <div class="search-page page-container">
    <header class="search-heading">
      <span class="section-index">PLATFORM INDEX</span><h1>搜索已收录项目</h1>
      <p>只检索 OpenRadar 已入库仓库，不承诺等同于 GitHub 全站实时搜索。关键词、Owner 与描述均可匹配。</p>
    </header>
    <section class="search-panel">
      <form class="search-main" @submit.prevent="apply(true)">
        <svg viewBox="0 0 24 24"><circle cx="10.8" cy="10.8" r="6.8"/><path d="m16 16 5 5"/></svg>
        <input v-model="filters.keyword" placeholder="仓库名、Owner 或描述关键词" aria-label="搜索关键词" @input="apply(true)">
        <button type="submit">搜索</button>
      </form>
      <div class="search-filters">
        <label>分类<select v-model="filters.category" @change="apply(true)"><option value="">全部分类</option><option v-for="c in categories" :key="c.id" :value="c.categoryKey">{{ c.categoryName }}</option></select></label>
        <label>语言<select v-model="filters.language" @change="apply(true)"><option value="">全部语言</option><option v-for="l in languages" :key="l">{{ l }}</option></select></label>
        <label>排序<select v-model="filters.sort" @change="apply(true)"><option value="stars">Star 最多</option><option value="updated">最近更新</option><option value="created">最新创建</option></select></label>
        <label class="checkbox-label"><input v-model="filters.includeFork" type="checkbox" @change="apply(true)">包含 Fork</label>
        <label class="checkbox-label"><input v-model="filters.includeArchived" type="checkbox" @change="apply(true)">包含 Archived</label>
        <button class="text-button" @click="reset">重置</button>
      </div>
    </section>
    <div class="search-summary"><span>平台已收录 <strong>{{ result.total }}</strong> 个匹配项目</span><span v-if="loading">正在检索…</span></div>
    <LoadingRows v-if="loading" :rows="7"/>
    <div v-else-if="error" class="error-panel"><p>{{ error }}</p><button class="button secondary" @click="load">重试</button></div>
    <EmptyState v-else-if="!result.list.length" title="没有符合条件的项目" description="尝试缩短关键词、切换分类或重置筛选条件。" action="重置筛选" @action="reset"/>
    <div v-else class="search-results">
      <article v-for="repo in result.list" :key="repo.id" class="search-result-row">
        <div class="search-repo-main"><RouterLink :to="`/repo/${repo.fullName}`" class="repo-name"><span>{{ repo.fullName.split('/')[0] }}/</span><strong>{{ repo.fullName.split('/').slice(1).join('/') }}</strong></RouterLink><p>{{ repo.description || '暂无项目描述' }}</p><div class="topic-row"><span v-for="topic in repo.topics.slice(0, 5)" :key="topic">{{ topic }}</span></div></div>
        <div class="search-repo-meta"><span><i></i>{{ repo.language || 'Unknown' }}</span><span>★ {{ compactNumber(repo.stars) }}</span><span>创建于 {{ formatDate(repo.createdAt) }}</span><span v-if="repo.categoryName">{{ repo.categoryName }}</span></div>
        <div class="search-repo-actions"><RouterLink :to="`/repo/${repo.fullName}`" class="button secondary">详情</RouterLink><a :href="repo.htmlUrl" target="_blank" rel="noopener noreferrer">GitHub ↗</a></div>
      </article>
      <footer v-if="result.total > 0" class="pagination-bar"><span>共 {{ result.total }} 项</span><div><button :disabled="page <= 1" @click="goPage(page - 1)">← 上一页</button><span>{{ page }} / {{ pages }}</span><button :disabled="page >= pages" @click="goPage(page + 1)">下一页 →</button></div><select :value="pageSize" aria-label="每页数量" @change="setPageSize(Number(($event.target as HTMLSelectElement).value))"><option :value="20">20 / 页</option><option :value="50">50 / 页</option><option :value="100">100 / 页</option></select></footer>
    </div>
  </div>
</template>
