<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api'
import type { HistoryView, RepositoryDetail } from '../types'
import { copyText, formatDate, formatDateTime, formatNumber, statusLabel } from '../utils/format'
import DataBadge from '../components/DataBadge.vue'
import TrendChart from '../components/TrendChart.vue'
import LoadingRows from '../components/LoadingRows.vue'

const route = useRoute()
const owner = computed(() => String(route.params.owner)), name = computed(() => String(route.params.name))
const detail = ref<RepositoryDetail>(), history = ref<HistoryView>()
const range = ref('90d'), metric = ref('daily')
const loading = ref(true), historyLoading = ref(false), error = ref(''), copied = ref(false)
const ranges = [{ value: '30d', label: '30 天' }, { value: '90d', label: '90 天' }, { value: '180d', label: '180 天' }, { value: 'all', label: '全部' }]

async function loadDetail() {
  loading.value = true; error.value = ''
  try { detail.value = await api.repository(owner.value, name.value); await loadHistory() }
  catch (e: any) { error.value = e.message } finally { loading.value = false }
}
async function loadHistory() {
  historyLoading.value = true
  try { history.value = await api.history(owner.value, name.value, range.value, metric.value) }
  catch (e: any) { error.value = e.message } finally { historyLoading.value = false }
}
async function copyRepository() {
  await copyText(`https://github.com/${owner.value}/${name.value}`)
  copied.value = true; setTimeout(() => copied.value = false, 1600)
}
function chooseRange(value: string) { range.value = value; loadHistory() }
function chooseMetric(value: string) { metric.value = value; loadHistory() }
onMounted(loadDetail)
watch(() => route.fullPath, loadDetail)
</script>

