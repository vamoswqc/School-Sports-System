<template>
  <div class="analytics-page statistics-page">
    <el-form :inline="true" class="search-form" @submit.prevent="refresh">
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

    <el-alert v-if="overviewFailed" type="error" title="统计指标加载失败，请重新查询" :closable="false" show-icon />
    <AnalyticsMetrics :metrics="metrics" :busy="loading && !overview" />

    <div class="analytics-grid analytics-grid-priority">
      <section class="analytics-panel" aria-labelledby="statistics-trend-heading">
        <header class="analytics-panel-header">
          <h2 id="statistics-trend-heading">月度赛事趋势</h2>
          <span class="analytics-panel-note">同一时间轴 · 各指标独立刻度</span>
        </header>
        <div v-if="trendRows.length" class="trend-multiples" role="group" aria-label="月度赛事数、报名数、参赛人数趋势">
          <div v-for="(series, index) in trendSeries" :key="series.key" class="trend-mini">
            <div class="trend-mini-head">
              <span class="trend-mini-label"><i :style="{ backgroundColor: series.color }" aria-hidden="true"></i>{{ series.name }}</span>
              <span class="trend-mini-unit">{{ series.unit }}</span>
            </div>
            <AnalyticsChart :option="trendOptions[index] || null" :busy="loading" empty-text="暂无趋势数据" />
          </div>
        </div>
        <AnalyticsChart v-else :option="null" :busy="loading"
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
import { Document, Medal, Search, Trophy, User } from '@element-plus/icons-vue'
import type { EChartsOption, LineSeriesOption } from 'echarts'
import AnalyticsChart from '@/components/analytics/AnalyticsChart.vue'
import AnalyticsDistribution from '@/components/analytics/AnalyticsDistribution.vue'
import AnalyticsMetrics from '@/components/analytics/AnalyticsMetrics.vue'
import AnalyticsRanking from '@/components/analytics/AnalyticsRanking.vue'
import { get } from '@/utils/request'
import { chartInk, chartPalette, chartTooltip } from '@/styles/chartTheme'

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
  { label: '赛事总数', value: overview.value?.totalEvents, unit: '场', icon: Trophy, tone: 'neutral' as const },
  { label: '参赛人数', value: overview.value?.totalParticipants, unit: '人', icon: User, tone: 'success' as const },
  { label: '报名总数', value: overview.value?.totalRegistrations, unit: '条', icon: Document, tone: 'info' as const },
  { label: '成绩记录', value: overview.value?.totalResults, unit: '条', icon: Medal, tone: 'violet' as const }
])
const metricFormatter = new Intl.NumberFormat('zh-CN')
const scoreEmptyText = computed(() => {
  if (eventOptionsFailed.value) return '赛事选项加载失败，请重新查询'
  if (scoreFailed.value) return '成绩分布加载失败'
  return selectedEventId.value ? '该赛事暂无成绩数据' : '所选日期范围内暂无可选赛事'
})
const typeLabels: Record<DistributionMode, string> = { events: '赛事', items: '运动项目', departments: '参赛人数' }
const typeTotalLabel = computed(() => typeLabels[distribution.value])
const itemNames: Record<string, string> = { TRACK: '径赛', FIELD: '田赛', BALL: '球类', WATER: '水上', OTHER: '其他' }

const trendSeries: { name: string; key: keyof Omit<TrendRow, 'month'>; color: string; symbol: string; unit: string }[] = [
  { name: '赛事数', key: 'eventCount', color: chartPalette[0], symbol: 'circle', unit: '场' },
  { name: '报名数', key: 'registrationCount', color: chartPalette[1], symbol: 'circle', unit: '条' },
  { name: '参赛人数', key: 'participantCount', color: chartPalette[3], symbol: 'circle', unit: '人' }
]

function monthLabel(value: string) {
  const match = /^\d{4}-(\d{1,2})$/.exec(value)
  return match ? `${Number(match[1])}月` : value
}

// Each metric gets its own zero-based Y axis so counts of different magnitudes stay readable.
const trendOptions = computed<(EChartsOption | null)[]>(() => {
  if (!trendRows.value.length) return trendSeries.map(() => null)
  return trendSeries.map(({ name, key, color, unit }) => {
    const lineSeries: LineSeriesOption = {
      name, type: 'line', smooth: false, symbol: 'circle', symbolSize: 6,
      showSymbol: trendRows.value.length <= 12,
      itemStyle: { color },
      lineStyle: { width: 2.5, color },
      areaStyle: { color, opacity: 0.09 },
      emphasis: { focus: 'series' },
      data: trendRows.value.map(row => row[key])
    }
    return {
      tooltip: {
        ...chartTooltip, trigger: 'axis', renderMode: 'richText', confine: true,
        axisPointer: { type: 'line', lineStyle: { color: '#93aca8', type: 'dashed' } },
        formatter: (params: any) => {
          const item = Array.isArray(params) ? params[0] : params
          const row = trendRows.value[item?.dataIndex ?? 0]
          return row ? `${row.month}\n${name}：${metricFormatter.format(row[key])} ${unit}` : ''
        }
      },
      grid: { left: 2, right: 12, top: 16, bottom: 4, containLabel: true },
      xAxis: {
        type: 'category', boundaryGap: false,
        data: trendRows.value.map(row => row.month),
        axisTick: { show: false }, axisLine: { lineStyle: { color: chartInk.border } },
        axisLabel: { color: chartInk.muted, fontSize: 11, hideOverlap: true, formatter: monthLabel }
      },
      yAxis: {
        type: 'value', min: 0, minInterval: 1, splitNumber: 3,
        axisLabel: { color: chartInk.muted, fontSize: 11 },
        splitLine: { lineStyle: { color: chartInk.grid, type: 'dashed' } }
      },
      series: [lineSeries]
    }
  })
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

<style scoped>
.statistics-page .search-form {
  margin-bottom: 0;
}

.trend-multiples {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.trend-mini {
  --analytics-plot-height: 188px;
  min-width: 0;
  padding: 2px 10px 4px;
  border: 1px solid #e5eeeb;
  border-radius: 10px;
  background: #f8f9f7;
}

.trend-mini-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  min-height: 30px;
  padding: 6px 2px 0;
}

.trend-mini-label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  color: var(--app-ink, #1f2a30);
  font-size: 12px;
  font-weight: 600;
}

.trend-mini-label i {
  width: 7px;
  height: 7px;
  flex: none;
  border-radius: 50%;
}

.trend-mini-unit {
  color: var(--app-muted, #5f7078);
  font-size: 12px;
  white-space: nowrap;
}

@container analytics-panel (max-width: 560px) {
  .trend-multiples { grid-template-columns: minmax(0, 1fr); }
}
</style>
