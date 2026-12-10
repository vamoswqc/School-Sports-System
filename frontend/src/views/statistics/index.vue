<template>
  <div class="analytics-page">
    <header class="analytics-hero">
      <div class="analytics-hero-title">
        <span class="analytics-hero-icon" aria-hidden="true"><el-icon :size="22"><DataAnalysis /></el-icon></span>
        <h1>统计分析</h1>
      </div>
      <el-form class="analytics-filter" :inline="true" @submit.prevent="refresh">
        <el-form-item label="赛事开赛日期">
          <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD"
            start-placeholder="起始日期" end-placeholder="截止日期" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="loading">
            <el-icon v-if="!loading" aria-hidden="true"><Search /></el-icon>
            查询
          </el-button>
        </el-form-item>
      </el-form>
    </header>

    <el-alert v-if="overviewFailed" type="error" title="统计指标加载失败，请重新查询" :closable="false" show-icon />
    <AnalyticsMetrics :metrics="metrics" :busy="loading && !overview" />

    <div class="analytics-grid analytics-grid-priority">
      <section class="analytics-panel" aria-labelledby="statistics-trend-heading">
        <header class="analytics-panel-header">
          <h2 id="statistics-trend-heading">月度赛事趋势</h2>
        </header>
        <AnalyticsChart :option="trendOption" :busy="loading"
          :empty-text="trendFailed ? '月度趋势加载失败' : '所选日期范围内暂无趋势数据'" />
      </section>

      <section class="analytics-panel" aria-labelledby="statistics-distribution-heading">
        <header class="analytics-panel-header">
          <h2 id="statistics-distribution-heading">分布</h2>
          <el-select v-model="distribution" class="analytics-panel-control" size="small" aria-label="分布维度"
            @change="loadTypeDistribution()">
            <el-option label="赛事类型" value="events" />
            <el-option label="运动项目" value="items" />
            <el-option label="院系参与人数" value="departments" />
          </el-select>
        </header>
        <AnalyticsDistribution :rows="typeRows" :busy="typeBusy" :total-label="typeTotalLabel"
          :empty-text="typeFailed ? '分布数据加载失败' : '所选日期范围内暂无分布数据'" />
      </section>
    </div>

    <div class="analytics-grid">
      <section class="analytics-panel" aria-labelledby="statistics-ranking-heading">
        <header class="analytics-panel-header">
          <h2 id="statistics-ranking-heading">赛事报名 Top 10</h2>
          <span class="analytics-panel-note">报名记录 · 条</span>
        </header>
        <AnalyticsRanking :rows="registrationRows" :busy="loading"
          :empty-text="rankingFailed ? '报名排行加载失败' : '所选日期范围内暂无报名数据'" />
      </section>

      <section class="analytics-panel" aria-labelledby="statistics-score-heading">
        <header class="analytics-panel-header">
          <h2 id="statistics-score-heading">成绩分布</h2>
          <el-select v-model="selectedEventId" class="analytics-panel-control" size="small" placeholder="选择赛事"
            aria-label="成绩分布赛事" @change="loadScoreDistribution">
            <el-option v-for="event in eventOptions" :key="event.id" :label="event.name" :value="event.id" />
          </el-select>
        </header>
        <AnalyticsDistribution :rows="scoreRows" :busy="scoreBusy" total-label="成绩记录" :empty-text="scoreEmptyText" />
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { DataAnalysis, Document, Medal, Search, Trophy, User } from '@element-plus/icons-vue'
import type { EChartsOption, LineSeriesOption } from 'echarts'
import AnalyticsChart from '@/components/analytics/AnalyticsChart.vue'
import AnalyticsDistribution from '@/components/analytics/AnalyticsDistribution.vue'
import AnalyticsMetrics from '@/components/analytics/AnalyticsMetrics.vue'
import AnalyticsRanking from '@/components/analytics/AnalyticsRanking.vue'
import { get } from '@/utils/request'

