<template>
  <div class="analytics-page">
    <section class="welcome-panel">
      <div class="welcome-copy">
        <span class="welcome-kicker"><span></span> 校园体育 · 赛事工作台</span>
        <h1>欢迎回来，{{ userStore.userInfo?.realName || userStore.userInfo?.username }}</h1>
        <p>{{ userStore.isStudent ? '发现热爱的赛事，记录每一次突破。' : '让赛事有序开展，让每一份热爱都有回响。' }}</p>
        <div class="welcome-meta">
          <el-icon><Calendar /></el-icon>{{ today }}<span class="meta-divider"></span>{{ workspaceLabel }}
        </div>
      </div>
      <AthleticsTrack class="welcome-track" />
    </section>

    <section v-if="userStore.isEventOrganizer" class="analytics-panel assigned-projects-panel"
      aria-labelledby="dashboard-organizer-todos">
      <header class="analytics-panel-header">
        <h2 id="dashboard-organizer-todos">办赛待办事项</h2>
        <span class="analytics-panel-note">一键直达待处理赛务</span>
      </header>
      <el-alert v-if="todosFailed" class="todos-failed-alert" title="部分待办数量加载失败，请刷新页面重试"
        type="warning" :closable="false" show-icon />
      <div class="assigned-project-grid">
        <RouterLink class="todo-card" :to="{ name: 'Events', query: { status: '1' } }">
          <div class="todo-card-top">
            <strong>待发布草稿赛事</strong>
            <el-tag size="small" :type="draftEventCount > 0 ? 'warning' : 'info'">{{ draftEventCount }} 场</el-tag>
          </div>
          <span class="todo-card-desc">补充运动项目、指派负责人并发布报名</span>
        </RouterLink>
        <RouterLink class="todo-card" :to="{ name: 'Events', query: { stage: 'PENDING_SCHEDULE' } }">
          <div class="todo-card-top">
            <strong>待排程发布赛事</strong>
            <el-tag size="small" :type="pendingScheduleCount > 0 ? 'warning' : 'info'">{{ pendingScheduleCount }} 场</el-tag>
          </div>
          <span class="todo-card-desc">报名已截止，需审定名单、排赛程并发布开赛</span>
        </RouterLink>
        <RouterLink class="todo-card" :to="{ name: 'Registrations', query: { status: 'PENDING' } }">
          <div class="todo-card-top">
            <strong>待审核报名</strong>
            <el-tag size="small" :type="(stats?.pendingRegistrations ?? 0) > 0 ? 'warning' : 'info'">
              {{ stats?.pendingRegistrations ?? 0 }} 条
            </el-tag>
          </div>
          <span class="todo-card-desc">集中处理校园公开赛待审报名记录</span>
        </RouterLink>
        <RouterLink class="todo-card" :to="{ name: 'Schedules' }">
          <div class="todo-card-top">
            <strong>全校赛程总览</strong>
            <el-tag size="small" type="primary">{{ stats?.ongoingEvents ?? 0 }} 场进行中</el-tag>
          </div>
          <span class="todo-card-desc">按日历查看跨赛事全部场次与场地分布</span>
        </RouterLink>
        <RouterLink class="todo-card" :to="{ name: 'SchoolRecordManagement' }">
          <div class="todo-card-top">
            <strong>待核定校纪录</strong>
            <el-tag size="small" :type="pendingRecordCount > 0 ? 'warning' : 'info'">{{ pendingRecordCount }} 条</el-tag>
          </div>
          <span class="todo-card-desc">核验项目负责人提报的新校纪录申请</span>
        </RouterLink>
      </div>
    </section>

    <section v-if="userStore.isCollegeResponsible" class="analytics-panel assigned-projects-panel"
      aria-labelledby="dashboard-college-review">
      <header class="analytics-panel-header">
        <h2 id="dashboard-college-review">本院报名审核提醒</h2>
        <span class="analytics-panel-note">{{ userStore.userInfo?.college || '所属学院' }}</span>
      </header>
      <div class="college-reminder-bar">
        <div class="college-reminder-text">
          当前待审核本院报名 <strong>{{ stats?.pendingRegistrations ?? 0 }}</strong> 条
        </div>
        <div class="assigned-project-actions" style="border-top: 0; padding-top: 0;">
          <RouterLink class="assigned-action-link" :to="{ name: 'Registrations', query: { view: 'college', status: 'PENDING' } }">
            去审核本院报名
          </RouterLink>
          <RouterLink class="assigned-action-link is-secondary" :to="{ name: 'Registrations', query: { view: 'college' } }">
            查看全部本院名单
          </RouterLink>
        </div>
      </div>
    </section>

    <section v-if="userStore.isProjectResponsible && userStore.assignedProjects.length" class="analytics-panel assigned-projects-panel"
      aria-labelledby="dashboard-assigned-projects">
      <header class="analytics-panel-header">
        <h2 id="dashboard-assigned-projects">我负责的运动项目</h2>
        <span class="analytics-panel-note">{{ assignedSummaryText }}</span>
      </header>
      <div class="assigned-project-grid">
        <article v-for="project in userStore.assignedProjects" :key="project.id" class="assigned-project-card">
          <div class="assigned-project-head">
            <div>
              <strong>{{ project.name }}</strong>
              <div class="assigned-project-event">{{ project.eventName }}</div>
            </div>
            <el-tag size="small" :type="assignedProjectProgress(project).type">
              {{ assignedProjectProgress(project).label }}
            </el-tag>
          </div>
          <div class="assigned-project-meta">
            <span>{{ project.participationMode === 'TEAM' ? '团队项目' : '个人项目' }}</span>
            <span>{{ scoreModeLabel(project.scoreType, project.scoreUnit) }}</span>
          </div>
          <div class="assigned-project-actions">
            <RouterLink class="assigned-action-link"
              :to="{ name: 'Results', query: { tab: 'manage', eventId: String(project.eventId), sportItemId: String(project.id) } }">
              录入与发布成绩
            </RouterLink>
            <RouterLink v-if="project.participationScope === 'OPEN'" class="assigned-action-link is-secondary"
              :to="{ name: 'Registrations', query: { view: 'project', eventId: String(project.eventId), sportItemId: String(project.id) } }">
              查看项目报名
            </RouterLink>
            <RouterLink class="assigned-action-link is-secondary"
              :to="{ name: 'Schedules', query: { eventId: String(project.eventId), sportItemId: String(project.id) } }">
              查看赛程
            </RouterLink>
          </div>
        </article>
      </div>
    </section>

    <div class="section-heading"><h2>赛事概览</h2><span>实时数据，一目了然</span></div>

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
      <header class="analytics-panel-header">
        <h2 id="dashboard-shortcuts">快捷入口</h2>
        <span class="analytics-panel-note">常用功能，快速直达</span>
      </header>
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
import { ArrowRight, Bell, Calendar, Clock, DataAnalysis, Document, Medal, Trophy, User, VideoPlay } from '@element-plus/icons-vue'
import AthleticsTrack from '@/components/AthleticsTrack.vue'
import AnalyticsDistribution from '@/components/analytics/AnalyticsDistribution.vue'
import AnalyticsMetrics from '@/components/analytics/AnalyticsMetrics.vue'
import AnalyticsRanking from '@/components/analytics/AnalyticsRanking.vue'
import { useUserStore } from '@/stores/user'
import { get } from '@/utils/request'
import { useStudentShortcuts } from '@/router/studentShortcuts'
import { assignedProjectProgress, scoreModeLabel } from '@/utils/projectStatus'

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
const draftEventCount = ref(0)
const pendingScheduleCount = ref(0)
const pendingRecordCount = ref(0)
const todosFailed = ref(false)
const ranking = ref<RegistrationRanking[]>([])
const rankingBusy = ref(!userStore.isStudent)
const rankingFailed = ref(false)
const statusRows = ref<{ name: string; value: number; color?: string }[]>([])
const statusBusy = ref(true)
const statusFailed = ref(false)
const today = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric', month: 'long', day: 'numeric', weekday: 'long', timeZone: 'Asia/Shanghai'
}).format(new Date())

