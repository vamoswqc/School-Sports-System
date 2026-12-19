<template>
  <section v-loading="loadingCatalog" aria-label="已发布成绩">
    <EventProjectSplitLayout
      :events="splitEvents"
      :loading-events="loadingCatalog"
      :selected-event-id="selectedEventId"
      :projects="splitProjects"
      :loading-projects="loadingCatalog"
      :selected-project-ids="selectedProjectIds"
      empty-projects-text="该赛事暂无已发布成绩项目"
      @select-event="handleSelectEvent"
      @update:selected-project-ids="handleSelectProjects"
    >
      <template #header-actions>
        <el-button size="small" :icon="Refresh" :loading="loadingCatalog || loadingRows" @click="refreshCatalog">刷新</el-button>
      </template>

      <template #default="{ selectedSummary }">
        <!-- 当勾选了单一项目时：直接展示前三名领奖台 + 完整成绩榜 -->
        <div v-if="activeSingleProject" class="published-board-card">
          <header class="board-header">
            <div class="board-header-main">
              <el-button v-if="currentEventProjects.length > 1" size="small" plain @click="showAllEventProjects">
                <el-icon><ArrowLeft /></el-icon>全部项目概览
              </el-button>
              <div class="board-title-group">
                <h2>{{ activeSingleProject.sportItemName }} 成绩榜</h2>
                <span v-if="formatEventDate(activeSingleProject.eventStartDate, activeSingleProject.eventEndDate)" class="board-date-pill">
                  {{ formatEventDate(activeSingleProject.eventStartDate, activeSingleProject.eventEndDate) }}
                </span>
              </div>
            </div>
            <span v-if="!loadingRows && !loadFailed" class="board-count-pill">已发布 {{ total }} 条</span>
          </header>

          <div v-if="ownResult" class="personal-result-banner">
            <span class="personal-badge">我的成绩</span>
            <strong class="personal-score-value">{{ personalResultValue(ownResult) }}</strong>
            <span v-if="ownResult.ranking != null" class="personal-rank-pill">第 {{ ownResult.ranking }} 名</span>
          </div>

          <div v-if="podiumRows.length" class="podium-section" aria-label="前三名领奖台">
            <article
              v-for="entry in podiumRows"
              :key="`${entry.ranking}-${entry.participantName}`"
              class="podium-card"
              :class="[`rank-${entry.ranking}`, { 'is-champion': entry.ranking === 1, 'is-mine': entry.mine }]"
            >
              <div class="podium-top">
                <span class="podium-medal">{{ podiumLabel(entry.ranking!) }}</span>
                <el-tag v-if="entry.mine" size="small" effect="light" type="primary">我参与的</el-tag>
              </div>
              <div class="podium-name" :title="entry.participantName">{{ entry.participantName }}</div>
              <div class="podium-score">
                <strong>{{ entry.score }}</strong>
                <span v-if="entry.unit">{{ entry.unit }}</span>
              </div>
            </article>
          </div>

          <LeaderboardTable :rows="rows" :loading="loadingRows" :empty-text="emptyText" />
          <el-pagination v-if="total > pageSize" class="mt-20" :current-page="current" :page-size="pageSize"
            :total="total" layout="total, prev, pager, next" @current-change="loadResults" />
        </div>

        <!-- 多项目或全部赛事时：展示项目成绩榜单卡片网格，点击即展开该项目完整领奖台与成绩榜 -->
        <div v-else class="published-board-card">
          <div class="published-toolbar">
            <div class="published-toolbar-left">
              <strong>公示成绩榜</strong>
              <span class="board-count-pill">共 {{ matchingProjects.length }} 个项目</span>
              <span v-if="selectedEventId && currentEventProjects.length" class="published-scope-hint">
                {{ selectedSummary }}
              </span>
            </div>
            <el-input v-model="keyword" size="small" class="project-search" placeholder="搜索项目或赛事名称..." clearable />
          </div>

          <div v-if="matchingProjects.length" class="project-grid">
            <article
              v-for="project in matchingProjects.slice(0, shown)"
              :key="project.sportItemId"
              class="project-card"
              :class="{ 'has-personal': personalByProject.has(project.sportItemId) }"
              tabindex="0"
              role="button"
              @click="openProjectInline(project)"
              @keydown.enter.prevent="openProjectInline(project)"
            >
              <div class="project-card-top">
                <span class="project-event-tag">{{ project.eventName }}</span>
                <span v-if="cardEventTime(project)" class="project-date">{{ cardEventTime(project) }}</span>
              </div>
              <div class="project-name">{{ project.sportItemName }}</div>
              <div class="project-metrics">
                <div class="metric-block">
                  <div class="metric-label">榜首成绩</div>
                  <strong class="metric-value is-best">{{ displayScore(project.bestScore, project.bestUnit) }}</strong>
                </div>
                <div class="metric-block">
                  <div class="metric-label">已发布</div>
                  <strong class="metric-value">{{ project.publishedCount }} 条</strong>
                </div>
              </div>
              <div v-if="personalByProject.has(project.sportItemId)" class="project-personal-chip">
                {{ personalSummary(personalByProject.get(project.sportItemId)!) }}
              </div>
              <div class="project-card-footer">
                <span v-if="project.publishedAt" class="publish-time">{{ project.publishedAt.slice(0, 10) }} 发布</span>
                <span class="view-board">
                  查看完整榜单
                  <el-icon><ArrowRight /></el-icon>
                </span>
              </div>
            </article>
          </div>
          <el-empty v-else-if="!loadingCatalog" :image-size="68" :description="emptyText" />
          <div v-if="matchingProjects.length > shown" class="load-more">
            <el-button @click="shown += pageSize">查看更多榜单</el-button>
          </div>
        </div>
      </template>
    </EventProjectSplitLayout>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeft, ArrowRight, Refresh } from '@element-plus/icons-vue'
