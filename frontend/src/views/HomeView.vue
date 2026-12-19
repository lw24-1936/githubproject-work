<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import type { Category, DailyDigest, DashboardOverview, RankingMeta, RankingType } from '../types'
import { compactNumber, formatNumber } from '../utils/format'
import RepositoryIdentity from '../components/RepositoryIdentity.vue'
import DataBadge from '../components/DataBadge.vue'
import LoadingRows from '../components/LoadingRows.vue'

const router = useRouter()
const keyword = ref('')
const overview = ref<DashboardOverview>()
const categories = ref<Category[]>([])
const meta = ref<RankingMeta[]>([])
const digest = ref<DailyDigest | null>(null)
const loading = ref(true)
const error = ref('')

const englishLabels: Record<RankingType, string> = {
  'all-stars': 'All-time Stars', 'new-repos': 'New & Rising',
  'trending-weekly': 'Trending Weekly', 'star-growth': 'Star Growth',
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [overviewData, categoryData, metaData, digestData] = await Promise.all([
      api.overview(), api.categories(), api.rankingMeta(), api.latestDigest().catch(() => null),
    ])
    overview.value = overviewData
    categories.value = categoryData.filter(c => c.enabled)
    meta.value = metaData
    digest.value = digestData
  } catch (e: any) {
    error.value = e.message
  } finally { loading.value = false }
}