const workspaceLabel = computed(() => {
  if (userStore.isSystemAdmin) return '系统管理工作空间'
  if (userStore.isEventOrganizer) return '赛事组织工作空间'
  if (userStore.isCoach) return '教师工作空间'
  return '我的运动空间'
})
const assignedSummaryText = computed(() => {
  const list = userStore.assignedProjects
  const pendingEntry = list.filter(p => p.eventStatus !== 2 && p.resultCount === 0).length
  const unpublished = list.filter(p => p.resultCount > 0 && p.publishedCount < p.resultCount).length
  return `共 ${list.length} 项 · 待录入 ${pendingEntry} 项 · 成绩未发布 ${unpublished} 项`
})

const statusColors: Record<number, string> = {
  1: '#8c9ba5',
  2: '#6b99bb',
  3: '#168578',
  4: '#8f85b7',
  5: '#cf7f7e'
}

const metrics = computed(() => {
  // 非学院负责人的教师没有报名审核职责，后端固定返回待审核 0；改展示其真正关心的负责项目数
  const reviewMetric = userStore.isCoach && !userStore.isCollegeResponsible
    ? { label: '负责项目', value: userStore.assignedProjectCount, unit: '项', tone: 'teal' as const, icon: Trophy }
    : {
        label: userStore.isCollegeResponsible ? '待审核本院报名' : '待审核报名',
        value: stats.value?.pendingRegistrations, unit: '条', tone: 'amber' as const, icon: Clock
      }
  return [
    { label: '赛事总数', value: stats.value?.totalEvents, unit: '场', tone: 'blue' as const, icon: Trophy },
    { label: '进行中赛事', value: stats.value?.ongoingEvents, unit: '场', tone: 'teal' as const, icon: VideoPlay },
    { label: userStore.isStudent ? '我的报名' : '报名总数', value: stats.value?.totalRegistrations, unit: '条', tone: 'violet' as const, icon: Document },
    reviewMetric
  ]
})