import { get } from '@/utils/request'
import { useUserStore } from '@/stores/user'
import LeaderboardTable, { type LeaderboardRow } from './LeaderboardTable.vue'
import EventProjectSplitLayout, { type SplitEventItem, type SplitProjectItem } from '@/components/EventProjectSplitLayout.vue'

interface PublishedProject {
  eventId: number
  eventName: string
  sportItemId: number
  sportItemName: string
  publishedCount: number
  bestScore: number | null
  bestUnit?: string
  eventStartDate?: string
  eventEndDate?: string
  publishedAt?: string
}

interface PersonalPlacement {
  sportItemId: number
  score: number | null
  unit?: string
  ranking: number | null
  resultStatus: string
}

const route = useRoute()
const userStore = useUserStore()

const keyword = ref(typeof route.query.q === 'string' ? route.query.q : '')
const selectedEventId = ref<number | null>(null)
const selectedProjectIds = ref<number[]>([])
const catalog = ref<PublishedProject[]>([])
const personal = ref<PersonalPlacement[]>([])
const rows = ref<LeaderboardRow[]>([])
const total = ref(0)
const pageSize = 20
const shown = ref(pageSize)
const current = ref(1)
const loadingRows = ref(false)
const loadingCatalog = ref(false)
const loadFailed = ref(false)
let resultRequest = 0

const splitEvents = computed<SplitEventItem[]>(() => {
  const map = new Map<number, { item: SplitEventItem; count: number }>()
  for (const p of catalog.value) {
    const existing = map.get(p.eventId)
    if (existing) {
      existing.count++
      existing.item.sportItemCount = existing.count
      existing.item.subText = `${existing.count} 项已发布` + (p.eventStartDate ? ` · ${p.eventStartDate.slice(5)}` : '')
    } else {
      map.set(p.eventId, {
        count: 1,
        item: {
          id: p.eventId,
          name: p.eventName,
          sportItemCount: 1,
          startDate: p.eventStartDate,
          subText: `1 项已发布` + (p.eventStartDate ? ` · ${p.eventStartDate.slice(5)}` : '')
        }
      })
    }
  }
  return Array.from(map.values()).map(v => v.item)
})

const currentEventProjects = computed(() =>
  selectedEventId.value ? catalog.value.filter(p => p.eventId === selectedEventId.value) : []
)

const splitProjects = computed<SplitProjectItem[]>(() =>
  currentEventProjects.value.map(p => ({
    id: p.sportItemId,
    name: p.sportItemName,
    count: p.publishedCount
  }))
)

