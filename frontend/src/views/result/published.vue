<template>
  <section v-loading="loadingCatalog" aria-label="已发布成绩">
    <template v-if="linkedProject">
      <header class="board-header">
        <div class="board-header-main">
          <el-button class="board-back-btn" :icon="ArrowLeft" plain @click="backAction.handler">
            {{ backAction.label }}
          </el-button>
          <div v-if="selectedProject" class="board-title-group">
            <span class="board-event-pill">{{ selectedProject.eventName }}</span>
            <span v-if="formatEventDate(selectedProject.eventStartDate, selectedProject.eventEndDate)" class="board-date-pill">
              {{ formatEventDate(selectedProject.eventStartDate, selectedProject.eventEndDate) }}
            </span>
            <h2>{{ selectedProject.sportItemName }}成绩榜</h2>
          </div>
          <h2 v-else class="board-fallback-title">项目成绩榜</h2>
        </div>
        <div class="board-header-actions">
          <span v-if="selectedProject && !loadingRows && !loadFailed" class="board-count-pill">
            已发布 {{ total }} 条
          </span>
          <el-button :icon="Refresh" :loading="loadingCatalog || loadingRows" @click="refreshCatalog">刷新</el-button>
        </div>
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

      <LeaderboardTable v-if="selectedProject || loadingCatalog" :rows="rows" :loading="loadingRows" :empty-text="emptyText" />
      <el-empty v-else :description="emptyText" />
      <el-pagination v-if="total > pageSize" class="mt-20" :current-page="current" :page-size="pageSize"
        :total="total" layout="total, prev, pager, next" @current-change="loadResults" />
    </template>

    <template v-else>
      <el-form :inline="true" class="search-form" @submit.prevent>
        <el-form-item label="搜索项目">
          <el-input v-model="keyword" class="project-search" placeholder="输入项目或赛事名称" clearable />
        </el-form-item>
        <el-form-item label="赛事">
          <el-select v-model="eventId" class="event-filter" placeholder="全部赛事" clearable filterable>
            <el-option v-for="event in events" :key="event.id" :label="event.name" :value="event.id" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button :icon="Refresh" :loading="loadingCatalog" @click="refreshCatalog">刷新</el-button>
        </el-form-item>
      </el-form>

      <div v-if="matchingProjects.length" class="leaderboard-heading">
        <h2>{{ keyword.trim() || eventId ? '匹配榜单' : '近期发布' }}</h2>
        <span class="board-count-pill">共 {{ matchingProjects.length }} 个项目</span>
      </div>
      <div class="project-grid">
        <article
          v-for="project in matchingProjects.slice(0, shown)"
          :key="project.sportItemId"
          class="project-card"
          :class="{ 'has-personal': personalByProject.has(project.sportItemId) }"
          tabindex="0"
          role="button"
          @click="openProject(project)"
          @keydown.enter.prevent="openProject(project)"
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
      <el-empty v-if="!loadingCatalog && !matchingProjects.length" :description="emptyText" />
      <div v-if="matchingProjects.length > shown" class="load-more">
        <el-button @click="shown += pageSize">查看更多榜单</el-button>
      </div>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { ArrowLeft, ArrowRight, Refresh } from '@element-plus/icons-vue'
import { get } from '@/utils/request'
import { useStudentShortcuts } from '@/router/studentShortcuts'
import LeaderboardTable, { type LeaderboardRow } from './LeaderboardTable.vue'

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
const router = useRouter()
const { shortcut, returnLabel, returnToSource, remember, restore } = useStudentShortcuts()
const previousPath = router.options.history.state.back
const previousPage = typeof previousPath === 'string' ? router.resolve(previousPath).name : undefined
const scheduleOrigin = previousPage === 'Schedules' ? '返回赛程' : previousPage === 'EventDetail' ? '返回赛事详情' : ''
const linkedEvent = Number(route.query.eventId) || undefined
const linkedProject = Number(route.query.sportItemId) || undefined
const saved = restore<{ keyword: string; eventId: number | null; shown: number }>('publishedOverview')
const keyword = ref(saved?.keyword ?? (typeof route.query.q === 'string' ? route.query.q : ''))
const eventId = ref(saved ? saved.eventId ?? undefined : linkedEvent)
const catalog = ref<PublishedProject[]>([])
const personal = ref<PersonalPlacement[]>([])
const rows = ref<LeaderboardRow[]>([])
const total = ref(0)
const pageSize = 20
const shown = ref(saved?.shown ?? pageSize)
const current = ref(restore<{ current: number }>('publishedBoardView')?.current ?? 1)
const loadingRows = ref(false)
const loadingCatalog = ref(false)
const loadFailed = ref(false)
let resultRequest = 0

const backAction = computed(() => {
  if (returnLabel.value) {
    return {
      label: returnLabel.value === '返回已发布成绩' ? '返回全部榜单' : returnLabel.value,
      handler: returnToSource
    }
  }
  if (scheduleOrigin) {
    return { label: scheduleOrigin, handler: () => router.back() }
  }
  return { label: '返回全部榜单', handler: backToOverview }
})