const shortcuts = computed(() => {
  const entries: { label: string; icon: typeof Trophy; to: RouteLocationRaw }[] = []
  if (userStore.isSystemAdmin) {
    return [
      { label: '赛事中心', icon: Trophy, to: { name: 'Events' } },
      { label: '报名中心', icon: Document, to: { name: 'Registrations', query: { view: 'public' } } },
      { label: '赛程中心', icon: Calendar, to: { name: 'Schedules' } },
      { label: '成绩中心', icon: Medal, to: { name: 'StudentResults', query: { tab: 'published' } } },
      { label: '资讯公告', icon: Bell, to: { name: 'News' } },
      { label: '数据分析', icon: DataAnalysis, to: { name: 'Statistics' } },
      { label: '用户管理', icon: User, to: { name: 'Users' } }
    ]
  }
  if (userStore.isEventOrganizer) {
    return [
      { label: '赛事中心', icon: Trophy, to: { name: 'Events' } },
      { label: '报名中心', icon: Document, to: { name: 'Registrations', query: { view: 'all' } } },
      { label: '赛程中心', icon: Calendar, to: { name: 'Schedules' } },
      { label: '成绩中心', icon: Medal, to: { name: 'Results' } },
      { label: '资讯公告', icon: Bell, to: { name: 'News' } },
      { label: '数据分析', icon: DataAnalysis, to: { name: 'Statistics' } }
    ]
  }
  if (userStore.isCoach) {
    return [
      { label: '赛事中心', icon: Trophy, to: { name: 'Events' } },
      { label: '报名中心', icon: Document, to: { name: 'Registrations' } },
      { label: '赛程中心', icon: Calendar, to: { name: 'Schedules' } },
      { label: '成绩中心', icon: Medal, to: { name: 'Results' } },
      { label: '资讯公告', icon: Bell, to: { name: 'News' } },
      { label: '数据分析', icon: DataAnalysis, to: { name: 'Statistics' } }
    ]
  }
  entries.push(
    { label: '赛事中心', icon: Trophy, to: shortcut({ name: 'Events' }) },
    { label: '我的报名', icon: Document, to: shortcut({ name: 'MyRegistrations' }) },
    { label: '赛程中心', icon: Calendar, to: shortcut({ name: 'Schedules' }) },
    { label: '我的成绩', icon: Medal, to: shortcut({ name: 'StudentResults', query: { tab: 'mine' } }) },
    { label: '资讯公告', icon: Bell, to: shortcut({ name: 'News' }) },
    { label: '数据分析', icon: DataAnalysis, to: shortcut({ name: 'Statistics' }) }
  )
  return entries
})

onMounted(() => {
  void loadStats()
  if (userStore.isEventOrganizer) void loadOrganizerTodos()
  if (!userStore.isStudent) void loadRanking()
  void loadStatus()
})

async function loadOrganizerTodos() {
  const [draftRes, pendingScheduleRes, recordRes] = await Promise.allSettled([
    get<{ total: number }>('/events', { status: 1, size: 1 }),
    get<{ total: number }>('/events', { stage: 'PENDING_SCHEDULE', size: 1 }),
    get<{ status: string }[]>('/school-records/manage')
  ])
  todosFailed.value = [draftRes, pendingScheduleRes, recordRes].some(res => res.status === 'rejected')
  if (draftRes.status === 'fulfilled') {
    draftEventCount.value = draftRes.value.data?.total ?? 0
  }
  if (pendingScheduleRes.status === 'fulfilled') {
    pendingScheduleCount.value = pendingScheduleRes.value.data?.total ?? 0
  }
  if (recordRes.status === 'fulfilled') {
    pendingRecordCount.value = (recordRes.value.data || []).filter(
      r => r.status === 'PENDING' || r.status === 'NEEDS_REVIEW'
    ).length
  }
}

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