type DateQuery = { startFrom?: string; startTo?: string }
type EventOption = { id: number; name: string }
type Overview = { totalEvents: number; totalParticipants: number; totalRegistrations: number; totalResults: number }
type RegistrationRow = { eventId: number; eventName: string; count: number }
type DistributionRow = { name: string; value: number }
type TrendRow = { month: string; eventCount: number; registrationCount: number; participantCount: number }
type DistributionMode = 'events' | 'items' | 'departments'

const dateRange = ref<[string, string] | null>(null)
const range = computed<DateQuery>(() => ({ startFrom: dateRange.value?.[0], startTo: dateRange.value?.[1] }))
const loading = ref(true)
const overview = ref<Overview>()
const overviewFailed = ref(false)
const registrationRows = ref<RegistrationRow[]>([])
const rankingFailed = ref(false)
const trendRows = ref<TrendRow[]>([])
const trendFailed = ref(false)
const eventOptions = ref<EventOption[]>([])
const selectedEventId = ref<number | null>(null)
const scoreRows = ref<DistributionRow[]>([])
const scoreBusy = ref(true)
const scoreFailed = ref(false)
const eventOptionsFailed = ref(false)
const distribution = ref<DistributionMode>('events')
const typeRows = ref<DistributionRow[]>([])
const typeBusy = ref(true)
const typeFailed = ref(false)
let scoreRequest = 0
let typeRequest = 0

const metrics = computed(() => [
  { label: '赛事总数', value: overview.value?.totalEvents, unit: '场', icon: Trophy, tone: 'blue' as const },
  { label: '参赛人数', value: overview.value?.totalParticipants, unit: '人', icon: User, tone: 'teal' as const },
  { label: '报名总数', value: overview.value?.totalRegistrations, unit: '条', icon: Document, tone: 'amber' as const },
  { label: '成绩记录', value: overview.value?.totalResults, unit: '条', icon: Medal, tone: 'violet' as const }
])
const scoreEmptyText = computed(() => {
  if (eventOptionsFailed.value) return '赛事选项加载失败，请重新查询'
  if (scoreFailed.value) return '成绩分布加载失败'
  return selectedEventId.value ? '该赛事暂无成绩数据' : '所选日期范围内暂无可选赛事'
})
const typeLabels: Record<DistributionMode, string> = { events: '赛事', items: '运动项目', departments: '参赛人数' }
const typeTotalLabel = computed(() => typeLabels[distribution.value])
const itemNames: Record<string, string> = { TRACK: '径赛', FIELD: '田赛', BALL: '球类', WATER: '水上', OTHER: '其他' }

const trendSeries: { name: string; key: keyof Omit<TrendRow, 'month'>; color: string; symbol: string }[] = [
  { name: '赛事数', key: 'eventCount', color: '#3b68d8', symbol: 'circle' },
  { name: '报名数', key: 'registrationCount', color: '#087f73', symbol: 'diamond' },
  { name: '参赛人数', key: 'participantCount', color: '#ac661e', symbol: 'triangle' }
]

const trendOption = computed<EChartsOption | null>(() => {
  if (!trendRows.value.length) return null
  const series: LineSeriesOption[] = trendSeries.map(({ name, key, color, symbol }) => ({
    name, type: 'line', smooth: true, symbol, symbolSize: 7,
    showSymbol: trendRows.value.length <= 12,
    itemStyle: { color },
    lineStyle: { width: 2.5, color },
    areaStyle: { color, opacity: 0.06 },
    data: trendRows.value.map(row => row[key])
  }))
  return {
    color: trendSeries.map(line => line.color),
    tooltip: {
      trigger: 'axis', renderMode: 'richText', confine: true,
      axisPointer: { type: 'line', lineStyle: { color: '#9cacc1', type: 'dashed' } },
      backgroundColor: '#152842', textStyle: { color: '#ffffff' }, borderWidth: 0, padding: [8, 12]
    },
    legend: { top: 4, left: 4, itemWidth: 16, itemGap: 16, textStyle: { color: '#526881' } },
    grid: { left: 6, right: 16, top: 54, bottom: 10, containLabel: true },
    xAxis: {
      type: 'category', boundaryGap: false, data: trendRows.value.map(row => row.month),
      axisTick: { show: false }, axisLine: { lineStyle: { color: '#cad6e7' } },
      axisLabel: { color: '#526881', hideOverlap: true }
    },
    yAxis: {
      type: 'value', minInterval: 1,
      axisLabel: { color: '#526881' },
      splitLine: { lineStyle: { color: '#e5edf6', type: 'dashed' } }
    },
    series
  }
})

