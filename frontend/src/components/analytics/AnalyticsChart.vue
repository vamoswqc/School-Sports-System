<template>
  <div class="analytics-chart" v-loading="busy" :aria-busy="busy">
    <div ref="plot" class="analytics-plot" :class="{ 'analytics-plot-empty': !option }" :aria-hidden="!option"></div>
    <div v-if="!option && !busy" class="analytics-empty" role="status">
      <el-icon :size="27" aria-hidden="true"><Histogram /></el-icon>
      <span>{{ emptyText }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { EChartsOption } from 'echarts'
import { init, use } from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import { AriaComponent, GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { Histogram } from '@element-plus/icons-vue'
import { chartThemeName } from '@/styles/chartTheme'

use([BarChart, LineChart, PieChart, AriaComponent, GridComponent, LegendComponent, TooltipComponent, CanvasRenderer])

const props = withDefaults(defineProps<{ option: EChartsOption | null; busy?: boolean; emptyText?: string }>(), {
  busy: false,
  emptyText: '暂无统计数据'
})
const emit = defineEmits<{ select: [params: any] }>()
const plot = ref<HTMLElement>()
let chart: ReturnType<typeof init> | undefined
let observer: ResizeObserver | undefined

function paint() {
  if (!plot.value) return
  if (!props.option) {
    chart?.clear()
    return
  }
  if (!chart) {
    chart = init(plot.value, chartThemeName)
    chart.on('click', (params: any) => emit('select', params))
  }
  chart.setOption({
    aria: { enabled: true },
    animation: !window.matchMedia('(prefers-reduced-motion: reduce)').matches,
    ...props.option
  }, { notMerge: true })
}

onMounted(() => {
  paint()
  observer = new ResizeObserver(() => chart?.resize())
  if (plot.value) observer.observe(plot.value)
})

watch(() => props.option, paint, { flush: 'post' })

onBeforeUnmount(() => {
  observer?.disconnect()
  chart?.dispose()
})
</script>
