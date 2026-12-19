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
          <span class="todo-card-desc">报名已截止，待审定名单、编排赛程并开赛</span>
        </RouterLink>
        <RouterLink class="todo-card" :to="{ name: 'Registrations', query: { status: 'PENDING' } }">
          <div class="todo-card-top">
            <strong>待审核报名</strong>
            <el-tag size="small" :type="(stats?.pendingRegistrations ?? 0) > 0 ? 'warning' : 'info'">
              {{ stats?.pendingRegistrations ?? 0 }} 条
            </el-tag>
          </div>
          <span class="todo-card-desc">审核校园公开赛报名</span>
        </RouterLink>
        <RouterLink class="todo-card" :to="{ name: 'Schedules' }">
          <div class="todo-card-top">
            <strong>全校赛程总览</strong>
            <el-tag size="small" type="primary">{{ stats?.ongoingEvents ?? 0 }} 场进行中</el-tag>
          </div>
          <span class="todo-card-desc">查看全部赛事场次与场地安排</span>
        </RouterLink>
        <RouterLink class="todo-card" :to="{ name: 'SchoolRecordManagement' }">
          <div class="todo-card-top">
            <strong>待核定校纪录</strong>
            <el-tag size="small" :type="pendingRecordCount > 0 ? 'warning' : 'info'">{{ pendingRecordCount }} 条</el-tag>
          </div>
          <span class="todo-card-desc">核验校纪录申报</span>
        </RouterLink>
      </div>
    </section>

    <section v-if="userStore.isCollegeResponsible" class="analytics-panel assigned-projects-panel"
      aria-labelledby="dashboard-college-review">
      <header class="analytics-panel-header">
        <h2 id="dashboard-college-review">本院报名审核</h2>
        <span class="analytics-panel-note">{{ userStore.userInfo?.college || '所属学院' }}</span>
      </header>
      <div class="college-reminder-bar">
        <div class="college-reminder-text">
          本院待审核报名 <strong>{{ stats?.pendingRegistrations ?? 0 }}</strong> 条
        </div>
        <div class="assigned-project-actions" style="border-top: 0; padding-top: 0;">
          <RouterLink class="assigned-action-link" :to="{ name: 'Registrations', query: { view: 'college', status: 'PENDING' } }">
            审核报名
          </RouterLink>
          <RouterLink class="assigned-action-link is-secondary" :to="{ name: 'Registrations', query: { view: 'college' } }">
            查看本院名单
          </RouterLink>
        </div>
      </div>
    </section>

    <section v-if="userStore.isProjectResponsible && userStore.assignedProjects.length" class="analytics-panel assigned-projects-panel"
      aria-labelledby="dashboard-assigned-projects">
      <header class="analytics-panel-header">
        <h2 id="dashboard-assigned-projects">负责项目</h2>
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
              成绩管理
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
import { eventStatusChartColors } from '@/views/event/registrationStatus'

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
  return `共 ${list.length} 项 · 待录入 ${pendingEntry} 项 · 待发布 ${unpublished} 项`
})

