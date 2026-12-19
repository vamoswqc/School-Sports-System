<template>
  <div class="analytics-distribution" :class="{ 'analytics-distribution-filled': hasData, 'is-bars': useBars }" v-loading="busy" :aria-busy="busy">
    <div class="analytics-donut" :class="{ 'is-bars': useBars }" :style="plotStyle">
      <AnalyticsChart :option="option" :busy="busy && !hasData"
        :empty-text="hasData ? '当前分类已全部隐藏' : emptyText" />
      <div v-if="option && !useBars" class="analytics-donut-total" aria-hidden="true">
        <strong>{{ formatter.format(visibleTotal) }}</strong>
        <span>{{ totalLabel }}</span>
      </div>
    </div>
    <div v-if="hasData" class="analytics-distribution-side">
      <p v-if="useBars" class="analytics-distribution-total">
        <span>合计</span><strong>{{ formatter.format(visibleTotal) }}</strong><span>{{ totalLabel }}</span>
      </p>
      <ul class="analytics-legend" :aria-label="totalLabel + '分类'">
        <li v-for="row in legendRows" :key="row.name">
          <button type="button" :aria-pressed="!hidden.includes(row.name)" @click="toggle(row.name)">
            <span class="analytics-legend-dot" :style="{ backgroundColor: row.color }" aria-hidden="true"></span>
            <span class="analytics-legend-name">{{ row.name }}</span>
            <strong>{{ formatter.format(row.value) }}</strong>
          </button>
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { CSSProperties } from 'vue'
import type { EChartsOption } from 'echarts'
import AnalyticsChart from './AnalyticsChart.vue'
import { chartInk, chartPalette, chartTooltip } from '@/styles/chartTheme'

const props = defineProps<{
  rows: { name: string; value: number; color?: string }[]
  busy: boolean
  totalLabel: string
  emptyText?: string
}>()
const formatter = new Intl.NumberFormat('zh-CN')
const hidden = ref<string[]>([])
const useBars = computed(() => props.rows.length > 5)
const coloredRows = computed(() => props.rows.map((row, index) => ({
  ...row,
  color: row.color ?? chartPalette[index % chartPalette.length]
})))
const legendRows = computed(() => useBars.value ? [...coloredRows.value].sort((a, b) => b.value - a.value) : coloredRows.value)
const visibleRows = computed(() => coloredRows.value.filter(row => !hidden.value.includes(row.name)))
const sortedVisibleRows = computed(() => [...visibleRows.value].sort((a, b) => b.value - a.value))
const visibleTotal = computed(() => visibleRows.value.reduce((sum, row) => sum + row.value, 0))
const hasData = computed(() => props.rows.some(row => row.value > 0))
const plotStyle = computed<CSSProperties>(() => {
  if (!useBars.value) return {}
  const height = Math.max(240, Math.min(340, visibleRows.value.length * 30 + 24))
  return { '--analytics-plot-height': `${height}px` } as CSSProperties
})

const option = computed<EChartsOption | null>(() => {
  if (!hasData.value || !visibleRows.value.length) return null
  if (useBars.value) {
    return {
      tooltip: {
        ...chartTooltip, trigger: 'axis', renderMode: 'richText', confine: true,
        axisPointer: { type: 'shadow', shadowStyle: { color: '#f1f6f4' } },
        formatter: (params: any) => {
          const row = Array.isArray(params) ? params[0] : params
          return `${row?.name ?? ''}\n${formatter.format(Number(row?.value ?? 0))} ${props.totalLabel}`
        }
      },
      grid: { left: 4, right: 44, top: 4, bottom: 4, containLabel: true },
      xAxis: {
        type: 'value', minInterval: 1,
        axisLabel: { color: chartInk.muted, fontSize: 11 },
        splitLine: { lineStyle: { color: chartInk.grid, type: 'dashed' } }
      },
      yAxis: {
        type: 'category', inverse: true,
        data: sortedVisibleRows.value.map(row => row.name),
        axisLine: { show: false }, axisTick: { show: false },
        axisLabel: { color: chartInk.regular, fontSize: 12, width: 108, overflow: 'truncate' }
      },
      series: [{
        name: props.totalLabel, type: 'bar', barMaxWidth: 16,
        data: sortedVisibleRows.value.map(row => ({
          name: row.name, value: row.value, itemStyle: { color: row.color }
        })),
        itemStyle: { borderRadius: [0, 6, 6, 0] },
        label: { show: true, position: 'right', color: chartInk.regular, fontSize: 12, fontWeight: 600, formatter: '{c}' }
      }]
    }
  }
  return {
    tooltip: {
      ...chartTooltip, trigger: 'item', renderMode: 'richText', confine: true,
      formatter: `{b}\n{c} ${props.totalLabel}（{d}%）`
    },
    series: [{
      name: props.totalLabel, type: 'pie', radius: ['64%', '92%'], center: ['50%', '50%'],
      itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 4 },
      label: { show: false }, labelLine: { show: false }, emphasis: { scaleSize: 5 },
      data: visibleRows.value.map(row => ({ name: row.name, value: row.value, itemStyle: { color: row.color } }))
    }]
  }
})

watch(() => props.rows, () => { hidden.value = [] })

function toggle(name: string) {
  hidden.value = hidden.value.includes(name) ? hidden.value.filter(value => value !== name) : [...hidden.value, name]
}
</script>
