<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'

const route = useRoute()
const open = ref(false)
watch(() => route.fullPath, () => { open.value = false })

const links = [
  { to: '/', label: '发现' },
  { to: '/rankings/all-stars', label: '收藏总榜' },
  { to: '/rankings/new-repos', label: '新项目' },
  { to: '/rankings/trending-weekly', label: '一周热度' },
  { to: '/rankings/star-growth', label: '真实增长' },
]
</script>

<template>
  <header class="site-header">
    <div class="page-container header-inner">
      <RouterLink to="/" class="brand" aria-label="OpenRadar 首页">
        <span class="brand-mark" aria-hidden="true"><i></i><i></i><i></i></span>
        <span class="brand-wordmark">OpenRadar</span>
      </RouterLink>
      <nav class="desktop-nav" aria-label="全局导航">
        <RouterLink v-for="link in links" :key="link.to" :to="link.to"
          :class="{ active: link.to === '/' ? route.path === '/' : route.path.startsWith(link.to) }">
          {{ link.label }}
        </RouterLink>
      </nav>
      <div class="header-actions">
        <RouterLink to="/search" class="icon-link" aria-label="搜索">
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="10.8" cy="10.8" r="6.8"/><path d="m16 16 5 5"/></svg>
        </RouterLink>
        <RouterLink to="/admin" class="admin-entry">管理</RouterLink>
        <button class="menu-button" aria-label="打开导航" :aria-expanded="open" @click="open = !open">
          <span></span><span></span>
        </button>
      </div>
    </div>
    <Transition name="menu">
      <nav v-if="open" class="mobile-nav" aria-label="移动端导航">
        <RouterLink v-for="link in links" :key="link.to" :to="link.to">{{ link.label }}</RouterLink>
        <RouterLink to="/search">搜索平台项目</RouterLink>
        <RouterLink to="/admin">管理端</RouterLink>
      </nav>
    </Transition>
  </header>
</template>
