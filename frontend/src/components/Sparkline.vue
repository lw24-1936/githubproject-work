<script setup lang="ts">
import { computed } from 'vue'
import type { RankingItem } from '../types'
const props = defineProps<{ points: RankingItem['trend'] }>()
const path = computed(() => {
  if (props.points.length < 2) return ''
  const values = props.points.map(p => p.value)
  const min = Math.min(...values), max = Math.max(...values), span = Math.max(1, max - min)
  return values.map((v, i) => `${i ? 'L' : 'M'} ${i * (64 / (values.length - 1))} ${22 - ((v - min) / span) * 18}`).join(' ')
})
</script>
<template>
  <svg v-if="path" class="sparkline" viewBox="0 0 64 26" role="img" aria-label="近七日趋势">
    <path :d="path" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/>
  </svg><span v-else class="muted-dash">—</span>
</template>