onMounted(refresh)

async function refresh() {
  loading.value = true
  const params = range.value
  try {
    await Promise.all([loadEventOptions(params), loadOverview(params)])
    await Promise.all([
      loadRegistrationTop(params),
      loadScoreDistribution(),
      loadMonthlyTrend(params),
      loadTypeDistribution(params)
    ])
  } finally {
    loading.value = false
  }
}

async function loadEventOptions(params: DateQuery) {
  eventOptionsFailed.value = false
  try {
    const { data } = await get<{ records: EventOption[] }>('/events', { ...params, size: 100 })
    eventOptions.value = data.records || []
  } catch {
    eventOptionsFailed.value = true
    eventOptions.value = []
  }
  if (!eventOptions.value.some(row => row.id === selectedEventId.value)) {
    selectedEventId.value = eventOptions.value[0]?.id ?? null
  }
}

async function loadOverview(params: DateQuery) {
  overviewFailed.value = false
  try {
    const { data } = await get<Overview>('/statistics/overview', params)
    overview.value = data
  } catch {
    overviewFailed.value = true
    overview.value = undefined
  }
}

async function loadRegistrationTop(params: DateQuery) {
  rankingFailed.value = false
  try {
    const { data } = await get<RegistrationRow[]>('/statistics/registration-top', params)
    registrationRows.value = data || []
  } catch {
    registrationRows.value = []
    rankingFailed.value = true
  }
}

async function loadMonthlyTrend(params: DateQuery) {
  trendFailed.value = false
  try {
    const { data } = await get<TrendRow[]>('/statistics/monthly-trend', params)
    trendRows.value = data || []
  } catch {
    trendRows.value = []
    trendFailed.value = true
  }
}

async function loadScoreDistribution() {
  const request = ++scoreRequest
  const eventId = selectedEventId.value
  scoreBusy.value = !!eventId
  scoreFailed.value = false
  scoreRows.value = []
  if (!eventId) return
  try {
    const { data } = await get<{ rankRange: string; count: number }[]>('/statistics/score-distribution', { eventId })
    if (request === scoreRequest) {
      scoreRows.value = (data || []).map(row => ({ name: row.rankRange, value: row.count }))
    }
  } catch {
    if (request === scoreRequest) scoreFailed.value = true
  } finally {
    if (request === scoreRequest) scoreBusy.value = false
  }
}

async function loadTypeDistribution(params: DateQuery = range.value) {
  const request = ++typeRequest
  const mode = distribution.value
  typeBusy.value = true
  typeFailed.value = false
  typeRows.value = []
  try {
    let rows: DistributionRow[]
    if (mode === 'events') {
      const { data } = await get<{ typeName: string; count: number }[]>('/statistics/type-distribution', params)
      rows = (data || []).map(row => ({ name: row.typeName, value: row.count }))
    } else {
      const { data } = await get<Record<string, Record<string, number>>>('/statistics/participation', params)
      rows = Object.entries(data[mode] || {}).map(([key, value]) => ({
        name: mode === 'items' ? itemNames[key] || key : key,
        value
      }))
    }
    if (request === typeRequest) typeRows.value = rows
  } catch {
    if (request === typeRequest) typeFailed.value = true
  } finally {
    if (request === typeRequest) typeBusy.value = false
  }
}
</script>
