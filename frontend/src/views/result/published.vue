<template>
  <section v-loading="loadingCatalog" aria-label="公示成绩">
    <div v-if="linkedProject" class="board-toolbar">
      <el-button v-if="scheduleOrigin && !returnLabel" @click="router.back()">{{ scheduleOrigin }}</el-button>
      <el-button v-if="returnLabel !== '返回公示成绩'" @click="backToOverview">返回公示概览</el-button>
      <el-button :loading="loadingCatalog" @click="refreshCatalog">刷新</el-button>
    </div>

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
          <el-button :loading="loadingCatalog" @click="refreshCatalog">刷新</el-button>
        </el-form-item>
      </el-form>

      <div v-if="matchingProjects.length" class="leaderboard-heading">
        <h2>{{ keyword.trim() || eventId ? '匹配榜单' : '近期公示' }}</h2>
        <span>{{ matchingProjects.length }} 个项目</span>
      </div>
      <div class="project-grid">
        <article v-for="project in matchingProjects.slice(0, shown)" :key="project.sportItemId" class="project-card">
          <div class="project-event">{{ project.eventName }}</div>
          <RouterLink class="project-name" :to="projectLink(project)">{{ project.sportItemName }}</RouterLink>
          <div class="project-metrics">
            <div>
              <div class="metric-label">榜首成绩</div>
              <strong>{{ displayScore(project.bestScore, project.bestUnit) }}</strong>
            </div>
            <div>
              <div class="metric-label">已公示</div>
              <strong>{{ project.publishedCount }} 条</strong>
            </div>
          </div>
          <div class="project-card-footer">
            <span v-if="personalByProject.has(project.sportItemId)" class="personal-label">
              {{ personalSummary(personalByProject.get(project.sportItemId)!) }}
            </span>
            <span v-else-if="project.publishedAt">{{ project.publishedAt.slice(0, 10) }} 公示</span>
            <RouterLink class="view-board" :to="projectLink(project)">查看完整榜单</RouterLink>
          </div>
        </article>
      </div>
      <el-empty v-if="!loadingCatalog && !matchingProjects.length" :description="emptyText" />
      <div v-if="matchingProjects.length > shown" class="load-more">
        <el-button @click="shown += pageSize">查看更多榜单</el-button>
      </div>
    </template>

    <template v-if="linkedProject">
      <div v-if="selectedProject" class="leaderboard-heading">
        <h2>{{ selectedProject.eventName }} · {{ selectedProject.sportItemName }}成绩榜</h2>
        <span v-if="!loadingRows && !loadFailed">已公示 {{ total }} 条</span>
      </div>
      <div v-if="ownResult" class="personal-result"><strong>{{ personalSummary(ownResult) }}</strong></div>
      <LeaderboardTable v-if="selectedProject || loadingCatalog" :rows="rows" :loading="loadingRows" :empty-text="emptyText" />
      <el-empty v-else :description="emptyText" />
      <el-pagination v-if="total > pageSize" class="mt-20" :current-page="current" :page-size="pageSize"
        :total="total" layout="total, prev, pager, next" @current-change="loadResults" />
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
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
const { shortcut, returnLabel, remember, restore } = useStudentShortcuts()
const previousPath = router.options.history.state.back
const previousPage = typeof previousPath === 'string' ? router.resolve(previousPath).name : undefined
const scheduleOrigin = previousPage === 'Schedules' ? '返回赛程' : previousPage === 'EventDetail' ? '返回赛事' : ''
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
const emptyText = computed(() => {
  if (loadFailed.value) return '加载失败，请刷新后重试'
  if (linkedProject) return '该项目暂无已公示成绩'
  if (eventId.value && !events.value.some(event => event.id === eventId.value)) return '该赛事暂无已公示成绩'
  return keyword.value.trim() ? '没有匹配的公示榜单' : '暂无公示榜单'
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

function displayScore(score: number | null, unit?: string) {
  return score == null ? '—' : [score, unit].filter(value => value != null && value !== '').join(' ')
}

function personalSummary(row: PersonalPlacement) {
  const statusLabels: Record<string, string> = { DNS: '未出赛', DNF: '未完成', DSQ: '取消资格' }
  const value = statusLabels[row.resultStatus] || displayScore(row.score, row.unit)
  return '我的成绩 ' + value + (row.ranking == null ? '' : ' · 第 ' + row.ranking + ' 名')
}
</script>

<style scoped>
.event-filter,
.project-search {
  width: min(270px, 65vw);
}

.board-toolbar,
.leaderboard-heading,
.project-card-footer,
.project-metrics {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 16px;
}

.board-toolbar {
  margin-bottom: 14px;
}

.leaderboard-heading {
  justify-content: space-between;
  margin: 4px 0 14px;
}

.leaderboard-heading h2 {
  font-size: 18px;
  margin: 0;
}

.leaderboard-heading span,
.project-event,
.metric-label,
.project-card-footer {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.project-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(290px, 100%), 1fr));
  gap: 14px;
}

.project-card {
  padding: 16px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  min-width: 0;
}

.project-name {
  display: inline-block;
  font-size: 17px;
  font-weight: 600;
  margin: 4px 0 12px;
}

.project-name,
.view-board,
.personal-label {
  color: var(--el-color-primary);
}

.project-metrics {
  padding: 10px 0;
  gap: 14px 28px;
  border-block: 1px solid var(--el-border-color-lighter);
}

.project-metrics strong {
  display: block;
  margin-top: 3px;
}

.project-card-footer {
  margin-top: 10px;
}

.view-board {
  margin-left: auto;
}

.personal-result {
  padding: 12px 14px;
  margin-bottom: 14px;
  color: var(--el-color-primary-dark-2);
  background: var(--el-color-primary-light-9);
  border-radius: 6px;
}

.load-more {
  text-align: center;
  margin-top: 16px;
}
</style>