const events = computed(() => Array.from(
  new Map(catalog.value.map(project => [project.eventId, project.eventName])),
  ([id, name]) => ({ id, name })
))
const matchingProjects = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  return catalog.value.filter(project => (!eventId.value || project.eventId === eventId.value)
    && (project.sportItemName.toLowerCase().includes(query) || project.eventName.toLowerCase().includes(query)))
})
const selectedProject = computed(() => catalog.value.find(project =>
  project.eventId === linkedEvent && project.sportItemId === linkedProject))
const personalByProject = computed(() => new Map(personal.value.map(row => [row.sportItemId, row])))
const ownResult = computed(() => selectedProject.value && personalByProject.value.get(selectedProject.value.sportItemId))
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
  if (linkedProject) return '该项目成绩未发布'
  if (eventId.value && !events.value.some(event => event.id === eventId.value)) return '该赛事成绩未发布'
  return keyword.value.trim() ? '没有匹配的已发布榜单' : '暂无已发布成绩'
})

watch([keyword, eventId], () => { shown.value = pageSize })
onMounted(refreshCatalog)

async function refreshCatalog() {
  if (loadingCatalog.value) return
  loadingCatalog.value = true
  loadFailed.value = false
  try {
    const [catalogResponse, personalResponse] = await Promise.allSettled([
      get<PublishedProject[]>('/results/published/projects'),
      get<PersonalPlacement[]>('/results/my')
    ])
    personal.value = personalResponse.status === 'fulfilled' ? personalResponse.value.data : []
    if (catalogResponse.status === 'rejected') {
      loadFailed.value = true
      return
    }
    catalog.value = catalogResponse.value.data
    if (linkedProject) await loadResults(current.value)
  } finally {
    loadingCatalog.value = false
  }
}