<template>
  <div class="repository-page">
    <div class="page-container">
      <nav class="breadcrumbs"><RouterLink to="/">发现</RouterLink><span>/</span><RouterLink to="/search">项目</RouterLink><span>/</span><strong>{{ owner }}/{{ name }}</strong></nav>
      <div v-if="loading"><LoadingRows :rows="4"/></div>
      <div v-else-if="error" class="error-panel"><p>{{ error }}</p><button class="button secondary" @click="loadDetail">重试</button></div>
      <template v-else-if="detail">
        <header class="repo-hero">
          <div class="repo-hero-main">
            <div class="repo-labels"><span v-if="detail.categoryName" class="category-pill">{{ detail.categoryName }}</span><span class="repo-id">#{{ detail.githubId }}</span></div>
            <h1><span>{{ owner }}/</span>{{ name }}<button class="copy-button" @click="copyRepository" :aria-label="copied ? '已复制' : '复制仓库地址'">{{ copied ? '已复制' : '复制' }}</button></h1>
            <p class="repo-lead">{{ detail.description || '该项目暂未填写描述。' }}</p>
            <div class="repo-topics"><span v-for="topic in detail.topics" :key="topic">{{ topic }}</span><a v-if="detail.homepage" :href="detail.homepage" target="_blank" rel="noopener noreferrer">项目主页 ↗</a></div>
          </div>
          <a :href="detail.htmlUrl" target="_blank" rel="noopener noreferrer" class="github-button"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 .8a11.2 11.2 0 0 0-3.54 21.82c.56.1.76-.24.76-.54v-2.1c-3.1.68-3.76-1.32-3.76-1.32-.5-1.3-1.24-1.64-1.24-1.64-1.02-.7.08-.69.08-.69 1.12.08 1.72 1.16 1.72 1.16 1 1.71 2.62 1.22 3.26.94.1-.73.4-1.22.7-1.5-2.48-.28-5.08-1.24-5.08-5.5 0-1.22.44-2.2 1.16-2.98-.12-.28-.5-1.42.1-2.94 0 0 .94-.3 3.08 1.14a10.7 10.7 0 0 1 5.6 0c2.14-1.44 3.08-1.14 3.08-1.14.6 1.52.22 2.66.1 2.94.72.78 1.16 1.76 1.16 2.98 0 4.28-2.6 5.22-5.1 5.5.4.34.76 1.02.76 2.06v3.06c0 .3.2.64.78.54A11.2 11.2 0 0 0 12 .8Z"/></svg>在 GitHub 查看</a>
        </header>
        <div class="repo-facts">
          <div><span>主要语言</span><strong><i></i>{{ detail.language || '未知' }}</strong></div>
          <div><span>License</span><strong>{{ detail.license || '未声明' }}</strong></div>
          <div><span>创建日期</span><strong>{{ formatDate(detail.createdAt) }}</strong></div>
          <div><span>最近更新</span><strong>{{ formatDate(detail.updatedAt) }}</strong></div>
          <div><span>元数据更新</span><strong>{{ formatDateTime(detail.metadataSyncedAt) }}</strong></div>
        </div>

        <section class="metric-strip">
          <article><span>Total Stars</span><strong>{{ formatNumber(detail.stars) }}</strong><small>GitHub 当前累计值</small></article>
          <article><span>Forks</span><strong>{{ formatNumber(detail.forks) }}</strong><small>GitHub 当前累计值</small></article>
          <article><span>Stars gained · 7d</span><strong :class="{ positive: detail.growth7d.coverage === 'COMPLETE' }">{{ detail.growth7d.coverage === 'COMPLETE' ? `+${formatNumber(detail.growth7d.value)}` : '—' }}</strong><small>官方 Star History · {{ statusLabel(detail.growth7d.coverage) }}</small></article>
          <article><span>Stars gained · 30d</span><strong :class="{ positive: detail.growth30d.coverage === 'COMPLETE' }">{{ detail.growth30d.coverage === 'COMPLETE' ? `+${formatNumber(detail.growth30d.value)}` : '—' }}</strong><small>官方 Star History · {{ statusLabel(detail.growth30d.coverage) }}</small></article>
        </section>

        <section class="history-section">
          <div class="history-heading">
            <div><span class="section-index">STAR HISTORY</span><h2>增长轨迹</h2><p>只绘制官方返回且通过日值校验的日期；缺失日期保持断开。</p></div>
            <div class="chart-controls">
              <div class="segmented"><button v-for="item in ranges" :key="item.value" :class="{ active: range === item.value }" @click="chooseRange(item.value)">{{ item.label }}</button></div>
              <div class="segmented"><button :class="{ active: metric === 'daily' }" @click="chooseMetric('daily')">每日新增</button><button :class="{ active: metric === 'cumulative' }" @click="chooseMetric('cumulative')">累计值</button></div>
            </div>
          </div>
          <div class="chart-surface">
            <div v-if="historyLoading" class="chart-loading">正在读取官方历史数据…</div>
            <template v-else-if="history">
              <div v-if="history.points.length"><TrendChart :history="history" :range="range" :metric="metric"/></div>
              <div v-else class="quiet-empty chart-empty"><span>暂无历史数据。</span> 该仓库尚未完成官方 Star History 采集，因此不展示推测曲线。</div>
              <div class="chart-caption"><div><DataBadge value="STAR_HISTORY"/><DataBadge :value="history.coverage" kind="coverage"/><span>{{ history.notice }}</span></div><span v-if="history.updatedAt">采集于 {{ formatDateTime(history.updatedAt) }}</span></div>
            </template>
          </div>
        </section>

        <section v-if="detail.rankings.length" class="repo-rankings">
          <div class="section-heading"><div><span class="section-index">RANKINGS</span><h2>近期榜单表现</h2></div><p>仅展示已有快照的排名，不为空数据创建占位模块。</p></div>
          <div class="appearance-grid"><article v-for="(item, index) in detail.rankings" :key="index"><span>{{ item.type.replaceAll('_', ' ') }}</span><strong>#{{ item.rank }}</strong><small>{{ item.period }} · {{ formatDateTime(item.calculatedAt) }}</small></article></div>
        </section>
      </template>
    </div>
  </div>
</template>