<style lang="scss" scoped>
.welcome-panel {
  position: relative;
  display: flex;
  align-items: center;
  overflow: hidden;
  min-height: 206px;
  padding: 30px 34px;
  border: 1px solid #dce9e3;
  border-radius: 16px;
  background: linear-gradient(105deg, #e8f1e9, #f4f6ec);
}

.welcome-copy { position: relative; z-index: 1; }
.welcome-kicker { display: flex; align-items: center; gap: 8px; font-size: 11px; letter-spacing: 2px; color: #719084; span { width: 6px; height: 6px; border-radius: 50%; background: #3b937b; } }
.welcome-panel h1 { margin: 17px 0 10px; color: #233f38; font-size: 28px; font-weight: 650; letter-spacing: .5px; }
.welcome-panel p { margin: 0; color: #778b80; line-height: 1.8; font-size: 13px; }
.welcome-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 9px; margin-top: 24px; font-size: 11px; color: #6f887d; .meta-divider { width: 1px; height: 11px; background: #baccc0; margin: 0 3px; } }
.welcome-track { position: absolute; width: 350px; right: 22px; top: -17px; color: #4e9981; }
.assigned-projects-panel { margin-top: 18px; }
.todos-failed-alert { margin-bottom: 12px; }
.assigned-project-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 12px; }
.assigned-project-card {
  padding: 14px 16px; border: 1px solid #e1ece8; border-radius: 12px; background: #fbfdfc;
  display: flex; flex-direction: column; gap: 10px;
}
.assigned-project-head {
  display: flex; justify-content: space-between; align-items: flex-start; gap: 10px;
  strong { font-size: 15px; color: #223b45; }
}
.assigned-project-event { font-size: 12px; color: #718890; margin-top: 2px; }
.assigned-project-meta { display: flex; flex-wrap: wrap; gap: 8px 14px; font-size: 12px; color: #617a82; }
.assigned-project-actions { display: flex; gap: 14px; padding-top: 6px; border-top: 1px dashed #e2ece8; font-size: 13px; }
.assigned-action-link {
  color: #168578; font-weight: 500; text-decoration: none;
  &:hover { text-decoration: underline; }
  &.is-secondary { color: #5b727a; font-weight: 400; }
}
.todo-card {
  padding: 14px 16px; border: 1px solid #e1ece8; border-radius: 12px; background: #fbfdfc;
  display: flex; flex-direction: column; gap: 8px; text-decoration: none; color: inherit;
  transition: border-color .16s, background-color .16s;
  &:hover { border-color: #79bfa7; background: #f2f9f7; }
}
.todo-card-top {
  display: flex; align-items: center; justify-content: space-between; gap: 8px;
  strong { font-size: 15px; color: #223b45; }
}
.todo-card-desc { font-size: 12px; color: #6d838b; line-height: 1.5; }
.college-reminder-bar {
  display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 12px;
  padding: 12px 16px; border: 1px solid #e1ece8; border-radius: 12px; background: #fbfdfc;
}
.college-reminder-text {
  font-size: 14px; color: #243b48;
  strong { color: #168578; font-size: 18px; margin: 0 4px; }
}
.section-heading { display: flex; align-items: center; gap: 14px; margin-top: 4px; h2 { font-size: 16px; font-weight: 600; margin: 0; color: var(--app-ink, #243b48); } span { color: #8d9ca2; font-size: 11px; } }

.analytics-dashboard-viewer {
  grid-template-columns: minmax(0, 1fr);
}

.analytics-dashboard-viewer .analytics-distribution {
  max-width: 620px;
  margin-inline: auto;
}

@media (max-width: 1100px) {
  .welcome-track { right: -60px; opacity: .6; }
}

@media (max-width: 760px) {
  .welcome-panel { padding: 25px 22px; min-height: 220px; }
  .welcome-panel h1 { font-size: 23px; }
  .welcome-track { right: -170px; opacity: .25; }
  .welcome-meta { max-width: 250px; line-height: 1.7; }
  .section-heading { gap: 10px; }
}
</style>
