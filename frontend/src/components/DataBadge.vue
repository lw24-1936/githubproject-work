<script setup lang="ts">
import { computed } from 'vue'
import { sourceLabel, statusLabel } from '../utils/format'
const props = defineProps<{ value: string; kind?: 'source' | 'coverage' }>()
const label = computed(() => props.kind === 'coverage' ? statusLabel(props.value) : sourceLabel(props.value))
const tone = computed(() => props.kind === 'coverage' && props.value !== 'COMPLETE' ? 'warn' : 'neutral')
</script>
<template><span class="data-badge" :class="tone">{{ label }}</span></template>