const activeSingleProject = computed(() => {
  if (!selectedEventId.value || selectedProjectIds.value.length !== 1) return null
  return currentEventProjects.value.find(p => p.sportItemId === selectedProjectIds.value[0]) || null
})

const matchingProjects = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  const selectedSet = new Set(selectedProjectIds.value)
  return catalog.value.filter(project => {
    if (selectedEventId.value) {
      if (project.eventId !== selectedEventId.value) return false
      if (selectedProjectIds.value.length > 0 && !selectedSet.has(project.sportItemId)) return false
    }
    return !query || project.sportItemName.toLowerCase().includes(query) || project.eventName.toLowerCase().includes(query)
  })
})

const personalByProject = computed(() => new Map(personal.value.map(row => [row.sportItemId, row])))
const ownResult = computed(() => activeSingleProject.value && personalByProject.value.get(activeSingleProject.value.sportItemId))
const podiumRows = computed(() => {
  if (current.value !== 1) return []
  const top = rows.value
    .filter(row => row.ranking != null && row.ranking >= 1 && row.ranking <= 3 && row.score != null && row.resultStatus === 'NORMAL')
    .slice(0, 3)
  if (!top.length) return []
  if (top.length === 3) return [top[1], top[0], top[2]]
  return top
})

const emptyText = computed(() => {
  if (loadFailed.value) return '加载失败，请刷新后重试'
  if (activeSingleProject.value) return '该项目成绩未发布'
  return keyword.value.trim() ? '没有匹配的已发布榜单' : '暂无已发布成绩'
})

watch(keyword, () => { shown.value = pageSize })
watch(activeSingleProject, (proj) => {
  if (proj) {
    current.value = 1
    void loadResults(1)
  } else {
    rows.value = []
    total.value = 0
  }
})

onMounted(refreshCatalog)

async function refreshCatalog() {
  if (loadingCatalog.value) return
  loadingCatalog.value = true
  loadFailed.value = false
  try {
    const [catalogResponse, personalResponse] = await Promise.allSettled([
      get<PublishedProject[]>('/results/published/projects'),
      userStore.isStudent ? get<PersonalPlacement[]>('/results/my') : Promise.resolve({ data: [] as PersonalPlacement[] })
    ])
    personal.value = personalResponse.status === 'fulfilled' ? personalResponse.value.data : []
    if (catalogResponse.status === 'rejected') {
      loadFailed.value = true
      return
    }
    catalog.value = catalogResponse.value.data || []

    const linkedEvent = Number(route.query.eventId) || null
    const linkedProject = Number(route.query.sportItemId) || null
    if (linkedEvent && catalog.value.some(p => p.eventId === linkedEvent)) {
      selectedEventId.value = linkedEvent
      const items = catalog.value.filter(p => p.eventId === linkedEvent)
      selectedProjectIds.value = linkedProject && items.some(p => p.sportItemId === linkedProject)
        ? [linkedProject]
        : items.map(p => p.sportItemId)
    } else if (selectedEventId.value === null && splitEvents.value.length) {
      const firstId = splitEvents.value[0].id
      selectedEventId.value = firstId
      selectedProjectIds.value = catalog.value.filter(p => p.eventId === firstId).map(p => p.sportItemId)
    }
    if (activeSingleProject.value) {
      await loadResults(current.value)
    }
  } finally {
    loadingCatalog.value = false
  }
}

function handleSelectEvent(eventId: number | null) {
  selectedEventId.value = eventId
  shown.value = pageSize
  if (!eventId) {
    selectedProjectIds.value = []
    return
  }
  selectedProjectIds.value = catalog.value.filter(p => p.eventId === eventId).map(p => p.sportItemId)
}

function handleSelectProjects(ids: number[]) {
  selectedProjectIds.value = ids
  shown.value = pageSize
}

function openProjectInline(project: PublishedProject) {
  selectedEventId.value = project.eventId
  selectedProjectIds.value = [project.sportItemId]
}

function showAllEventProjects() {
  if (!selectedEventId.value) return
  selectedProjectIds.value = currentEventProjects.value.map(p => p.sportItemId)
}

