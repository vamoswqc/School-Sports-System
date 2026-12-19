<template>
  <section aria-label="我的成绩">
    <!-- 搜索表单 -->
    <el-form :inline="true" class="search-form" @submit.prevent="search">
      <el-form-item label="赛事">
        <el-select v-model="filters.eventId" class="event-filter" placeholder="全部赛事" clearable filterable
          @change="filters.sportItemId = undefined">
          <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="项目">
        <el-select v-model="filters.sportItemId" class="project-filter" placeholder="全部项目" clearable filterable>
          <el-option v-for="item in projectOptions" :key="item.id" :label="item.name" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <!-- 交互式荣誉 KPI 卡片 -->
    <div class="honor-metrics mb-20" role="group" aria-label="按奖牌筛选我的成绩">
      <button type="button" class="honor-card is-total" :class="{ 'is-active': !medalFilter }"
        :aria-pressed="!medalFilter" @click="toggleMedalFilter('')">
        <div class="honor-card-top">
          <span class="honor-label">已出成绩项目</span>
          <span class="honor-badge">全部</span>
        </div>
        <div class="honor-value">{{ publishedCount }}</div>
        <div class="honor-sub">共参加 {{ statistics.totalEvents }} 场赛事</div>
      </button>

      <button type="button" class="honor-card is-gold" :class="{ 'is-active': medalFilter === 'GOLD' }"
        :aria-pressed="medalFilter === 'GOLD'" @click="toggleMedalFilter('GOLD')">
        <div class="honor-card-top">
          <span class="honor-label">🥇 金牌</span>
          <span class="honor-badge">{{ medalFilter === 'GOLD' ? '筛选中' : '点击筛选' }}</span>
        </div>
        <div class="honor-value">{{ statistics.goldMedals }}</div>
        <div class="honor-sub">占已出成绩 {{ sharePct(statistics.goldMedals) }}</div>
      </button>

      <button type="button" class="honor-card is-silver" :class="{ 'is-active': medalFilter === 'SILVER' }"
        :aria-pressed="medalFilter === 'SILVER'" @click="toggleMedalFilter('SILVER')">
        <div class="honor-card-top">
          <span class="honor-label">🥈 银牌</span>
          <span class="honor-badge">{{ medalFilter === 'SILVER' ? '筛选中' : '点击筛选' }}</span>
        </div>
        <div class="honor-value">{{ statistics.silverMedals }}</div>
        <div class="honor-sub">占已出成绩 {{ sharePct(statistics.silverMedals) }}</div>
      </button>

      <button type="button" class="honor-card is-bronze" :class="{ 'is-active': medalFilter === 'BRONZE' }"
        :aria-pressed="medalFilter === 'BRONZE'" @click="toggleMedalFilter('BRONZE')">
        <div class="honor-card-top">
          <span class="honor-label">🥉 铜牌</span>
          <span class="honor-badge">{{ medalFilter === 'BRONZE' ? '筛选中' : '点击筛选' }}</span>
        </div>
        <div class="honor-value">{{ statistics.bronzeMedals }}</div>
        <div class="honor-sub">占已出成绩 {{ sharePct(statistics.bronzeMedals) }}</div>
      </button>
    </div>

    <!-- 双栏个人成绩可视化 -->
    <div v-if="records.length" class="analytics-grid my-visual-grid mb-20">
      <section class="analytics-panel" aria-labelledby="my-rank-dist-title">
        <header class="analytics-panel-header">
          <h2 id="my-rank-dist-title">名次与奖牌构成</h2>
          <span class="analytics-panel-note">已发布成绩 · 点击扇区快速筛选</span>
        </header>
        <div class="my-donut-wrap">
          <div class="my-donut-box">
            <AnalyticsChart :option="donutOption" :busy="loading" empty-text="暂无成绩分布" @select="onDonutSelect" />
            <div v-if="donutOption" class="my-donut-center" aria-hidden="true">
              <strong>{{ medalRate }}%</strong>
              <span>获奖率</span>
            </div>
          </div>
          <ul class="my-donut-legend" aria-label="名次图例">
            <li v-for="item in rankSlices" :key="item.key">
              <button type="button" class="legend-btn" :class="{ 'is-clickable': !!item.medal, 'is-active': !!item.medal && medalFilter === item.medal }"
                @click="item.medal && toggleMedalFilter(item.medal)">
                <span class="legend-dot" :style="{ backgroundColor: item.color }"></span>
                <span class="legend-name">{{ item.name }}</span>
                <strong>{{ item.value }}</strong>
              </button>
            </li>
          </ul>
        </div>
      </section>

      <section class="analytics-panel" aria-labelledby="my-event-bar-title">
        <header class="analytics-panel-header">
          <h2 id="my-event-bar-title">各赛事成绩收获</h2>
          <span class="analytics-panel-note">{{ eventBreakdown.length > 6 ? '展示前 6 场 · ' : '' }}点击柱条定位明细</span>
        </header>
        <div class="my-bar-box">
          <AnalyticsChart :option="eventBarOption" :busy="loading" empty-text="暂无赛事收获数据" @select="onEventBarSelect" />
        </div>
      </section>
    </div>

    <!-- 当前筛选提示条 -->
    <div class="my-results-bar">
      <div class="my-results-summary">
        <strong>成绩明细</strong>
        <span class="my-results-count">共 {{ total }} 条</span>
        <el-tag v-if="medalFilter" size="small" closable type="warning" effect="light" @close="toggleMedalFilter('')">
          {{ medalLabelMap[medalFilter] }}
        </el-tag>
        <el-tag v-if="appliedEventName" size="small" closable effect="light" @close="clearEventFilter">
          {{ appliedEventName }}
        </el-tag>
        <el-tag v-if="appliedProjectName" size="small" closable type="info" effect="light" @close="clearProjectFilter">
          {{ appliedProjectName }}
        </el-tag>
      </div>
      <el-button v-if="hasActiveFilter" link type="primary" @click="resetQuery">查看全部</el-button>
    </div>

    <!-- 数据表格 -->
    <el-table :data="tableData" v-loading="loading" :empty-text="emptyText" class="my-results-table">
      <el-table-column prop="eventName" label="赛事名称" min-width="150" />
      <el-table-column prop="sportItemName" label="运动项目" min-width="120" />
      <el-table-column label="成绩" width="130">
        <template #default="{ row }">
          <el-tag v-if="row.unpublished" type="info" effect="plain">成绩未发布</el-tag>
          <strong v-else class="my-score-value">{{ scoreLabel(row) }}</strong>
        </template>
      </el-table-column>
      <el-table-column prop="ranking" label="名次" width="108" align="center">
        <template #default="{ row }">
          <span v-if="row.unpublished" class="rank-empty">—</span>
          <span v-else-if="row.ranking >= 1 && row.ranking <= 3" class="rank-pill" :class="`is-rank-${row.ranking}`">
            第 {{ row.ranking }} 名
          </span>
          <span v-else class="rank-number">{{ row.ranking == null ? '—' : '第 ' + row.ranking + ' 名' }}</span>
        </template>
      </el-table-column>
      <el-table-column v-if="tableData.some(row => row.teamName)" prop="teamName" label="队伍" min-width="140" />
      <el-table-column prop="createTime" label="记录时间" width="160" />
      <el-table-column label="操作" min-width="185">
        <template #default="{ row }">
          <template v-if="row.unpublished">
            <el-button type="primary" link @click="handleViewEvent(row)">查看赛事</el-button>
          </template>
          <template v-else>
            <el-button type="primary" link @click="details = row">查看成绩</el-button>
            <el-button type="primary" link @click="viewLeaderboard(row)">查看项目榜单</el-button>
          </template>
        </template>
      </el-table-column>
    </el-table>

    <!-- 分页 -->
    <el-pagination
      v-if="total > 0"
      class="mt-20"
      v-model:current-page="queryParams.current"
      v-model:page-size="queryParams.size"
      :page-sizes="[10, 20, 50, 100]"
      :total="total"
      layout="total, sizes, prev, pager, next, jumper"
    />

    <el-dialog :model-value="!!details" title="成绩详情" width="560px" @close="details = null">
      <el-descriptions v-if="details" :column="2" border>
        <el-descriptions-item label="赛事">{{ details.eventName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="项目">{{ details.sportItemName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="成绩">{{ scoreLabel(details) }}</el-descriptions-item>
        <el-descriptions-item label="名次">{{ details.ranking ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="积分">{{ details.points ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="记录时间">{{ details.createTime || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="details.teamName" label="队伍" :span="2">{{ details.teamName }} · {{ details.memberNames?.join('、') }}</el-descriptions-item>
        <el-descriptions-item v-if="details.scoreText" label="成绩说明" :span="2">{{ details.scoreText }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ details.remark || '—' }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button v-if="details" type="primary" @click="handleViewEvent(details)">查看赛事</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRouter } from 'vue-router'
import type { EChartsOption } from 'echarts'
import { get } from '@/utils/request'
import { useStudentShortcuts } from '@/router/studentShortcuts'
import AnalyticsChart from '@/components/analytics/AnalyticsChart.vue'
import { chartInk, chartPalette, chartTooltip } from '@/styles/chartTheme'

const router = useRouter()
const { shortcut, remember, restore } = useStudentShortcuts()
const statusNames: Record<string, string> = { NORMAL: '正常', DNS: '未出赛', DNF: '未完成', DSQ: '取消资格' }

type MedalFilter = '' | 'GOLD' | 'SILVER' | 'BRONZE'
const medalLabelMap: Record<Exclude<MedalFilter, ''>, string> = {
  GOLD: '仅看金牌（第1名）',
  SILVER: '仅看银牌（第2名）',
  BRONZE: '仅看铜牌（第3名）'
}

interface PersonalResult {
  id: number
  eventId: number
  eventName: string
  sportItemId: number
  sportItemName: string
  resultStatus: string
  score: number | null
  unit?: string
  ranking: number | null
  points?: number
  createTime?: string
  teamName?: string
  memberNames?: string[]
  scoreText?: string
  remark?: string
  unpublished?: boolean
}

const loading = ref(false)
const records = ref<PersonalResult[]>([])
const details = ref<PersonalResult | null>(null)
const failed = ref(false)
type ResultFilters = { eventId?: number; sportItemId?: number }
const saved = restore<{
  filters: ResultFilters
  appliedFilters: ResultFilters
  medalFilter?: MedalFilter
  current: number
  size: number
  detailsId: number | null
}>('personalResultView')
let detailsToRestore = saved?.detailsId
const filters = reactive<ResultFilters>({ ...saved?.filters })
const appliedFilters = ref<ResultFilters>({ ...saved?.appliedFilters })
const medalFilter = ref<MedalFilter>(saved?.medalFilter ?? '')

const eventOptions = computed(() => Array.from(
  new Map(records.value.map(row => [row.eventId, row.eventName])),
  ([id, name]) => ({ id, name })
))
const projectOptions = computed(() => Array.from(
  new Map(records.value.filter(row => !filters.eventId || row.eventId === filters.eventId)
    .map(row => [row.sportItemId, row.sportItemName])),
  ([id, name]) => ({ id, name })
))

const queryParams = reactive({
  current: saved?.current ?? 1,
  size: saved?.size ?? 10
})

const publishedRecords = computed(() => records.value.filter(row => !row.unpublished))
const publishedCount = computed(() => publishedRecords.value.length)
const medalRate = computed(() => {
  if (!publishedCount.value) return 0
  const medals = publishedRecords.value.filter(r => r.ranking != null && r.ranking >= 1 && r.ranking <= 3).length
  return Math.round((medals / publishedCount.value) * 100)
})

const appliedEventName = computed(() => eventOptions.value.find(e => e.id === appliedFilters.value.eventId)?.name ?? '')
const appliedProjectName = computed(() => records.value.find(r => r.sportItemId === appliedFilters.value.sportItemId)?.sportItemName ?? '')
const hasActiveFilter = computed(() => !!medalFilter.value || !!appliedFilters.value.eventId || !!appliedFilters.value.sportItemId)

const filtered = computed(() => records.value.filter(row => {
  if (appliedFilters.value.eventId && row.eventId !== appliedFilters.value.eventId) return false
  if (appliedFilters.value.sportItemId && row.sportItemId !== appliedFilters.value.sportItemId) return false
  if (medalFilter.value === 'GOLD') return !row.unpublished && row.ranking === 1
  if (medalFilter.value === 'SILVER') return !row.unpublished && row.ranking === 2
  if (medalFilter.value === 'BRONZE') return !row.unpublished && row.ranking === 3
  return true
}))
const total = computed(() => filtered.value.length)
const emptyText = computed(() => {
  if (failed.value) return '成绩加载失败，请重新查询'
  return hasActiveFilter.value ? '没有匹配的成绩记录' : '暂无参赛成绩记录'
})
const tableData = computed(() => {
  const offset = (queryParams.current - 1) * queryParams.size
  return filtered.value.slice(offset, offset + queryParams.size)
})

const statistics = reactive({
  totalEvents: 0,
  goldMedals: 0,
  silverMedals: 0,
  bronzeMedals: 0
})

const medalPalette = {
  gold: '#9a6918',
  silver: '#64748b',
  bronze: '#9a5f35',
  other: chartPalette[0]
}

// The donut only counts published results, so its slices and the central medal rate share one denominator.
const rankSlices = computed(() => {
  const gold = publishedRecords.value.filter(r => r.ranking === 1).length
  const silver = publishedRecords.value.filter(r => r.ranking === 2).length
  const bronze = publishedRecords.value.filter(r => r.ranking === 3).length
  const other = publishedRecords.value.filter(r => !r.ranking || r.ranking > 3).length
  const list: { key: string; name: string; value: number; color: string; medal?: MedalFilter }[] = [
    { key: 'gold', name: '金牌（第1名）', value: gold, color: medalPalette.gold, medal: 'GOLD' },
    { key: 'silver', name: '银牌（第2名）', value: silver, color: medalPalette.silver, medal: 'SILVER' },
    { key: 'bronze', name: '铜牌（第3名）', value: bronze, color: medalPalette.bronze, medal: 'BRONZE' },
    { key: 'other', name: '其他完赛名次', value: other, color: medalPalette.other }
  ]
  return list.filter(item => item.value > 0)
})

const donutOption = computed<EChartsOption | null>(() => {
  if (!rankSlices.value.length) return null
  return {
    tooltip: {
      ...chartTooltip, trigger: 'item', renderMode: 'richText', confine: true,
      formatter: '{b}\n{c} 项（{d}%）'
    },
    series: [{
      name: '成绩分布',
      type: 'pie',
      radius: ['62%', '88%'],
      center: ['50%', '50%'],
      itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 4 },
      label: { show: false },
      labelLine: { show: false },
      emphasis: { scaleSize: 5 },
      data: rankSlices.value.map(item => ({
        name: item.name,
        value: item.value,
        medalKey: item.medal ?? '',
        itemStyle: { color: item.color }
      }))
    }]
  }
})

const eventBreakdown = computed(() => {
  const map = new Map<number, { id: number; name: string; gold: number; silver: number; bronze: number; other: number }>()
  for (const row of publishedRecords.value) {
    let bucket = map.get(row.eventId)
    if (!bucket) {
      bucket = { id: row.eventId, name: row.eventName || `赛事 ${row.eventId}`, gold: 0, silver: 0, bronze: 0, other: 0 }
      map.set(row.eventId, bucket)
    }
    if (row.ranking === 1) bucket.gold++
    else if (row.ranking === 2) bucket.silver++
    else if (row.ranking === 3) bucket.bronze++
    else bucket.other++
  }
  return Array.from(map.values())
    .sort((a, b) => (b.gold * 100 + b.silver * 10 + b.bronze + b.other) - (a.gold * 100 + a.silver * 10 + a.bronze + a.other))
})

// Keep the API data untouched; the chart only shows the six strongest events and says so in its header.
const eventBreakdownVisible = computed(() => eventBreakdown.value.slice(0, 6))

const eventBarOption = computed<EChartsOption | null>(() => {
  if (!eventBreakdownVisible.value.length) return null
  const ordered = [...eventBreakdownVisible.value].reverse()
  return {
    tooltip: {
      ...chartTooltip, trigger: 'axis', confine: true,
      axisPointer: { type: 'shadow', shadowStyle: { color: '#f1f6f4' } }
    },
    legend: {
      bottom: 0,
      icon: 'roundRect',
      itemWidth: 10,
      itemHeight: 10,
      textStyle: { color: chartInk.secondary, fontSize: 12 }
    },
    grid: { left: 8, right: 16, top: 8, bottom: 34, containLabel: true },
    xAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: chartInk.grid } },
      axisLabel: { color: chartInk.muted, fontSize: 11 }
    },
    yAxis: {
      type: 'category',
      data: ordered.map(e => e.name.length > 12 ? e.name.slice(0, 12) + '…' : e.name),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: chartInk.regular, fontSize: 12 }
    },
    series: [
      { name: '金牌', type: 'bar', stack: 'total', barMaxWidth: 18, itemStyle: { color: medalPalette.gold }, data: ordered.map(e => e.gold) },
      { name: '银牌', type: 'bar', stack: 'total', barMaxWidth: 18, itemStyle: { color: medalPalette.silver }, data: ordered.map(e => e.silver) },
      { name: '铜牌', type: 'bar', stack: 'total', barMaxWidth: 18, itemStyle: { color: medalPalette.bronze }, data: ordered.map(e => e.bronze) },
      { name: '其他名次', type: 'bar', stack: 'total', barMaxWidth: 18, itemStyle: { color: medalPalette.other, borderRadius: [0, 4, 4, 0] }, data: ordered.map(e => e.other) }
    ]
  }
})

onMounted(() => {
  void loadData()
  void loadStatistics()
})

function sharePct(count: number) {
  if (!publishedCount.value) return '0%'
  return `${Math.round((count / publishedCount.value) * 100)}%`
}

function toggleMedalFilter(next: MedalFilter) {
  medalFilter.value = next && medalFilter.value === next ? '' : next
  queryParams.current = 1
}

function onDonutSelect(params: any) {
  const medalKey = params?.data?.medalKey as MedalFilter | undefined
  if (medalKey) toggleMedalFilter(medalKey)
}

function onEventBarSelect(params: any) {
  const ordered = [...eventBreakdownVisible.value].reverse()
  const item = typeof params?.dataIndex === 'number' ? ordered[params.dataIndex] : undefined
  if (!item) return
  const nextId = appliedFilters.value.eventId === item.id ? undefined : item.id
  filters.eventId = nextId
  filters.sportItemId = undefined
  appliedFilters.value = { eventId: nextId, sportItemId: undefined }
  queryParams.current = 1
}

function clearEventFilter() {
  filters.eventId = undefined
  filters.sportItemId = undefined
  appliedFilters.value = { eventId: undefined, sportItemId: undefined }
  queryParams.current = 1
}

function clearProjectFilter() {
  filters.sportItemId = undefined
  appliedFilters.value = { ...appliedFilters.value, sportItemId: undefined }
  queryParams.current = 1
}

async function loadData() {
  if (loading.value) return
  loading.value = true
  try {
    const [resultRes, regRes] = await Promise.allSettled([
      get<PersonalResult[]>('/results/my'),
      get<any[]>('/registrations/my')
    ])
    if (resultRes.status !== 'fulfilled') {
      failed.value = true
      records.value = []
      return
    }
    const publishedList = resultRes.value.data || []
    const publishedKeys = new Set(publishedList.map(r => `${r.eventId}:${r.sportItemId}`))
    const unpublishedPlaceholders: PersonalResult[] = []
    if (regRes.status === 'fulfilled') {
      for (const reg of (regRes.value.data || [])) {
        if (reg.status === 'APPROVED' && [3, 4].includes(reg.eventStatus)
          && !publishedKeys.has(`${reg.eventId}:${reg.sportItemId}`)) {
          unpublishedPlaceholders.push({
            id: -Number(reg.id),
            eventId: reg.eventId,
            eventName: reg.eventName,
            sportItemId: reg.sportItemId,
            sportItemName: reg.sportItemName,
            resultStatus: 'NORMAL',
            score: null,
            ranking: null,
            teamName: reg.teamName,
            createTime: undefined,
            unpublished: true
          })
        }
      }
    }
    records.value = [...publishedList, ...unpublishedPlaceholders]
    if (detailsToRestore != null) {
      const found = records.value.find(row => row.id === detailsToRestore)
      details.value = found && !found.unpublished ? found : null
      detailsToRestore = null
    }
    failed.value = false
    queryParams.current = Math.min(queryParams.current, Math.max(1, Math.ceil(total.value / queryParams.size)))
  } catch {
    failed.value = true
    records.value = []
  } finally {
    loading.value = false
  }
}

async function loadStatistics() {
  try {
    const res = await get('/results/my/statistics')
    Object.assign(statistics, res.data)
  } catch {
    // 错误由全局请求提示处理
  }
}

function search() {
  appliedFilters.value = { ...filters }
  queryParams.current = 1
  loadData()
}

function resetQuery() {
  filters.eventId = undefined
  filters.sportItemId = undefined
  medalFilter.value = ''
  search()
}

function scoreLabel(row: PersonalResult) {
  if (row.resultStatus && row.resultStatus !== 'NORMAL') return statusNames[row.resultStatus] || '—'
  return row.score == null ? '—' : [row.score, row.unit].filter(value => value != null && value !== '').join(' ')
}

function viewLeaderboard(row: PersonalResult) {
  void router.push(shortcut({ name: 'StudentResults', query: { tab: 'published', eventId: row.eventId, sportItemId: row.sportItemId } }))
}

function handleViewEvent(row: PersonalResult) {
  void router.push(shortcut({ name: 'EventDetail', params: { id: row.eventId } }))
}

onBeforeRouteLeave(rememberResultView)
onBeforeRouteUpdate(rememberResultView)

function rememberResultView() {
  remember('personalResultView', {
    filters: { ...filters },
    appliedFilters: { ...appliedFilters.value },
    medalFilter: medalFilter.value,
    current: queryParams.current,
    size: queryParams.size,
    detailsId: details.value?.id ?? null
  })
}
</script>

<style lang="scss" scoped>
.event-filter {
  width: min(250px, 45vw);
}

.project-filter {
  width: min(200px, 45vw);
}

.honor-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.honor-card {
  position: relative;
  display: flex;
  flex-direction: column;
  text-align: left;
  padding: 16px 18px;
  border-radius: var(--app-radius-md, 12px);
  border: 1px solid var(--app-border, #dde3e1);
  background: #fbfdfc;
  overflow: hidden;
  cursor: pointer;
  font-family: inherit;
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;

  &::before {
    content: '';
    position: absolute;
    inset: 0 0 auto;
    height: 3px;
    background: #0f766e;
  }

  &:hover {
    transform: translateY(-2px);
    box-shadow: 0 6px 18px rgb(24 55 61 / 8%);
  }

  &.is-total {
    background: linear-gradient(180deg, #eef7f3 0%, #ffffff 100%);
    border-color: #cfe3dd;
    &.is-active {
      border-color: #0f766e;
      box-shadow: 0 0 0 2px rgb(22 133 120 / 16%);
    }
  }

  &.is-gold {
    background: linear-gradient(180deg, #fbf7ed 0%, #ffffff 100%);
    border-color: #e6d6b2;
    &::before { background: #9a6918; }
    .honor-value { color: #9a6918; }
    .honor-badge { color: #9a6918; background: #f3e7d1; }
    &.is-active {
      border-color: #9a6918;
      box-shadow: 0 0 0 2px rgb(197 140 42 / 22%);
    }
  }

  &.is-silver {
    background: linear-gradient(180deg, #f3f6f8 0%, #ffffff 100%);
    border-color: #d8e1e7;
    &::before { background: #64748b; }
    .honor-value { color: #566a73; }
    .honor-badge { color: #566a73; background: #e7edf1; }
    &.is-active {
      border-color: #64748b;
      box-shadow: 0 0 0 2px rgb(116 132 145 / 22%);
    }
  }

  &.is-bronze {
    background: linear-gradient(180deg, #faf4ef 0%, #ffffff 100%);
    border-color: #e5d1c3;
    &::before { background: #9a5f35; }
    .honor-value { color: #8f5230; }
    .honor-badge { color: #8f5230; background: #f0e0d6; }
    &.is-active {
      border-color: #9a5f35;
      box-shadow: 0 0 0 2px rgb(180 109 67 / 22%);
    }
  }
}

.honor-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.honor-label {
  font-size: 13px;
  color: #4e6069;
  font-weight: 600;
}

.honor-badge {
  padding: 2px 7px;
  border-radius: 99px;
  font-size: 12px;
  font-weight: 500;
  color: #0f766e;
  background: #e2f1ed;
}

.honor-value {
  margin-top: 8px;
  font-size: 30px;
  font-weight: 700;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
  color: #0f766e;
}

.honor-sub {
  margin-top: 6px;
  font-size: 12px;
  color: #5f7078;
}

.my-visual-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.35fr);
  gap: 16px;
}

.my-donut-wrap {
  display: grid;
  grid-template-columns: 170px minmax(0, 1fr);
  align-items: center;
  gap: 16px;
  min-height: 210px;
}

.my-donut-box {
  position: relative;
  height: 185px;
}

.my-donut-box :deep(.analytics-chart),
.my-donut-box :deep(.analytics-plot),
.my-bar-box :deep(.analytics-chart),
.my-bar-box :deep(.analytics-plot) {
  height: 100%;
  min-height: 185px;
}

.my-bar-box {
  height: 210px;
}

.my-donut-center {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  pointer-events: none;
  strong {
    font-size: 22px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    color: #1f2a30;
  }
  span {
    margin-top: 2px;
    font-size: 12px;
    color: #5f7078;
  }
}

.my-donut-legend {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 6px;
}

.legend-btn {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px;
  border: 1px solid transparent;
  border-radius: 8px;
  background: #f8f9f7;
  color: #4e6069;
  font-size: 12px;
  text-align: left;
  cursor: default;
  font-family: inherit;

  &.is-clickable {
    cursor: pointer;
    &:hover {
      border-color: #cfe3dd;
      background: #edf5f3;
    }
  }

  &.is-active {
    border-color: #0f766e;
    background: #e8f2ef;
    font-weight: 600;
  }

  strong {
    margin-left: auto;
    font-variant-numeric: tabular-nums;
    color: #1f2a30;
  }
}

.legend-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex: none;
}

.my-results-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 12px;
}

.my-results-summary {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  strong {
    font-size: 15px;
    color: #1f2a30;
  }
}

.my-results-count {
  font-size: 12px;
  color: #5f7078;
}

.my-score-value {
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: #1f2a30;
}

.rank-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 3px 10px;
  border-radius: 99px;
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;

  &.is-rank-1 {
    color: #8a5d14;
    background: #f7eedb;
    border: 1px solid #e3d0a8;
  }

  &.is-rank-2 {
    color: #566a73;
    background: #f0f3f5;
    border: 1px solid #d5dde4;
  }

  &.is-rank-3 {
    color: #8f5230;
    background: #f7eee7;
    border: 1px solid #e1c9b9;
  }
}

.rank-number {
  font-weight: 500;
  font-variant-numeric: tabular-nums;
  color: #566a73;
}

.rank-empty {
  color: #74858c;
}

@media (max-width: 960px) {
  .my-visual-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 760px) {
  .honor-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .my-donut-wrap {
    grid-template-columns: 1fr;
  }
}
</style>
