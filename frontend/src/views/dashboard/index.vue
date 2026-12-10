<template>
  <div class="analytics-page">
    <header class="analytics-hero">
      <div class="analytics-hero-title">
        <span class="analytics-hero-icon" aria-hidden="true"><el-icon :size="22"><DataLine /></el-icon></span>
        <h1>赛事总览</h1>
      </div>
      <time class="analytics-hero-date">
        <el-icon aria-hidden="true"><Calendar /></el-icon>{{ overviewDate }}
      </time>
    </header>

    <AnalyticsMetrics :metrics="metrics" :busy="!stats && !overviewFailed" />
    <el-alert v-if="overviewFailed" title="总览指标加载失败" type="warning" :closable="false" show-icon />

    <div class="analytics-grid analytics-grid-priority" :class="{ 'analytics-dashboard-viewer': userStore.isStudent }">
      <section v-if="!userStore.isStudent" class="analytics-panel" aria-labelledby="dashboard-ranking">
        <header class="analytics-panel-header">
          <h2 id="dashboard-ranking">赛事报名 Top 10</h2>
          <span class="analytics-panel-note">报名记录 · 条</span>
        </header>
        <AnalyticsRanking :rows="ranking" :busy="rankingBusy" :empty-text="rankingFailed ? '赛事报名榜加载失败' : undefined" />
      </section>

      <section class="analytics-panel" aria-labelledby="dashboard-status">
        <header class="analytics-panel-header"><h2 id="dashboard-status">赛事状态分布</h2></header>
        <AnalyticsDistribution :rows="statusRows" :busy="statusBusy" total-label="赛事"
          :empty-text="statusFailed ? '赛事状态加载失败' : '暂无赛事状态数据'" />
      </section>
    </div>

    <section class="analytics-panel quick-entry" aria-labelledby="dashboard-shortcuts">
      <header class="analytics-panel-header"><h2 id="dashboard-shortcuts">快捷入口</h2></header>
      <nav class="analytics-shortcuts" aria-label="快捷入口">
        <RouterLink v-for="entry in shortcuts" :key="entry.label" :to="entry.to" class="analytics-shortcut">
          <span class="analytics-shortcut-icon" aria-hidden="true">
            <el-icon :size="17"><component :is="entry.icon" /></el-icon>
          </span>
          <span>{{ entry.label }}</span>
          <el-icon class="analytics-shortcut-arrow" aria-hidden="true"><ArrowRight /></el-icon>
        </RouterLink>
      </nav>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import type { RouteLocationRaw } from 'vue-router'
import { ArrowRight, Bell, Calendar, Clock, DataAnalysis, DataLine, Document, Flag, Medal, Trophy, User, VideoPlay } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { get } from '@/utils/request'
import { useStudentShortcuts } from '@/router/studentShortcuts'
import AnalyticsDistribution from '@/components/analytics/AnalyticsDistribution.vue'
import AnalyticsMetrics from '@/components/analytics/AnalyticsMetrics.vue'
import AnalyticsRanking from '@/components/analytics/AnalyticsRanking.vue'

type DashboardStats = {
  totalEvents: number
  ongoingEvents: number
  totalRegistrations: number
  pendingRegistrations: number
}
type RegistrationRanking = { eventId: number; eventName: string; count: number }
type EventStatus = { status: number; statusName: string; count: number }

const userStore = useUserStore()
const { shortcut } = useStudentShortcuts()
const stats = ref<DashboardStats>()
const overviewFailed = ref(false)
const ranking = ref<RegistrationRanking[]>([])
const rankingBusy = ref(!userStore.isStudent)
const rankingFailed = ref(false)
const statusRows = ref<{ name: string; value: number; color?: string }[]>([])
const statusBusy = ref(true)
const statusFailed = ref(false)
const overviewDate = new Intl.DateTimeFormat('zh-CN', {
  month: 'long', day: 'numeric', weekday: 'long', timeZone: 'Asia/Shanghai'
}).format(new Date())