async function loadResults(page: number) {
  const proj = activeSingleProject.value
  if (!proj) {
    rows.value = []
    total.value = 0
    return
  }
  const request = ++resultRequest
  loadingRows.value = true
  loadFailed.value = false
  try {
    const response = await get<{ records: LeaderboardRow[]; total: number; current: number }>('/results/published', {
      eventId: proj.eventId, sportItemId: proj.sportItemId, current: page, size: pageSize
    })
    if (request !== resultRequest) return
    rows.value = response.data.records
    total.value = response.data.total
    current.value = response.data.current
  } catch {
    if (request === resultRequest) {
      rows.value = []
      total.value = 0
      loadFailed.value = true
    }
  } finally {
    if (request === resultRequest) loadingRows.value = false
  }
}

function podiumLabel(ranking: number) {
  if (ranking === 1) return '冠军 · 第 1 名'
  if (ranking === 2) return '亚军 · 第 2 名'
  if (ranking === 3) return '季军 · 第 3 名'
  return `第 ${ranking} 名`
}

function formatEventDate(start?: string, end?: string) {
  if (!start && !end) return ''
  if (!end || start === end) return start || end || ''
  if (!start) return end
  return start.slice(0, 4) === end.slice(0, 4) ? `${start} ~ ${end.slice(5)}` : `${start} ~ ${end}`
}

function cardEventTime(project: PublishedProject) {
  return formatEventDate(project.eventStartDate, project.eventEndDate) || project.publishedAt?.slice(0, 10) || ''
}

function displayScore(score: number | null, unit?: string) {
  return score == null ? '—' : `${score}${unit ? ' ' + unit : ''}`
}

function personalResultValue(row: PersonalPlacement) {
  const names: Record<string, string> = { DNS: '未出赛', DNF: '未完成', DSQ: '取消资格' }
  if (row.resultStatus && row.resultStatus !== 'NORMAL') return names[row.resultStatus] || row.resultStatus
  return displayScore(row.score, row.unit)
}

function personalSummary(row: PersonalPlacement) {
  const rank = row.ranking != null ? ` · 第 ${row.ranking} 名` : ''
  return `我的成绩：${personalResultValue(row)}${rank}`
}
</script>

<style lang="scss" scoped>
.published-board-card {
  border: 1px solid #dde3e1;
  border-radius: 14px;
  background: #fff;
  padding: 16px;
  box-shadow: 0 3px 14px rgb(24 55 61 / 3%);
}

.published-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px 14px;
  padding-bottom: 12px;
  margin-bottom: 14px;
  border-bottom: 1px solid #eef1f0;
}

