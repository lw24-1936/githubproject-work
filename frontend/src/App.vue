<script setup lang="ts">
import AppHeader from './components/AppHeader.vue'
</script>

<template>
  <div class="app-shell">
    <AppHeader />
    <main class="app-main">
      <RouterView v-slot="{ Component }">
        <Transition name="page" mode="out-in">
          <component :is="Component" />
        </Transition>
      </RouterView>
    </main>
    <footer class="site-footer">
      <div class="page-container footer-inner">
        <div>
          <strong class="brand-wordmark">OpenRadar</strong>
          <p>把“热门”拆成来源、时间和统计口径。</p>
        </div>
        <div class="footer-links">
          <RouterLink to="/search">平台搜索</RouterLink>
          <RouterLink to="/rankings/all-stars">四类榜单</RouterLink>
          <a href="https://docs.github.com/en/rest" target="_blank" rel="noopener noreferrer">GitHub API</a>
        </div>
      </div>
    </footer>
  </div>
</template>