const statusColors: Record<number, string> = {
  1: '#768aa4',
  2: '#3b68d8',
  3: '#13a08f',
  4: '#8462d2',
  5: '#df657e'
}

const metrics = computed(() => [
  { label: '赛事总数', value: stats.value?.totalEvents, unit: '场', tone: 'blue' as const, icon: Trophy },
  { label: '进行中赛事', value: stats.value?.ongoingEvents, unit: '场', tone: 'teal' as const, icon: VideoPlay },
  { label: userStore.isStudent ? '我的报名' : '报名总数', value: stats.value?.totalRegistrations, unit: '条', tone: 'violet' as const, icon: Document },
  { label: '待审核报名', value: stats.value?.pendingRegistrations, unit: '条', tone: 'amber' as const, icon: Clock }
])

const shortcuts = computed(() => {
  const entries: { label: string; icon: typeof Trophy; to: RouteLocationRaw }[] = []
  if (userStore.isSystemAdmin) {
    entries.push(
      { label: '用户与学院管理', icon: User, to: { name: 'Users' } },
      { label: '系统公告', icon: Bell, to: { name: 'News' } },
      { label: '赛事总览', icon: Trophy, to: { name: 'Events' } },
      { label: '统计分析', icon: DataAnalysis, to: '/statistics' }
    )
    return entries
  }
  if (userStore.isEventOrganizer) {
    entries.push(
      { label: '赛事管理', icon: Trophy, to: { name: 'Events' } },
      { label: '报名管理', icon: Document, to: { name: 'Registrations' } },
      { label: '对阵进度', icon: Flag, to: { name: 'Matches' } },
      { label: '成绩公示', icon: Medal, to: { name: 'Results' } },
      { label: '统计分析', icon: DataAnalysis, to: '/statistics' }
    )
    return entries
  }
  if (userStore.isCoach) {
    entries.push({ label: '赛事查看', icon: Trophy, to: { name: 'Events' } })
    if (userStore.isCollegeResponsible) {
      entries.push({ label: '本院报名审核', icon: Document, to: { name: 'Registrations' } })
    }
    entries.push({ label: userStore.isProjectResponsible ? '赛程安排' : '赛程查看', icon: Calendar, to: { name: 'Schedules' } })
    if (userStore.isProjectResponsible) {
      entries.push({ label: '对阵管理', icon: Flag, to: { name: 'Matches' } })
    }
    entries.push(
      { label: '成绩管理', icon: Medal, to: { name: 'Results' } },
      { label: '统计分析', icon: DataAnalysis, to: '/statistics' }
    )
    return entries
  }
  entries.push(
    { label: '赛事浏览', icon: Trophy, to: shortcut({ name: 'Events' }) },
    { label: '我的报名', icon: Document, to: shortcut({ name: 'MyRegistrations' }) },
    { label: '赛程查看', icon: Calendar, to: shortcut({ name: 'Schedules' }) },
    { label: '成绩查询', icon: Medal, to: shortcut({ name: 'StudentResults' }) }
  )
  return entries
})

onMounted(() => {
  void loadStats()
  if (!userStore.isStudent) void loadRanking()
  void loadStatus()
})

async function loadStats() {
  try {
    stats.value = (await get<DashboardStats>('/statistics/dashboard')).data
  } catch {
    overviewFailed.value = true
  }
}

async function loadRanking() {
  try {
    ranking.value = (await get<RegistrationRanking[]>('/statistics/registration-top')).data || []
  } catch {
    rankingFailed.value = true
  } finally {
    rankingBusy.value = false
  }
}

async function loadStatus() {
  try {
    const { data } = await get<EventStatus[]>('/statistics/event-status')
    statusRows.value = (data || []).map(row => ({ name: row.statusName, value: row.count, color: statusColors[row.status] }))
  } catch {
    statusFailed.value = true
  } finally {
    statusBusy.value = false
  }
}
</script>

<style scoped>
.analytics-dashboard-viewer {
  grid-template-columns: minmax(0, 1fr);
}

.analytics-dashboard-viewer .analytics-distribution {
  max-width: 620px;
  margin-inline: auto;
}
</style>
