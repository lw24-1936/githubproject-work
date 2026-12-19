<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import type { Repository } from '../types'
const props = defineProps<{ repository: Repository; compact?: boolean; collapsible?: boolean }>()
const parts = computed(() => props.repository.fullName.split('/'))
const expanded = ref(false)
const canToggle = ref(false)
const descriptionEl = ref<HTMLParagraphElement>()

async function measureDescription() {
  await nextTick()
  if (!props.collapsible || !descriptionEl.value) {
    canToggle.value = false
    return
  }
  expanded.value = false
  await nextTick()
  const element = descriptionEl.value
  if (!element) {
    canToggle.value = false
    return
  }
  const display = element.style.display
  const clamp = element.style.webkitLineClamp
  const overflow = element.style.overflow
  element.style.display = 'block'
  element.style.webkitLineClamp = 'unset'
  element.style.overflow = 'visible'
  const lineHeight = Number.parseFloat(getComputedStyle(element).lineHeight) || 18
  const fullHeight = element.scrollHeight
  element.style.display = display
  element.style.webkitLineClamp = clamp
  element.style.overflow = overflow
  canToggle.value = fullHeight > lineHeight + 1
}

onMounted(measureDescription)
watch(() => [props.repository.id, props.repository.description, props.collapsible], measureDescription)
</script>
<template>
  <div class="repo-identity">
    <RouterLink :to="`/repo/${parts[0]}/${parts[1]}`" class="repo-name">
      <span>{{ parts[0] }}/</span><strong>{{ parts.slice(1).join('/') }}</strong>
    </RouterLink>
    <div v-if="!compact && repository.description" class="repo-description-wrap" :class="{ expanded, collapsible }">
      <p ref="descriptionEl" class="repo-description" :class="{ collapsible, expanded }">{{ repository.description }}</p>
      <button v-if="canToggle" type="button" class="description-toggle" :aria-expanded="expanded" @click="expanded = !expanded">
        <span>{{ expanded ? '收起介绍' : '展开介绍' }}</span>
        <svg viewBox="0 0 12 12" aria-hidden="true"><path d="m2.5 4.5 3.5 3 3.5-3"/></svg>
      </button>
    </div>
    <div v-if="!compact && repository.topics?.length" class="topic-row">
      <span v-for="topic in repository.topics.slice(0, 4)" :key="topic">{{ topic }}</span>
    </div>
  </div>
</template>