function search() {
  router.push({ path: '/search', query: keyword.value.trim() ? { keyword: keyword.value.trim() } : {} })
}
function digestDate(value: string) {
  const date = new Date(`${value}T00:00:00`)
  return new Intl.DateTimeFormat('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }).format(date)
}
function digestDateParts(value: string) {
  const date = new Date(`${value}T00:00:00`)
  return {
    month: new Intl.DateTimeFormat('en-US', { month: 'short' }).format(date).toUpperCase(),
    day: String(date.getDate()).padStart(2, '0'),
  }
}
onMounted(load)
</script>

<template>
  <div class="home-page">
    <section class="hero-section">
      <div class="page-container hero-grid">
        <div class="hero-copy reveal">
          <div class="eyebrow"><span></span> OPEN SOURCE SIGNAL, EXPLAINED</div>
          <h1>Find what's <em>growing</em><br>in open source.</h1>
          <p class="hero-lead">发现值得关注的开源项目，读懂 Star 背后的增长趋势。<br>每个排名都标明来源、时间与完整性。</p>
          <form class="hero-search" @submit.prevent="search">
            <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10.8" cy="10.8" r="6.8"/><path d="m16 16 5 5"/></svg>
            <input v-model="keyword" aria-label="搜索项目" placeholder="搜索项目名称、技术关键词或 GitHub 仓库">
            <button type="submit" aria-label="开始搜索">→</button>
          </form>
        </div>
        <div class="hero-visual reveal delay-1" aria-label="趋势示意">
          <div class="signal-panel">
            <div class="signal-head"><span>OPEN SOURCE ACTIVITY</span><span>LAST 30 DAYS</span></div>
            <svg viewBox="0 0 520 280" role="img" aria-label="四类榜单趋势轮廓">
              <g class="chart-grid">
                <path d="M20 48H500M20 105H500M20 162H500M20 219H500"/>
                <path d="M20 28V240M140 28V240M260 28V240M380 28V240M500 28V240"/>
              </g>
              <path class="area blue" d="M20 216 C72 210 95 188 140 192 S212 160 260 164 S328 118 380 126 S456 58 500 42 L500 240 L20 240Z"/>
              <path class="line blue" d="M20 216 C72 210 95 188 140 192 S212 160 260 164 S328 118 380 126 S456 58 500 42"/>
              <path class="line green" d="M20 226 C70 218 94 220 140 211 S210 218 260 193 S326 177 380 180 S456 147 500 134"/>
              <path class="line ink" d="M20 204 C65 186 95 201 140 173 S206 188 260 149 S322 159 380 111 S446 124 500 78"/>
              <circle cx="500" cy="42" r="5" class="dot blue"/><circle cx="500" cy="134" r="4" class="dot green"/>
            </svg>
            <div class="signal-axis"><span>01</span><span>08</span><span>15</span><span>22</span><span>30</span></div>
            <div class="signal-footer">
              <div><span class="signal-dot blue"></span><b>Current stars</b><small>Long-term</small></div>
              <div><span class="signal-dot ink"></span><b>Weekly heat</b><small>Short-term</small></div>
              <div><span class="signal-dot green"></span><b>Official growth</b><small>Verified</small></div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <section class="section page-container">
      <div class="section-heading">
        <div><span class="section-index">01</span><h2>四种视角，四个问题</h2></div>
        <p>不是一张榜换四个标题。每类榜单使用独立的数据源与指标。</p>
      </div>
      <div v-if="loading" class="ranking-grid"><div v-for="n in 4" :key="n" class="ranking-card skeleton-card"></div></div>
      <div v-else-if="error" class="error-panel"><p>{{ error }}</p><button class="button secondary" @click="load">重试</button></div>
      <div v-else class="ranking-grid">
        <article v-for="(card, index) in overview?.rankings" :key="card.type" class="ranking-card reveal" :style="{ animationDelay: `${index * 70}ms` }">
          <div class="card-topline"><span>{{ englishLabels[card.type] }}</span><span class="card-count">{{ card.total }} 项</span></div>
          <h3>{{ card.title }}</h3><p>{{ card.description }}</p>
          <div class="card-top-project" v-if="card.top">
            <span>当前 Top 1</span><RouterLink :to="`/repo/${card.top.repository.fullName}`">{{ card.top.repository.fullName }}</RouterLink>
          </div>
          <div class="card-top-project empty-top" v-else><span>当前 Top 1</span><small>数据集建立中</small></div>
          <RouterLink :to="`/rankings/${card.type}`" class="text-link">查看榜单 <span>↗</span></RouterLink>
        </article>
      </div>
    </section>

    <section class="section page-container daily-digest-section">
      <div class="section-heading">
        <div><span class="section-index">02</span><h2>每日增长简报</h2></div>
        <p>每天自动固化近 7 天官方 Star 增长最快的项目，站内发布，并可通过 Webhook 推送到团队渠道。</p>
      </div>
      <div v-if="loading" class="digest-loading"><span></span><span></span><span></span></div>
      <div v-else-if="digest?.items.length" class="daily-briefing">
        <aside class="digest-cover">
          <div>
            <span class="digest-kicker">DAILY / GROWTH BRIEF</span>
            <div class="digest-date" aria-hidden="true">
              <strong>{{ digestDateParts(digest.digestDate).day }}</strong>
              <span>{{ digestDateParts(digest.digestDate).month }}</span>
            </div>
          </div>
          <div class="digest-cover-copy">
            <h3>近 7 天，<br>谁在真正增长？</h3>
            <p>{{ digestDate(digest.digestDate) }} · 收录 {{ digest.itemCount }} 个官方历史数据完整的项目。</p>
          </div>
          <div class="digest-cover-foot">
            <span class="digest-live-dot"></span>
            <span>{{ digest.periodLabel }}</span>
            <RouterLink to="/rankings/star-growth">完整榜单 ↗</RouterLink>
          </div>
        </aside>
        <ol class="digest-list">
          <li v-for="item in digest.items" :key="item.repositoryId">
            <span class="digest-rank">{{ String(item.rank).padStart(2, '0') }}</span>
            <div class="digest-project">
              <RouterLink :to="`/repo/${item.fullName}`">{{ item.fullName }}</RouterLink>
              <p>{{ item.description || '暂无项目描述' }}</p>
              <small>{{ item.language || 'Unknown' }} · {{ compactNumber(item.stars) }} Stars</small>
            </div>
            <div class="digest-growth">
              <strong>+{{ formatNumber(item.growth7d) }}</strong>
              <small>7 天新增</small>
            </div>
            <a :href="item.htmlUrl" target="_blank" rel="noopener noreferrer" class="digest-external" aria-label="在 GitHub 查看">↗</a>
          </li>
        </ol>
      </div>
      <div v-else class="quiet-empty digest-empty"><span>每日增长简报即将生成。</span> 首次完成官方 Star History 采集后，每天会自动发布近 7 天增长最快的项目。</div>
    </section>

    <section class="section page-container curated-section">
      <div class="section-heading">
        <div><span class="section-index">03</span><h2>本周值得关注</h2></div>
        <p>不是第五种算法。优先编排一周热度与真实增长中同时表现突出的项目。</p>
      </div>
      <LoadingRows v-if="loading" :rows="5"/>
      <div v-else-if="overview?.curated.length" class="editorial-list">
        <article v-for="(item, index) in overview.curated" :key="item.repository.id" class="editorial-row">
          <span class="editorial-number">{{ String(index + 1).padStart(2, '0') }}</span>
          <RepositoryIdentity :repository="item.repository" compact/>
          <p class="editorial-description">{{ item.repository.description || '暂无项目描述' }}</p>
          <span class="language-label"><i :style="{ background: `#6b7280` }"></i>{{ item.repository.language || 'Unknown' }}</span>
          <div class="editorial-metric"><DataBadge :value="item.dataSource"/><strong>+{{ compactNumber(item.metric.value) }}</strong></div>
          <a :href="item.repository.htmlUrl" target="_blank" rel="noopener noreferrer" class="external-arrow" aria-label="打开 GitHub">↗</a>
        </article>
      </div>
      <div v-else class="quiet-empty"><span>数据正在建立。</span> 采集到首个有效 Trending 快照或官方增长数据后，这里会出现项目。</div>
    </section>

    <section class="section page-container category-section">
      <div class="section-heading">
        <div><span class="section-index">04</span><h2>按技术方向探索</h2></div>
        <p>每个仓库只保留一个主分类；规则命中顺序可以解释、可以回溯。</p>
      </div>
      <div class="category-grid">
        <RouterLink v-for="category in categories" :key="category.id" :to="{ path: '/search', query: { category: category.categoryKey } }" class="category-tile">
          <span>{{ String(category.sortNo).padStart(2, '0') }}</span><h3>{{ category.categoryName }}</h3><p>{{ category.description }}</p><i>→</i>
        </RouterLink>
      </div>
    </section>

    <section class="method-section">
      <div class="page-container method-grid">
        <div><span class="section-index">05</span><h2>每个数字都能回答三个问题</h2></div>
        <div class="method-principles">
          <div><b>01</b><h3>来自哪里</h3><p>Search API、Trending 页面、官方 Star History 分开存储，不混写。</p></div>
          <div><b>02</b><h3>统计什么时间</h3><p>当前值、周期页面值与历史日增量各自拥有独立的更新时间。</p></div>
          <div><b>03</b><h3>是否完整</h3><p>无法可靠解析或覆盖不完整的数据不进入对应排名，也不会被补成 0。</p></div>
        </div>
      </div>
    </section>
  </div>
</template>
