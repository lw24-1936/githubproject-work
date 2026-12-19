<script setup lang="ts">defineProps<{ rows?: number }>()</script>
<template>
  <div class="loading-rows" aria-label="正在加载">
    <div v-for="n in rows || 5" :key="n" class="skeleton-row">
      <span class="skeleton w-rank"></span><div class="skeleton-copy"><span class="skeleton w-title"></span><span class="skeleton w-desc"></span></div>
      <span class="skeleton w-small"></span><span class="skeleton w-medium"></span>
    </div>
  </div>
</template>