const metrics = computed(() => {
  // 非学院负责人的教师没有报名审核职责，后端固定返回待审核 0；改展示其真正关心的负责项目数
  const reviewMetric = userStore.isCoach && !userStore.isCollegeResponsible
    ? { label: '负责项目', value: userStore.assignedProjectCount, unit: '项', tone: 'primary' as const, icon: Trophy }
    : {
        label: userStore.isCollegeResponsible ? '本院待审核报名' : '待审核报名',
        value: stats.value?.pendingRegistrations, unit: '条', tone: 'warning' as const, icon: Clock
      }
  return [
    { label: '赛事总数', value: stats.value?.totalEvents, unit: '场', tone: 'neutral' as const, icon: Trophy },
    { label: '进行中赛事', value: stats.value?.ongoingEvents, unit: '场', tone: 'success' as const, icon: VideoPlay },
    { label: userStore.isStudent ? '我的报名' : '报名总数', value: stats.value?.totalRegistrations, unit: '条', tone: 'info' as const, icon: Document },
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
    statusRows.value = (data || []).map(row => ({ name: row.statusName, value: row.count, color: eventStatusChartColors[row.status] }))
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
  min-height: 184px;
  padding: 26px 32px;
  border: 1px solid #2b4655;
  border-radius: 16px;
  background: linear-gradient(115deg, #162b37 0%, #203e4c 55%, #2a4f5d 100%);
  box-shadow: 0 12px 30px rgb(20 33 38 / 16%);
}

.welcome-panel::before {
  position: absolute;
  inset: 0;
  pointer-events: none;
  content: '';
  background: radial-gradient(circle at 84% 10%, rgb(224 181 106 / 22%), transparent 33%), linear-gradient(115deg, transparent 0 54%, rgb(255 255 255 / 5%) 54% 54.4%, transparent 54.4% 62%, rgb(255 255 255 / 4%) 62% 62.3%, transparent 62.3%);
}

.welcome-panel::after {
  position: absolute;
  top: -190px;
  right: -190px;
  width: 470px;
  height: 470px;
  pointer-events: none;
  content: '';
  border: 1px solid rgb(255 255 255 / 10%);
  border-radius: 50%;
  box-shadow: 0 0 0 48px rgb(255 255 255 / 3%), 0 0 0 96px rgb(255 255 255 / 2%);
}

.welcome-copy { position: relative; z-index: 1; max-width: min(76%, 700px); }
.welcome-kicker { display: flex; align-items: center; gap: 8px; font-size: 12px; letter-spacing: 2px; color: #b8cbd4; span { width: 6px; height: 6px; border-radius: 50%; background: #e0b56a; box-shadow: 0 0 0 4px rgb(224 181 106 / 17%); } }
.welcome-panel h1 { margin: 14px 0 8px; color: #f3f7f9; font-size: 28px; font-weight: 600; letter-spacing: .2px; }
.welcome-panel p { margin: 0; color: #c2d2d8; line-height: 1.8; font-size: 14px; }
.welcome-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; width: fit-content; margin-top: 22px; padding: 6px 11px; border: 1px solid rgb(255 255 255 / 14%); border-radius: 999px; font-size: 12px; color: #cad9df; background: rgb(255 255 255 / 7%); .el-icon { color: #e0b56a; } .meta-divider { width: 1px; height: 11px; background: rgb(255 255 255 / 25%); margin: 0 3px; } }
.welcome-track { position: absolute; width: 360px; right: 16px; top: -16px; color: #b8cfd2; opacity: .56; }
.assigned-projects-panel { margin-top: 18px; }
.todos-failed-alert { margin-bottom: 12px; }
.assigned-project-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 208px), 1fr)); gap: 12px; }
.assigned-project-card {
  padding: 14px 16px; border: 1px solid #dde3e1; border-radius: 12px; background: #fbfdfc;
  display: flex; flex-direction: column; gap: 10px;
}
.assigned-project-head {
  display: flex; justify-content: space-between; align-items: flex-start; gap: 10px;
  strong { font-size: 15px; color: #1f2a30; }
}
.assigned-project-event { font-size: 12px; color: #566a73; margin-top: 2px; }
.assigned-project-meta { display: flex; flex-wrap: wrap; gap: 8px 14px; font-size: 12px; color: #4e6069; }
.assigned-project-actions { display: flex; gap: 14px; padding-top: 6px; border-top: 1px dashed #e9edec; font-size: 13px; }
.assigned-action-link {
  color: #0f766e; font-weight: 500; text-decoration: none;
  &:hover { text-decoration: underline; }
  &.is-secondary { color: #4e6069; font-weight: 400; }
}
.todo-card {
  padding: 14px 16px; border: 1px solid #dde3e1; border-radius: 12px; background: #fbfdfc;
  display: flex; flex-direction: column; gap: 8px; text-decoration: none; color: inherit;
  transition: border-color .16s, background-color .16s, box-shadow .16s, transform .16s;
  &:hover { border-color: #74aba1; background: #f1f7f5; box-shadow: 0 4px 12px rgb(24 49 45 / 6%); transform: translateY(-1px); }
}
.todo-card-top {
  display: flex; align-items: flex-start; flex-wrap: wrap; justify-content: space-between; gap: 6px 8px;
  strong { font-size: 15px; color: #1f2a30; }
}
.todo-card-desc { font-size: 12px; color: #5f7078; line-height: 1.5; }
.college-reminder-bar {
  display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 12px;
  padding: 12px 16px; border: 1px solid #dde3e1; border-radius: 12px; background: #fbfdfc;
}
.college-reminder-text {
  font-size: 14px; color: #1f2a30;
  strong { color: #0f766e; font-size: 18px; margin: 0 4px; }
}
.section-heading { display: flex; align-items: center; gap: 12px; margin-top: 4px; h2 { font-size: 17px; font-weight: 600; margin: 0; color: var(--app-ink, #1f2a30); } span { color: #5f7078; font-size: 12px; } }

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
  .welcome-panel { padding: 24px 22px; min-height: 206px; }
  .welcome-copy { max-width: 100%; }
  .welcome-panel h1 { font-size: 23px; }
  .welcome-track { right: -170px; opacity: .28; }
  .welcome-meta { max-width: 100%; line-height: 1.7; border-radius: 12px; }
  .section-heading { gap: 10px; }
}
</style>
