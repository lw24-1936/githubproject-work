<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init, use, type ECharts } from 'echarts/core'
import { LineChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { SVGRenderer } from 'echarts/renderers'
import type { HistoryView } from '../types'

use([LineChart, GridComponent, TooltipComponent, SVGRenderer])
const props = defineProps<{ history: HistoryView; range: string; metric: string }>()
const el = ref<HTMLDivElement>()
let chart: ECharts | null = null
let observer: ResizeObserver | null = null

function isoDay(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

function render() {
  if (!el.value || !props.history) return
  if (!chart) chart = init(el.value, undefined, { renderer: 'svg' })
  const map = new Map(props.history.points.map(p => [p.date, p]))
  const dates: string[] = []
  if (props.range === 'all' && props.history.points.length) {
    const cursor = new Date(`${props.history.points[0].date}T00:00:00`)
    const end = new Date(`${props.history.points[props.history.points.length - 1].date}T00:00:00`)
    while (cursor <= end && dates.length < 1100) { dates.push(isoDay(cursor)); cursor.setDate(cursor.getDate() + 1) }
  } else {
    const days = Number.parseInt(props.range)
    const today = new Date()
    for (let offset = days - 1; offset >= 0; offset--) {
      const d = new Date(today.getFullYear(), today.getMonth(), today.getDate() - offset)
      dates.push(isoDay(d))
    }
  }
  const daily = dates.map(date => map.get(date)?.daily ?? null)
  const cumulative = dates.map(date => map.get(date)?.cumulative ?? null)
  const values = props.metric === 'cumulative' ? cumulative : daily
  chart.setOption({
    animationDuration: 600,
    animationEasing: 'cubicOut',
    grid: { left: 18, right: 18, top: 24, bottom: 28, containLabel: true },
    tooltip: {
      trigger: 'axis', confine: true,
      backgroundColor: '#17191C', borderWidth: 0, textStyle: { color: '#fff', fontSize: 12 },
      formatter: (params: any) => {
        const date = params[0]?.axisValue
        const row = map.get(date)
        if (!row) return `<strong>${date}</strong><br/>官方未返回该日数据`
        return `<strong>${date}</strong><br/>当日新增&nbsp;&nbsp;${row.daily.toLocaleString()}<br/>累计值&nbsp;&nbsp;${row.cumulative?.toLocaleString() ?? '—'}`
      },
    },
    xAxis: {
      type: 'category', boundaryGap: false, data: dates,
      axisLine: { lineStyle: { color: '#dfe3e8' } }, axisTick: { show: false },
      axisLabel: { color: '#7b8491', fontSize: 11, hideOverlap: true,
        formatter: (value: string) => value.slice(5) },
    },
    yAxis: {
      type: 'value', splitNumber: 4,
      axisLabel: { color: '#7b8491', fontSize: 11, formatter: (v: number) => compact(v) },
      splitLine: { lineStyle: { color: '#edf0f3', type: 'dashed' } },
    },
    series: [{
      type: 'line', data: values, connectNulls: false, smooth: 0.18, symbol: 'circle', showSymbol: false,
      symbolSize: 6, lineStyle: { color: '#245bdb', width: 2.2 },
      itemStyle: { color: '#245bdb', borderColor: '#fff', borderWidth: 2 },
      areaStyle: { color: 'rgba(36,91,219,.055)' },
      emphasis: { focus: 'series', scale: 1.25 },
    }],
  }, true)
}

function compact(value: number) {
  return value >= 1000 ? `${(value / 1000).toFixed(value >= 10_000 ? 0 : 1)}k` : String(value)
}

onMounted(() => {
  render()
  if (el.value) {
    observer = new ResizeObserver(() => chart?.resize())
    observer.observe(el.value)
  }
})
watch(() => [props.history, props.range, props.metric], render, { deep: true })
onBeforeUnmount(() => { observer?.disconnect(); chart?.dispose(); chart = null })
</script>
<template><div ref="el" class="trend-chart" role="img" aria-label="Star 历史趋势图"></div></template>