async function loadResults(page: number) {
  if (!selectedProject.value) {
    rows.value = []
    total.value = 0
    return
  }
  const request = ++resultRequest
  loadingRows.value = true
  loadFailed.value = false
  try {
    const response = await get<{ records: LeaderboardRow[]; total: number; current: number }>('/results/published', {
      eventId: linkedEvent, sportItemId: linkedProject, current: page, size: pageSize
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

function projectLink(project: PublishedProject) {
  return shortcut({ name: 'StudentResults', query: {
    tab: 'published', eventId: project.eventId, sportItemId: project.sportItemId,
    q: keyword.value.trim() || undefined, fromEventId: eventId.value
  } })
}

function openProject(project: PublishedProject) {
  void router.push(projectLink(project))
}

function rememberPublishedView() {
  if (linkedProject) {
    remember('publishedBoardView', { current: current.value })
  } else {
    remember('publishedOverview', { keyword: keyword.value, eventId: eventId.value ?? null, shown: shown.value })
  }
}

onBeforeRouteLeave(rememberPublishedView)
onBeforeRouteUpdate(rememberPublishedView)

function backToOverview() {
  void router.replace({ name: 'StudentResults', query: {
    tab: 'published', q: keyword.value.trim() || undefined, eventId: route.query.fromEventId
  } })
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
  return score == null ? '—' : [score, unit].filter(value => value != null && value !== '').join(' ')
}

function personalResultValue(row: PersonalPlacement) {
  const statusLabels: Record<string, string> = { DNS: '未出赛', DNF: '未完成', DSQ: '取消资格' }
  return statusLabels[row.resultStatus] || displayScore(row.score, row.unit)
}

function personalSummary(row: PersonalPlacement) {
  return '我的成绩 ' + personalResultValue(row) + (row.ranking == null ? '' : ' · 第 ' + row.ranking + ' 名')
}
</script>

<style lang="scss" scoped>
.event-filter,
.project-search {
  width: min(270px, 65vw);
}

.board-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px 16px;
  padding-bottom: 16px;
  margin-bottom: 18px;
  border-bottom: 1px solid #edf1f2;
}

.board-header-main,
.board-header-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 14px;
  min-width: 0;
}

.board-back-btn {
  border-color: #d6e4e0;
  color: #3a565e;
  background: #f8fbfa;
  &:hover {
    border-color: #168578;
    color: #168578;
    background: #eef7f5;
  }
}

.board-title-group {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
  h2 {
    margin: 0;
    font-size: 20px;
    font-weight: 650;
    color: #243b48;
  }
}

.board-fallback-title {
  margin: 0;
  font-size: 20px;
  font-weight: 650;
  color: #243b48;
}

.board-event-pill {
  padding: 4px 10px;
  border-radius: 99px;
  font-size: 12px;
  font-weight: 500;
  color: #167b70;
  background: #eaf4f2;
  border: 1px solid #cfe4df;
}

.board-count-pill,
.board-date-pill {
  padding: 4px 10px;
  border-radius: 99px;
  font-size: 12px;
  color: #637780;
  background: #f4f7f7;
  border: 1px solid #e5ecec;
  font-variant-numeric: tabular-nums;
}

.personal-result-banner {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 14px;
  padding: 13px 16px;
  margin-bottom: 18px;
  border-radius: 10px;
  border: 1px solid #bfe0d9;
  background: linear-gradient(90deg, #eaf5f2 0%, #f5faf9 100%);
}

.personal-badge {
  padding: 3px 9px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  color: #fff;
  background: #168578;
}

.personal-score-value {
  font-size: 18px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: #105f56;
}

.personal-rank-pill {
  margin-left: auto;
  padding: 3px 10px;
  border-radius: 99px;
  font-size: 12px;
  font-weight: 600;
  color: #167b70;
  background: #fff;
  border: 1px solid #cbe4de;
}

.podium-section {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  align-items: end;
  gap: 14px;
  margin-bottom: 20px;
}

.podium-card {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px 18px;
  border-radius: 12px;
  border: 1px solid #e5ecec;
  background: #fbfdfd;
  min-width: 0;
  transition: transform 0.18s ease, box-shadow 0.18s ease;

  &.is-champion {
    padding-top: 22px;
    padding-bottom: 20px;
    border-color: #e6d2a2;
    background: linear-gradient(180deg, #fdf8ec 0%, #fffdf8 100%);
    box-shadow: 0 8px 24px rgb(183 128 44 / 10%);
  }

  &.rank-2 {
    border-color: #d7e0e6;
    background: linear-gradient(180deg, #f5f8fa 0%, #ffffff 100%);
  }

  &.rank-3 {
    border-color: #ead5c5;
    background: linear-gradient(180deg, #fbf4ee 0%, #ffffff 100%);
  }

  &.is-mine {
    box-shadow: 0 0 0 2px rgb(22 133 120 / 22%);
  }
}

.podium-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.podium-medal {
  display: inline-flex;
  align-items: center;
  padding: 3px 9px;
  border-radius: 99px;
  font-size: 12px;
  font-weight: 600;
}

.rank-1 .podium-medal {
  color: #926622;
  background: #f5e6c4;
}

.rank-2 .podium-medal {
  color: #546470;
  background: #e5ebf0;
}

.rank-3 .podium-medal {
  color: #8f5230;
  background: #f2dfd0;
}

.podium-name {
  font-size: 15px;
  font-weight: 600;
  color: #243b48;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.podium-score {
  display: flex;
  align-items: baseline;
  gap: 4px;
  font-variant-numeric: tabular-nums;
  color: #243b48;
  strong {
    font-size: 24px;
    font-weight: 700;
    line-height: 1.1;
  }
  span {
    font-size: 13px;
    color: #7c8c95;
  }
}

.rank-1 .podium-score strong {
  font-size: 27px;
  color: #926622;
}

.leaderboard-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px 16px;
  margin: 4px 0 14px;
  h2 {
    font-size: 18px;
    font-weight: 650;
    color: #243b48;
    margin: 0;
  }
}

.project-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(290px, 100%), 1fr));
  gap: 16px;
}

.project-card {
  display: flex;
  flex-direction: column;
  padding: 18px;
  border: 1px solid #e3ebeb;
  border-radius: 12px;
  background: linear-gradient(180deg, #ffffff 0%, #fbfdfd 100%);
  min-width: 0;
  cursor: pointer;
  transition: transform 0.18s ease, border-color 0.18s ease, box-shadow 0.18s ease;

  &:hover,
  &:focus-visible {
    transform: translateY(-2px);
    border-color: #9bc9be;
    box-shadow: 0 8px 22px rgb(22 133 120 / 8%);
    outline: none;
  }

  &.has-personal {
    border-color: #c5e2da;
  }
}

.project-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 8px;
}

.project-event-tag {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 6px;
  font-size: 12px;
  color: #536e76;
  background: #f0f5f5;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 72%;
}

.project-date {
  font-size: 12px;
  color: #8b9ba3;
  flex: none;
}

.project-name {
  font-size: 17px;
  font-weight: 650;
  color: #243b48;
  margin-bottom: 14px;
}

.project-metrics {
  display: flex;
  align-items: center;
  gap: 14px 28px;
  padding: 12px 0;
  border-block: 1px solid #edf2f2;
}

.metric-block {
  min-width: 0;
}

.metric-label {
  font-size: 12px;
  color: #7c8c95;
}

.metric-value {
  display: block;
  margin-top: 4px;
  font-size: 16px;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
  color: #243b48;
  &.is-best {
    color: #168578;
  }
}

.project-personal-chip {
  margin-top: 12px;
  padding: 6px 10px;
  border-radius: 7px;
  font-size: 12px;
  font-weight: 600;
  color: #167b70;
  background: #eaf4f2;
}

.project-card-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: auto;
  padding-top: 12px;
}

.publish-time {
  font-size: 12px;
  color: #8b9ba3;
  font-variant-numeric: tabular-nums;
}

.view-board {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  font-weight: 600;
  color: #168578;
}

.load-more {
  text-align: center;
  margin-top: 18px;
}

@media (max-width: 680px) {
  .podium-section {
    grid-template-columns: 1fr;
  }
  .podium-card.rank-1 { order: 1; }
  .podium-card.rank-2 { order: 2; }
  .podium-card.rank-3 { order: 3; }
}
</style>