.published-toolbar-left {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  strong { font-size: 15px; color: #1f2a30; }
}

.published-scope-hint { font-size: 12px; color: #6d848c; }
.project-search { width: 220px; }

.board-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px 14px;
  padding-bottom: 12px;
  margin-bottom: 14px;
  border-bottom: 1px solid #eef1f0;
}

.board-header-main {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.board-title-group {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  h2 { margin: 0; font-size: 17px; color: #183640; }
}

.board-date-pill {
  padding: 2px 9px;
  border-radius: 999px;
  background: #f1f6f5;
  color: #5b727a;
  font-size: 12px;
}

.board-count-pill {
  padding: 2px 9px;
  border-radius: 999px;
  background: #eef7f3;
  color: #0f766e;
  font-size: 12px;
  font-weight: 600;
}

.personal-result-banner {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
  padding: 10px 14px;
  border-radius: 10px;
  background: linear-gradient(90deg, #ebf7f3, #f5fbf9);
  border: 1px solid #c9e6dc;
}

.personal-badge {
  padding: 2px 8px;
  border-radius: 999px;
  background: #0f766e;
  color: #fff;
  font-size: 12px;
  font-weight: 600;
}

.personal-score-value { font-size: 16px; color: #144d46; }
.personal-rank-pill { font-size: 13px; font-weight: 600; color: #0f766e; }

.podium-section {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: center;
  gap: 12px;
  margin-bottom: 20px;
  padding: 16px 12px 4px;
  border: 1px solid #e2ecea;
  border-radius: 14px;
  background: radial-gradient(circle at 50% 0%, rgb(232 190 114 / 13%), transparent 46%), linear-gradient(180deg, #f8f9f7, #fff);
}

.podium-card {
  position: relative;
  flex: 1 1 190px;
  max-width: 280px;
  min-height: 112px;
  padding: 15px 16px;
  overflow: hidden;
  border: 1px solid #e2ecea;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 5px 16px rgb(24 49 45 / 4%);
  &.is-champion {
    min-height: 140px;
    border-color: #dfbf68;
    background: linear-gradient(160deg, #fff9e8 0%, #fffdf6 55%, #fff 100%);
    box-shadow: 0 10px 26px rgb(138 93 20 / 14%);
    transform: translateY(-9px);
  }
  &.rank-2 { border-color: #d5dfe5; background: linear-gradient(165deg, #f7f9fb, #fff); }
  &.rank-3 { border-color: #e6d0c1; background: linear-gradient(165deg, #fbf5ef, #fff); }
  &.is-mine { box-shadow: 0 0 0 2px rgb(15 118 110 / 26%), 0 8px 20px rgb(24 49 45 / 7%); }
  &::after { position: absolute; right: -24px; bottom: -42px; width: 92px; height: 92px; content: ''; border: 1px solid currentColor; border-radius: 50%; outline: 1px solid currentColor; outline-offset: -10px; opacity: .08; pointer-events: none; }
}

.podium-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  margin-bottom: 9px;
}

.podium-medal {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 12px;
  font-weight: 700;
  color: #566a73;
  &::before { display: grid; flex: none; place-items: center; width: 24px; height: 24px; border: 1px solid currentColor; border-radius: 50%; font-size: 12px; font-weight: 700; background: rgb(255 255 255 / 65%); }
}
.rank-1 .podium-medal { color: #8a5d14; }
.rank-2 .podium-medal { color: #566a73; }
.rank-3 .podium-medal { color: #8f5230; }
.rank-1 .podium-medal::before { content: '1'; }
.rank-2 .podium-medal::before { content: '2'; }
.rank-3 .podium-medal::before { content: '3'; }
.podium-name { font-size: 15px; font-weight: 600; color: #1f2a30; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.podium-card.is-champion .podium-name { font-size: 17px; }
.podium-score {
  display: flex;
  align-items: baseline;
  gap: 4px;
  margin-top: 7px;
  strong { font-size: 22px; line-height: 1.1; color: #0f766e; font-variant-numeric: tabular-nums; letter-spacing: -.02em; }
  span { font-size: 12px; color: #5f7078; }
}
.podium-card.is-champion .podium-score strong { font-size: 28px; color: #8a5d14; }
.podium-card.rank-2 .podium-score strong { color: #566a73; }
.podium-card.rank-3 .podium-score strong { color: #8f5230; }

.project-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 12px;
}

.project-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px;
  border: 1px solid #e2eeec;
  border-radius: 12px;
  background: #fbfdfc;
  cursor: pointer;
  transition: border-color .15s, box-shadow .15s, transform .15s;
  &:hover {
    border-color: #8cc9ba;
    box-shadow: 0 5px 16px rgb(20 68 62 / 7%);
    transform: translateY(-1px);
  }
  &.has-personal { border-left: 3px solid #0f766e; }
}

.project-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
}

.project-event-tag { color: #157c6e; font-weight: 500; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.project-date { color: #7e939b; flex: none; }
.project-name { font-size: 16px; font-weight: 650; color: #1a3842; }

.project-metrics {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
  padding: 8px 10px;
  border-radius: 9px;
  background: #f3f9f7;
}

.metric-label { font-size: 12px; color: #6f868e; }
.metric-value { font-size: 14px; color: #203d47; &.is-best { color: #0f766e; } }

.project-personal-chip {
  padding: 5px 9px;
  border-radius: 7px;
  background: #e9f6f2;
  color: #136d62;
  font-size: 12px;
  font-weight: 600;
}

.project-card-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 8px;
  border-top: 1px solid #ecf4f2;
  font-size: 12px;
}

.publish-time { color: #7f949c; }
.view-board { display: inline-flex; align-items: center; gap: 3px; color: #0f766e; font-weight: 600; }
.load-more { margin-top: 16px; text-align: center; }
.mt-20 { margin-top: 16px; }

@media (max-width: 620px) {
  .podium-section { flex-direction: column; align-items: stretch; padding: 12px; }
  .podium-card { flex: none; max-width: none; min-height: 0; }
  .podium-rank-1, .podium-card.rank-1 { order: -1; transform: none; }
  .podium-card.is-champion { transform: none; min-height: 0; }
}
</style>
