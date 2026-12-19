<template>
  <div class="page-container catalog-page event-page" :class="{ 'management-page': !userStore.isStudent }">
    <header class="catalog-heading">
      <div class="catalog-heading-main">
        <span class="catalog-heading-icon" aria-hidden="true"><el-icon><Trophy /></el-icon></span>
        <div>
          <h1>{{ eventPageTitle }}</h1>
          <p v-if="teacherHeadingNote">{{ teacherHeadingNote }}</p>
        </div>
      </div>
      <el-button v-if="userStore.isEventOrganizer" type="primary" :icon="Plus" @click="handleAdd">新增赛事</el-button>
    </header>

    <section v-if="userStore.isStudent && (popularLoading || popularFailed || popularProjects.length)"
      class="popular-section" aria-labelledby="popular-projects-title" v-loading="popularLoading">
      <div class="popular-heading">
        <div class="popular-heading-main">
          <h2 id="popular-projects-title" class="section-title">近期热门项目</h2>
          <span class="popular-kicker">报名热度榜</span>
        </div>
        <span class="popular-note">按报名人数排序</span>
      </div>
      <div v-if="popularProjects.length" class="popular-board" :class="`is-count-${popularProjects.length}`">
        <RouterLink v-for="(project, index) in popularProjects" :key="project.sportItemId" class="popular-rank-row"
          :class="{ 'is-top': index === 0 }" :aria-label="`第${index + 1}名 ${project.name}，${project.eventName}，${project.currentParticipants}${project.participationMode === 'TEAM' ? '队' : '人'}已报名`"
          :to="eventDetailLink(project.eventId, project.sportItemId, '')">
          <span class="popular-rank-no" aria-hidden="true">{{ String(index + 1).padStart(2, '0') }}</span>
          <span class="popular-project-icon" aria-hidden="true"><SportGlyph :name="project.name" :size="20" /></span>
          <div class="popular-row-main">
            <strong>{{ project.name }}</strong>
            <span>{{ project.eventName }}</span>
          </div>
          <div class="popular-heat">
            <span class="popular-heat-count"><strong>{{ project.currentParticipants }}</strong>{{ project.participationMode === 'TEAM' ? ' 支队伍' : ' 人' }}已报名</span>
            <span class="popular-heat-track"><i :style="{ width: popularHeatWidth(project.currentParticipants) }" /></span>
          </div>
          <div class="popular-deadline">
            <span :class="{ 'is-urgent': (popularDaysLeft(project.regEndDate) ?? 99) <= 3 }">{{ popularDeadlineLabel(project.regEndDate) }}</span>
            <small>{{ project.regEndDate?.slice(5) }} 截止</small>
          </div>
          <span class="popular-rank-arrow" aria-hidden="true">→</span>
        </RouterLink>
      </div>
      <p v-else-if="!popularLoading" class="event-empty" role="status">
        {{ popularFailed ? '热门项目加载失败' : '暂无开放报名且有剩余名额的项目' }}
        <el-button v-if="popularFailed" type="primary" link @click="loadPopularProjects">重试</el-button>
      </p>
    </section>
    <section class="event-directory" aria-label="赛事列表">
      <!-- 搜索表单 -->
      <el-form label-position="top" class="catalog-toolbar event-filters" @submit.prevent="search">
        <el-form-item label="项目名称">
          <el-input v-model="queryParams.itemName" maxlength="100"
            :placeholder="userStore.isStudent ? '如羽毛球、接力' : '请输入项目关键词'" clearable />
        </el-form-item>
        <el-form-item label="赛事名称">
          <el-input v-model="queryParams.name" placeholder="请输入赛事名称" clearable />
        </el-form-item>
        <el-form-item label="赛事类型">
          <el-select v-model="queryParams.type" class="event-filter-select" placeholder="请选择" clearable>
            <el-option label="田径" value="TRACK_FIELD" />
            <el-option label="球类" value="BALL" />
            <el-option label="游泳" value="SWIMMING" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="userStore.isStudent" label="状态">
          <el-select v-model="queryParams.status" class="event-filter-select" placeholder="请选择" clearable>
            <el-option label="报名阶段" :value="2" />
            <el-option label="进行中" :value="3" />
            <el-option label="已结束" :value="4" />
          </el-select>
        </el-form-item>
        <el-form-item label="开赛日期" class="event-date-filter">
          <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD"
            start-placeholder="起始日期" end-placeholder="截止日期" />
        </el-form-item>
        <el-form-item v-if="userStore.isStudent" class="event-filter-checkbox">
          <el-checkbox v-model="queryParams.openForRegistration">仅显示有可报名项目的赛事</el-checkbox>
        </el-form-item>
        <div class="event-filter-actions">
          <el-button type="primary" native-type="submit" :icon="Search" :loading="loading">查询</el-button>
          <el-button :icon="RefreshLeft" @click="resetQuery">重置</el-button>
        </div>
      </el-form>

      <div class="catalog-results">
        <div v-if="!userStore.isStudent" class="catalog-tabs" role="group" aria-label="按赛事状态筛选">
          <button v-for="filter in eventStatusFilters" :key="filter.key" class="catalog-tab" type="button"
            :aria-pressed="isActiveStatusFilter(filter)" @click="selectStatusFilter(filter)">
            {{ filter.label }}
          </button>
        </div>
        <div v-if="!listFailed" class="event-result-actions">
          <el-switch v-if="canFilterOnlyMine" v-model="queryParams.onlyMine"
            :active-text="onlyMineLabel" @change="search" />
          <span class="catalog-count" aria-live="polite">
            {{ loading ? '加载中' : '共 ' + total + ' 场赛事' }}
          </span>
          <template v-if="userStore.isEventOrganizer && selection.length">
            <span class="catalog-count">已选 {{ selection.length }} 场</span>
            <el-button size="small" :disabled="!canBatchPublish" :loading="batchLoading" @click="batchStatus('publish')">批量发布</el-button>
            <el-button size="small" :disabled="!canBatchCancel" :loading="batchLoading" @click="batchStatus('cancel')">批量取消</el-button>
          </template>
        </div>
      </div>

      <div class="event-results" v-loading="loading">
        <div v-if="tableData.length" class="catalog-grid">
          <article v-for="row in tableData" :key="row.id" class="catalog-card event-card"
            :class="`event-card--${row.type?.toLowerCase() || 'other'}`">
            <div class="event-card-cover">
              <span class="event-card-cover-kicker">{{ row.typeName || '其他' }}赛事</span>
              <span class="event-card-cover-glyph" aria-hidden="true">
                <SportGlyph :name="row.name" :type="row.type" :size="60" :stroke-width="1.2" />
              </span>
            </div>
            <div class="event-card-body">
            <header class="event-card-header">
              <div class="event-card-heading">
                <h2><RouterLink class="event-card-title" :to="eventDetailLink(row.id)">{{ row.name }}</RouterLink></h2>
                <div class="event-subtitle">
                  <span>{{ row.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}</span>
                  <span v-if="typeof row.sportItemCount === 'number'">{{ row.sportItemCount }} 个项目</span>
                </div>
              </div>
              <div class="event-card-status">
                <el-tag :type="eventCardStatus(row).type" effect="light" round disable-transitions>
                  {{ eventCardStatus(row).text }}
                </el-tag>
                <el-checkbox v-if="userStore.isEventOrganizer" :aria-label="`选择${row.name}`"
                  :model-value="selectedIdSet.has(row.id)" @change="val => toggleRowSelection(row, Boolean(val))" />
              </div>
            </header>
            <dl class="event-facts">
              <div class="event-fact-wide">
                <dt><el-icon aria-hidden="true"><Calendar /></el-icon>比赛日期</dt>
                <dd>{{ row.startDate === row.endDate ? row.startDate || '待定' : `${row.startDate || '待定'} 至 ${row.endDate || '待定'}` }}</dd>
              </div>
              <div>
                <dt><el-icon aria-hidden="true"><Location /></el-icon>举办地点</dt>
                <dd>{{ row.location || '待定' }}</dd>
              </div>
              <div v-if="!userStore.isStudent || row.status === 2">
                <dt><el-icon aria-hidden="true"><Clock /></el-icon>报名截止</dt>
                <dd>{{ row.regEndDate || '待定' }}</dd>
              </div>
            </dl>
            <div v-if="searchedProject && row.matchingProjects?.length" class="matched-projects">
              <span>匹配项目</span>
              <div class="project-links">
                <RouterLink v-for="item in row.matchingProjects" :key="item.id" class="project-link"
                  :to="eventDetailLink(row.id, item.id)">{{ item.name }}</RouterLink>
              </div>
            </div>
            <footer class="catalog-footer event-card-footer">
              <template v-if="userStore.isEventOrganizer">
                <div class="event-card-quick">
                  <RouterLink class="event-primary-link" :to="workspaceLink(row.id)">
                    进入工作台 <el-icon aria-hidden="true"><ArrowRight /></el-icon>
                  </RouterLink>
                  <RouterLink class="project-link" :to="workspaceLink(row.id, 'items')">项目</RouterLink>
                  <RouterLink class="project-link" :to="workspaceLink(row.id, 'registrations')">报名</RouterLink>
                  <RouterLink class="project-link" :to="workspaceLink(row.id, 'schedules')">赛程</RouterLink>
                  <RouterLink class="project-link" :to="workspaceLink(row.id, 'matches')">对阵</RouterLink>
                </div>
                <div class="event-card-ops">
                  <el-button v-if="row.status === 1" type="success" link @click="handlePublish(row)">发布</el-button>
                  <el-button v-if="row.status === 2 && !isPendingSchedule(row)" type="warning" link
                    @click="handleCloseRegistration(row)">截止报名</el-button>
                  <el-tooltip v-if="row.status === 2" :disabled="canStartEvent(row)"
                    :content="`需在报名截止日期（${row.regEndDate || '待定'}）之后，或先点击「截止报名」才可开始赛事`">
                    <span class="tooltip-wrap">
                      <el-button type="success" link :disabled="!canStartEvent(row)"
                        @click="handleProgress(row, 'start')">开始</el-button>
                    </span>
                  </el-tooltip>
                  <el-button v-if="row.status === 3" type="success" link @click="handleProgress(row, 'finish')">结束</el-button>
                  <el-button v-if="row.status === 4" type="primary" link @click="handleClone(row)">复制新草稿</el-button>
                  <template v-if="row.status === 5">
                    <el-button type="primary" link @click="handleClone(row)">复制重办</el-button>
                    <el-button type="danger" link @click="handleDelete(row)">删除</el-button>
                  </template>
                  <el-dropdown v-if="[1, 2, 3].includes(row.status)" trigger="click"
                    @command="cmd => handleRowCommand(row, String(cmd))">
                    <el-button link class="more-op-btn">更多<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
                    <template #dropdown>
                      <el-dropdown-menu>
                        <el-dropdown-item v-if="[1, 2].includes(row.status)" command="edit">编辑赛事</el-dropdown-item>
                        <el-dropdown-item v-if="[2, 3].includes(row.status)" command="cancel">取消赛事</el-dropdown-item>
                        <el-dropdown-item v-if="row.status === 1" command="delete">删除草稿</el-dropdown-item>
                      </el-dropdown-menu>
                    </template>
                  </el-dropdown>
                </div>
              </template>
              <div v-else-if="userStore.isStudent" class="event-card-quick">
                <RouterLink class="event-primary-link" :to="eventDetailLink(row.id)">
                  {{ eventCardStatus(row).text === '报名中' ? '查看详情 / 去报名' : '查看详情' }}
                  <el-icon aria-hidden="true"><ArrowRight /></el-icon>
                </RouterLink>
                <RouterLink class="project-link" :to="shortcut({ name: 'Schedules', query: { eventId: row.id } })">查看赛程</RouterLink>
                <RouterLink class="project-link" :to="shortcut({ name: 'Registrations', query: { view: 'public', eventId: row.id } })">参赛名单</RouterLink>
                <RouterLink v-if="[3, 4].includes(row.status)" class="project-link"
                  :to="shortcut({ name: 'StudentResults', query: { tab: 'published', eventId: row.id } })">公示成绩</RouterLink>
              </div>
              <template v-else>
                <div class="event-card-quick">
                  <RouterLink class="event-primary-link" :to="eventDetailLink(row.id)">
                    查看详情 <el-icon aria-hidden="true"><ArrowRight /></el-icon>
                  </RouterLink>
                  <RouterLink class="project-link" :to="{ name: 'Schedules', query: { eventId: row.id } }">查看赛程</RouterLink>
                  <RouterLink v-if="[2, 3, 4].includes(row.status)" class="project-link"
                    :to="{ name: 'Registrations', query: { view: 'public', eventId: row.id } }">参赛名单</RouterLink>
                  <RouterLink v-if="userStore.isCollegeResponsible && row.participationScope === 'COLLEGE' && [2, 3, 4].includes(row.status)"
                    class="project-link" :to="{ name: 'Registrations', query: { view: 'college', eventId: row.id } }">本院报名</RouterLink>
                  <RouterLink v-if="userStore.isProjectResponsible && row.participationScope === 'OPEN' && assignedEventIdSet.has(row.id)"
                    class="project-link" :to="{ name: 'Registrations', query: { view: 'project', eventId: row.id } }">项目报名</RouterLink>
                  <RouterLink v-if="userStore.isProjectResponsible && assignedEventIdSet.has(row.id)"
                    class="project-link" :to="{ name: 'Results', query: { tab: 'manage', eventId: row.id } }">成绩管理</RouterLink>
                </div>
              </template>
            </footer>
            </div>
          </article>
        </div>
        <el-empty v-else-if="!loading" :image-size="78"
          :description="listFailed ? '赛事加载失败' : (appliedQuery.onlyMine ? '当前筛选下暂无与我相关的赛事' : '暂无符合条件的赛事')">
          <el-button v-if="listFailed" @click="loadData">重试</el-button>
          <el-button v-else-if="hasEventFilters" @click="resetQuery">清除筛选</el-button>
        </el-empty>
      </div>

      <!-- 分页 -->
      <el-pagination
        v-if="userStore.isStudent ? total > 0 : total > queryParams.size || queryParams.size !== 10"
        class="catalog-pagination"
        v-model:current-page="queryParams.current"
        v-model:page-size="queryParams.size"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        :pager-count="5"
        layout="sizes, prev, pager, next, jumper"
        @size-change="search"
        @current-change="updateQuery"
      />
    </section>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="min(600px, calc(100vw - 24px))" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="rules" class="management-editor" label-position="top">
        <el-form-item label="赛事名称" prop="name" class="management-editor-wide">
          <el-input v-model="formData.name" maxlength="100" show-word-limit placeholder="请输入赛事名称" />
        </el-form-item>
        <el-form-item label="参赛范围">
          <el-select v-model="formData.participationScope" :disabled="formData.status !== 1" class="event-filter-select">
            <el-option label="校园公开赛" value="OPEN" />
            <el-option label="学院代表赛" value="COLLEGE" />
          </el-select>
        </el-form-item>
        <el-form-item label="赛事类型" prop="type">
          <el-select v-model="formData.type" placeholder="请选择">
            <el-option label="田径" value="TRACK_FIELD" />
            <el-option label="球类" value="BALL" />
            <el-option label="游泳" value="SWIMMING" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item label="开始日期" prop="startDate">
          <el-date-picker v-model="formData.startDate" type="date" placeholder="选择日期" value-format="YYYY-MM-DD" />
        </el-form-item>
        <el-form-item label="结束日期" prop="endDate">
          <el-date-picker v-model="formData.endDate" type="date" placeholder="选择日期" value-format="YYYY-MM-DD" />
        </el-form-item>
        <el-form-item label="报名开始" prop="regStartDate">
          <el-date-picker v-model="formData.regStartDate" type="date" placeholder="选择日期" value-format="YYYY-MM-DD" />
        </el-form-item>
        <el-form-item label="报名截止" prop="regEndDate">
          <el-date-picker v-model="formData.regEndDate" type="date" placeholder="选择日期" value-format="YYYY-MM-DD" />
        </el-form-item>
        <el-form-item label="举办地点" prop="location">
          <el-input v-model="formData.location" placeholder="请输入举办地点" />
        </el-form-item>
        <el-form-item label="主办单位" prop="organizer">
          <el-input v-model="formData.organizer" placeholder="请输入主办单位" />
        </el-form-item>
        <el-form-item label="联系电话" prop="contactPhone">
          <el-input v-model="formData.contactPhone" placeholder="请输入联系电话" />
        </el-form-item>
        <el-form-item label="赛事描述" prop="description" class="management-editor-wide">
          <el-input v-model="formData.description" type="textarea" maxlength="2000" show-word-limit :rows="3" placeholder="请输入赛事描述" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useStudentShortcuts } from '@/router/studentShortcuts'
import { eventStatusTone, isPendingSchedule, managementStatusType, registrationStatus } from './registrationStatus'
import dayjs from 'dayjs'
import { useUserStore } from '@/stores/user'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import { ArrowDown, ArrowRight, Calendar, Clock, Location, Plus, RefreshLeft, Search, Trophy } from '@element-plus/icons-vue'
import SportGlyph from '@/components/SportGlyph.vue'
import { get, post, put, del } from '@/utils/request'

const router = useRouter()
const route = useRoute()
const { shortcut } = useStudentShortcuts()
const userStore = useUserStore()

interface PopularProject {
  eventId: number
  eventName: string
  sportItemId: number
  name: string
  regEndDate: string
  participationMode: string
  currentParticipants: number
}

interface EventListEntry {
  id: number
  name: string
  type: string
  typeName: string
  participationScope?: 'OPEN' | 'COLLEGE'
  status: number
  statusName: string
  startDate: string
  endDate: string
  location: string
  regStartDate: string
  regEndDate: string
  sportItemCount?: number | null
  matchingProjects?: { id: number; name: string }[] | null
}

const popularProjects = ref<PopularProject[]>([])
const popularLoading = ref(false)
const popularFailed = ref(false)
onMounted(() => {
  if (userStore.isStudent) void loadPopularProjects()
})

async function loadPopularProjects() {
  popularLoading.value = true
  popularFailed.value = false
  try {
    const response = await get<PopularProject[]>('/events/popular-projects')
    popularProjects.value = response.data
  } catch {
    popularFailed.value = true
  } finally {
    popularLoading.value = false
  }
}

const popularMaxParticipants = computed(() =>
  Math.max(1, ...popularProjects.value.map(project => project.currentParticipants || 0))
)
function popularHeatWidth(count: number) {
  // 热度条按榜首人数归一化，最少保留一小段，避免 0 人时看起来像渲染错误
  return `${Math.max(8, Math.round(((count || 0) / popularMaxParticipants.value) * 100))}%`
}
function popularDaysLeft(regEndDate: string) {
  if (!regEndDate) return null
  const [year, month, day] = regEndDate.split('-').map(Number)
  if (!year || !month || !day) return null
  const end = Date.UTC(year, month - 1, day)
  const now = new Date()
  const today = Date.UTC(now.getFullYear(), now.getMonth(), now.getDate())
  return Math.max(0, Math.round((end - today) / 86400000))
}
function popularDeadlineLabel(regEndDate: string) {
  const days = popularDaysLeft(regEndDate)
  if (days === null) return '截止日期待定'
  return days === 0 ? '今天截止' : `还剩 ${days} 天`
}

const loading = ref(false)
const listFailed = ref(false)
const tableData = ref<EventListEntry[]>([])
const total = ref(0)
const dateRange = ref<[string, string] | null>(null)
const selection = ref<{ id: number; status: number }[]>([])
const selectedIdSet = computed(() => new Set(selection.value.map(item => item.id)))
const eventPageTitle = computed(() => {
  if (userStore.isStudent) return '赛事浏览'
  if (userStore.isSystemAdmin) return '赛事总览'
  if (userStore.isEventOrganizer) return '赛事管理'
  return '赛事查看'
})
const batchLoading = ref(false)
const canBatchPublish = computed(() => selection.value.length && selection.value.every(row => row.status === 1))
const canBatchCancel = computed(() => selection.value.length && selection.value.every(row => [2, 3].includes(row.status)))
const canFilterOnlyMine = computed(() =>
  userStore.isCoach && (userStore.isCollegeResponsible || userStore.isProjectResponsible)
)
const onlyMineLabel = computed(() => {
  if (userStore.isCollegeResponsible && userStore.isProjectResponsible) return '仅看相关赛事'
  if (userStore.isCollegeResponsible) return '仅看本院代表赛'
  return '仅看我负责的赛事'
})
const assignedEventIdSet = computed(() => new Set(userStore.assignedProjects.map(p => p.eventId)))
const teacherHeadingNote = computed(() => {
  if (!userStore.isCoach) return ''
  const college = userStore.userInfo?.college || '本院'
  if (userStore.isCollegeResponsible && userStore.isProjectResponsible) {
    return `${college} · 学院代表赛报名审核 · ${userStore.assignedProjectCount} 个负责项目`
  }
  if (userStore.isCollegeResponsible) {
    return `${college} · 学院代表赛报名审核`
  }
  if (userStore.isProjectResponsible) {
    return `${college} · ${userStore.assignedProjectCount} 个负责项目`
  }
  return `${college} · 查看已发布赛事与赛程`
})

function toggleRowSelection(row: EventListEntry, checked: boolean) {
  if (checked) {
    if (!selectedIdSet.value.has(row.id)) {
      selection.value = [...selection.value, { id: row.id, status: row.status }]
    }
  } else {
    selection.value = selection.value.filter(item => item.id !== row.id)
  }
}

function canStartEvent(row: EventListEntry) {
  return !row.regEndDate || dayjs().format('YYYY-MM-DD') > row.regEndDate
}

function workspaceLink(id: number, tab?: string) {
  return { name: 'EventDetail', params: { id }, query: tab ? { tab } : undefined }
}

function handleRowCommand(row: EventListEntry, command: string) {
  if (command === 'edit') handleEdit(row)
  else if (command === 'cancel') void handleCancel(row)
  else if (command === 'delete') void handleDelete(row)
}

async function batchStatus(action: 'publish' | 'cancel') {
  const ids = selection.value.map(row => row.id)
  if (!ids.length || batchLoading.value) return
  const label = action === 'publish' ? '发布' : '取消'
  const notice = action === 'cancel' ? '，相关报名与未完成场次将一并失效' : ''
  const confirmed = await ElMessageBox.confirm(
    '确定' + label + '所选 ' + ids.length + ' 场赛事' + notice + '？', '提示', { type: 'warning' }
  ).then(() => true, () => false)
  if (!confirmed) return
  batchLoading.value = true
  try {
    await post('/events/batch-status', { ids, action })
    ElMessage.success('已批量' + label)
    await loadData()
  } finally {
    batchLoading.value = false
  }
}

const queryParams = reactive({
  current: 1,
  size: 10,
  name: '',
  type: '',
  status: undefined as number | undefined,
  stage: undefined as string | undefined,
  itemName: '',
  openForRegistration: false,
  onlyMine: false
})
const searchedProject = computed(() => queryText('itemName'))
type EventStatusFilter = { key: string; label: string; status?: number; stage?: string }
const eventStatusFilters = computed<EventStatusFilter[]>(() => {
  const base: EventStatusFilter[] = [
    { key: 'all', label: '全部状态' },
    { key: 'registering', label: '报名中', stage: 'REGISTERING' },
    { key: 'pending-schedule', label: '待排程', stage: 'PENDING_SCHEDULE' },
    { key: 'ongoing', label: '进行中', status: 3 },
    { key: 'ended', label: '已结束', status: 4 }
  ]
  if (!userStore.isAdmin) return base
  return [
    base[0],
    { key: 'draft', label: '草稿', status: 1 },
    ...base.slice(1),
    { key: 'cancelled', label: '已取消', status: 5 }
  ]
})
let listRequest = 0

const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)

const formData = reactive({
  participationScope: 'OPEN',
  status: 1,
  name: '',
  type: '',
  startDate: '',
  endDate: '',
  regStartDate: '',
  regEndDate: '',
  location: '',
  organizer: '',
  contactPhone: '',
  description: ''
})

const rules: FormRules = {
  name: [{ required: true, message: '请输入赛事名称', trigger: 'blur' }],
  type: [{ required: true, message: '请选择赛事类型', trigger: 'change' }],
  startDate: [{ required: true, message: '请选择开始日期', trigger: 'change' }],
  endDate: [{ required: true, message: '请选择结束日期', trigger: 'change' }],
  regStartDate: [{ required: true, message: '请选择报名开始日期', trigger: 'change' }],
  regEndDate: [{ required: true, message: '请选择报名截止日期', trigger: 'change' }]
}

function queryText(key: string) {
  const value = route.query[key]
  return typeof value === 'string' ? value : ''
}

function queryPage(key: string, fallback: number) {
  const value = Number(queryText(key))
  return Number.isSafeInteger(value) && value > 0 ? value : fallback
}


const appliedQuery = computed(() => ({
    current: queryPage('current', 1),
    size: queryPage('size', 10),
    name: queryText('name'),
    type: queryText('type'),
    status: queryPage('status', 0) || undefined,
    stage: queryText('stage') || undefined,
    itemName: searchedProject.value,
    openForRegistration: userStore.isStudent && queryText('openForRegistration') === 'true',
    onlyMine: canFilterOnlyMine.value && (queryText('onlyMine') === '1' || queryText('onlyMine') === 'true'),
    startFrom: queryText('startFrom') || undefined,
    startTo: queryText('startTo') || undefined
}))
const hasEventFilters = computed(() => {
  const { name, type, status, stage, itemName, startFrom, onlyMine } = appliedQuery.value
  return Boolean(name || type || status || stage || itemName || startFrom || onlyMine)
})

watch(() => route.query, () => {
  if (route.name !== 'Events') return
  const { startFrom, startTo, ...filters } = appliedQuery.value
  Object.assign(queryParams, filters)
  dateRange.value = startFrom && startTo ? [startFrom, startTo] : null
  void loadData()
}, { immediate: true })

async function loadData() {
  const request = ++listRequest
  loading.value = true
  listFailed.value = false
  try {
    const res = await get<{ records: EventListEntry[]; total: number }>('/events', {
      ...appliedQuery.value,
      onlyMine: appliedQuery.value.onlyMine || undefined
    })
    if (request === listRequest && res.code === 200) {
      tableData.value = res.data.records
      total.value = res.data.total
      selection.value = []
    }
  } catch {
    if (request === listRequest) {
      listFailed.value = true
      tableData.value = []
      total.value = 0
    }
  } finally {
    if (request === listRequest) loading.value = false
  }
}

function resetQuery() {
  queryParams.name = ''
  queryParams.type = ''
  queryParams.status = undefined
  queryParams.stage = undefined
  queryParams.itemName = ''
  dateRange.value = null
  queryParams.openForRegistration = false
  queryParams.onlyMine = false
  search()
}

function search() {
  queryParams.current = 1
  updateQuery()
}

function isActiveStatusFilter(filter: EventStatusFilter) {
  if (filter.stage) return appliedQuery.value.stage === filter.stage
  if (filter.status !== undefined) return appliedQuery.value.status === filter.status && !appliedQuery.value.stage
  return !appliedQuery.value.status && !appliedQuery.value.stage
}

function selectStatusFilter(filter: EventStatusFilter) {
  if (isActiveStatusFilter(filter)) return
  queryParams.status = filter.status
  queryParams.stage = filter.stage
  search()
}

function updateQuery() {
  const to = {
    name: 'Events',
    query: {
      current: queryParams.current > 1 ? queryParams.current : undefined,
      size: queryParams.size !== 10 ? queryParams.size : undefined,
      itemName: queryParams.itemName.trim() || undefined,
      name: queryParams.name.trim() || undefined,
      type: queryParams.type || undefined,
      status: queryParams.status || undefined,
      stage: queryParams.stage || undefined,
      openForRegistration: queryParams.openForRegistration ? 'true' : undefined,
      onlyMine: queryParams.onlyMine ? '1' : undefined,
      startFrom: dateRange.value?.[0],
      startTo: dateRange.value?.[1]
    }
  }
  if (router.resolve(to).fullPath === route.fullPath) {
    void loadData()
  } else {
    void router.replace(to)
  }
}

function getStatusType(status: number): any {
  return eventStatusTone(status)
}

function eventCardStatus(event: EventListEntry) {
  if (!userStore.isStudent) {
    return { text: registrationStatus(event, true) ?? event.statusName, type: managementStatusType(event) }
  }
  const registration = registrationStatus(event)
  if (registration && registration !== '报名中') return { text: registration, type: 'info' }
  return { text: registration ?? event.statusName, type: getStatusType(event.status) }
}

function handleAdd() {
  editingId.value = null
  dialogTitle.value = '新增赛事'
  Object.assign(formData, {
    name: '', type: '', participationScope: 'OPEN', status: 1, startDate: '', endDate: '',
    regStartDate: '', regEndDate: '', location: '',
    organizer: '', contactPhone: '', description: ''
  })
  dialogVisible.value = true
}

function handleEdit(row: any) {
  editingId.value = row.id
  dialogTitle.value = '编辑赛事'
  Object.assign(formData, { participationScope: 'OPEN' }, row)
  dialogVisible.value = true
}


function eventDetailLink(id: number, sportItemId?: number, itemName = searchedProject.value) {
  return shortcut({ name: 'EventDetail', params: { id }, query: { itemName: itemName || undefined, sportItemId } })
}

async function handleSubmit() {
  if (!formRef.value || submitLoading.value) return
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (editingId.value) {
        await put(`/events/${editingId.value}`, formData)
        ElMessage.success('更新成功')
      } else {
        await post('/events', formData)
        ElMessage.success('创建成功')
      }
      dialogVisible.value = false
      void loadData()
    } finally {
      submitLoading.value = false
    }
  })
}

async function handlePublish(row: any) {
  await ElMessageBox.confirm('确定要发布该赛事吗？', '提示', { type: 'warning' })
  await post(`/events/${row.id}/publish`)
  ElMessage.success('发布成功')
  loadData()
}

async function handleCloseRegistration(row: EventListEntry) {
  await ElMessageBox.confirm(
    `提前截止「${row.name}」的报名后，学生端将立即停止报名，赛事进入待排程阶段。确定继续吗？`,
    '截止报名确认',
    { type: 'warning' }
  )
  await post(`/events/${row.id}/close-registration`)
  ElMessage.success('报名已截止，已进入待排程阶段')
  await loadData()
}

async function handleClone(row: EventListEntry) {
  const isCancelled = row.status === 5
  await ElMessageBox.confirm(
    isCancelled
      ? `将复制「${row.name}」的基本信息与有效项目创建为新草稿赛事（不含原取消记录），确定继续吗？`
      : `将复制「${row.name}」的基本信息与有效项目生成新草稿赛事，确定继续吗？`,
    isCancelled ? '复制重办' : '复制为新草稿',
    { type: 'info' }
  )
  const res = await post<number>(`/events/${row.id}/clone`)
  ElMessage.success('已创建新草稿赛事')
  if (res.data) {
    await router.push({ name: 'EventDetail', params: { id: res.data } })
  } else {
    await loadData()
  }
}

async function handleProgress(row: any, action: 'start' | 'finish') {
  const label = action === 'start' ? '开始' : '结束'
  const msg = action === 'finish'
    ? '结束赛事后将锁定该项目、报名、赛程、对阵与成绩记录，归档为历史赛事，确定要结束吗？'
    : '确定要' + label + '该赛事吗？'
  await ElMessageBox.confirm(msg, '提示', { type: 'warning' })
  await post('/events/' + row.id + '/' + action)
  ElMessage.success(label + '赛事成功')
  await loadData()
}

async function handleCancel(row: any) {
  await ElMessageBox.confirm('取消后关联的待审核或已通过报名、未结束赛程与对阵将一并取消。确定继续吗？', '提示', { type: 'warning' })
  await post(`/events/${row.id}/cancel`)
  ElMessage.success('取消成功')
  loadData()
}

async function handleDelete(row: any) {
  const message = row.status === 1
    ? '确定要删除该草稿赛事吗？关联的运动项目、公告、报名等数据也会一并删除，删除后不可恢复。'
    : '确定要删除该赛事吗？'
  await ElMessageBox.confirm(message, '提示', { type: 'warning' })
  await del(`/events/${row.id}`)
  ElMessage.success('删除成功')
  loadData()
}
</script>

<style scoped>
.event-page .catalog-heading {
  position: relative;
  isolation: isolate;
  overflow: hidden;
  padding: 26px 28px;
  border: 1px solid #2c4856;
  border-radius: 16px;
  background: linear-gradient(115deg, #172c38 0%, #203e4c 55%, #2a505e 100%);
  box-shadow: 0 10px 26px rgb(20 33 38 / 13%);
}

.event-page .catalog-heading::before {
  position: absolute;
  z-index: 0;
  top: -140px;
  right: 120px;
  width: 330px;
  height: 330px;
  content: '';
  border-radius: 50%;
  background: repeating-radial-gradient(circle at center, transparent 0 22px, rgb(184 207 210 / 24%) 22px 23px);
  opacity: .75;
  pointer-events: none;
}

.event-page .catalog-heading::after {
  position: absolute;
  z-index: 0;
  top: 50%;
  right: 26px;
  content: 'EVENT INDEX';
  color: rgb(255 255 255 / 6%);
  font-size: 42px;
  font-weight: 800;
  line-height: .9;
  letter-spacing: .08em;
  white-space: nowrap;
  pointer-events: none;
  transform: translateY(-50%);
}

.event-page .catalog-heading > * { position: relative; z-index: 1; }
.event-page .catalog-heading h1 { color: #f3f8fa; font-size: 30px; letter-spacing: .5px; }
.event-page .catalog-heading p { color: #bfd2d9; }
.event-page .catalog-heading .catalog-heading-icon { color: #e0b56a; background: rgb(255 255 255 / 8%); box-shadow: inset 0 0 0 1px rgb(255 255 255 / 16%); }

.event-filter-select {
  width: 130px;
}

.event-directory {
  display: grid;
  gap: 12px;
  min-width: 0;
  container-type: inline-size;
}

.event-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: end;
  column-gap: 12px;
  row-gap: 10px;
}

.event-filters :deep(.el-form-item) {
  flex: 1 1 126px;
  min-width: 0;
  margin-bottom: 0;
}

.event-filters :deep(.el-form-item__label) {
  margin-bottom: 5px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--catalog-muted);
}

.event-filters :deep(:is(.el-select, .el-date-editor)) {
  width: 100%;
  min-width: 0;
}

.event-filters :deep(.el-range-input) { min-width: 0; }
.event-filters .event-date-filter { flex-basis: 252px; }
.event-filters .event-filter-checkbox { flex: 0 1 auto; }
.event-filter-actions, .event-result-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.event-filter-actions .el-button + .el-button, .event-result-actions .el-button + .el-button { margin-left: 0; }

.section-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.popular-section {
  display: grid;
  gap: 10px;
}

.popular-heading { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 8px 12px; }
.popular-heading-main { display: flex; align-items: baseline; flex-wrap: wrap; gap: 10px; }
.popular-kicker { padding: 2px 8px; border: 1px solid #e3ceb0; border-radius: 999px; background: #fbf4e6; color: #986827; font-size: 11px; font-weight: 700; letter-spacing: .05em; }
.popular-note { color: var(--catalog-muted); font-size: 12px; }

.popular-board { display: grid; gap: 8px; }
.popular-rank-row {
  display: grid;
  grid-template-columns: 42px 34px minmax(0, 1.15fr) minmax(170px, .85fr) 112px 18px;
  grid-template-areas: 'rank icon main heat deadline arrow';
  align-items: center;
  column-gap: 12px;
  min-width: 0;
  padding: 12px 16px;
  border: 1px solid var(--catalog-border);
  border-radius: 12px;
  background: linear-gradient(90deg, #f9fcfb, #fff 70%);
  color: var(--catalog-ink);
  text-decoration: none;
  transition: border-color .16s, box-shadow .16s, transform .16s;
}
.popular-rank-row:hover, .popular-rank-row:focus-visible {
  border-color: #b8d2cb;
  box-shadow: 0 6px 16px rgb(24 49 45 / 7%);
  transform: translateX(2px);
}
.popular-rank-row.is-top { border-color: #decdaa; background: linear-gradient(90deg, #fcf6e9, #fff 70%); }
.popular-rank-no { grid-area: rank; color: #9aaaa5; font-size: 23px; font-weight: 800; font-variant-numeric: tabular-nums; letter-spacing: -.03em; line-height: 1; }
.popular-rank-row.is-top .popular-rank-no { color: #aa7929; }
.popular-project-icon { grid-area: icon; display: grid; flex: none; place-items: center; width: 30px; height: 30px; border-radius: 9px; color: #355f70; background: #edf3f6; }
.popular-row-main { grid-area: main; display: grid; gap: 2px; min-width: 0; }
.popular-row-main strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--catalog-ink); font-size: 15px; }
.popular-row-main > span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: var(--catalog-muted); font-size: 12px; }
.popular-heat { grid-area: heat; display: grid; gap: 5px; min-width: 0; }
.popular-heat-count { color: var(--catalog-muted); font-size: 12px; line-height: 1.2; white-space: nowrap; }
.popular-heat-count strong { color: var(--catalog-ink); font-size: 17px; font-variant-numeric: tabular-nums; }
.popular-heat-track { display: block; height: 5px; overflow: hidden; border-radius: 999px; background: #e8f0ed; }
.popular-heat-track i { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, #4f9d91, #12796f); }
.popular-rank-row.is-top .popular-heat-track i { background: linear-gradient(90deg, #d5a34e, #b17928); }
.popular-deadline { grid-area: deadline; display: grid; justify-items: end; gap: 3px; text-align: right; }
.popular-deadline > span { padding: 2px 8px; border-radius: 999px; background: #edf5f2; color: #456760; font-size: 12px; font-weight: 600; white-space: nowrap; }
.popular-deadline > span.is-urgent { background: #fff0da; color: #a35a16; }
.popular-deadline small { color: var(--catalog-muted); font-size: 11px; }
.popular-rank-arrow { grid-area: arrow; color: #8da4a0; font-size: 18px; transition: transform .16s, color .16s; }
.popular-rank-row:hover .popular-rank-arrow, .popular-rank-row:focus-visible .popular-rank-arrow { color: var(--catalog-accent); transform: translateX(3px); }

/* 少项目时不做固定高度占位：1 个项目就是 1 行、2 个就是 2 行；行高只做轻微放大 */
.popular-board.is-count-1 .popular-rank-row { padding-block: 19px; }
.popular-board.is-count-1 .popular-rank-no { font-size: 29px; }
.popular-board.is-count-2 .popular-rank-row { padding-block: 15px; }

@media (max-width: 900px) {
  .popular-rank-row {
    grid-template-columns: 36px 30px minmax(0, 1fr) 18px;
    grid-template-areas:
      'rank icon main arrow'
      'rank icon heat deadline';
    row-gap: 7px;
  }
}

@media (max-width: 560px) {
  .popular-rank-row {
    grid-template-columns: 28px minmax(0, 1fr) auto;
    grid-template-areas:
      'rank main arrow'
      'heat heat deadline';
  }
  .popular-project-icon { display: none; }
  .popular-deadline { justify-items: end; }
}

.event-card {
  --event-accent: #566a73;
  --event-accent-soft: #eef3f4;
  position: relative;
  isolation: isolate;
  display: flex;
  flex-direction: column;
  gap: 0;
  padding: 0;
  overflow: hidden;
  overflow-wrap: anywhere;
  background: #fff;
  transition: border-color .16s ease, box-shadow .16s ease, transform .16s ease;
}

.event-card::before {
  position: absolute;
  z-index: 2;
  inset: 0 0 auto;
  height: 3px;
  content: '';
  background: linear-gradient(90deg, var(--event-accent), transparent 78%);
  opacity: .9;
}

.event-card:hover { transform: translateY(-2px); box-shadow: 0 10px 24px rgb(24 45 56 / 9%); }

.event-card--track_field { --event-accent: #0f766e; --event-accent-soft: #e8f2ef; }
.event-card--ball { --event-accent: #8a551d; --event-accent-soft: #fbf1e2; }
.event-card--swimming { --event-accent: #1d6fa5; --event-accent-soft: #e8f2f9; }
.event-card--other { --event-accent: #6d4a9e; --event-accent-soft: #f2edf8; }

.event-card-cover {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 74px;
  padding: 10px 16px 12px;
  overflow: hidden;
  color: var(--event-accent);
  border-bottom: 1px solid rgb(20 48 58 / 6%);
  background: radial-gradient(circle at 88% 12%, rgb(255 255 255 / 80%), transparent 34%), linear-gradient(115deg, var(--event-accent-soft) 0%, #fff 88%);
}

.event-card-cover::before {
  position: absolute;
  top: -82px;
  right: 48px;
  width: 148px;
  height: 148px;
  content: '';
  border-radius: 50%;
  background: repeating-radial-gradient(circle at center, transparent 0 19px, currentColor 19px 20px, transparent 20px 40px);
  opacity: .14;
  pointer-events: none;
}

.event-card-cover-kicker {
  position: relative;
  z-index: 1;
  display: inline-flex;
  align-items: center;
  padding: 4px 9px;
  border: 1px solid rgb(255 255 255 / 75%);
  border-radius: 999px;
  color: var(--event-accent);
  background: rgb(255 255 255 / 62%);
  font-size: 12px;
  font-weight: 700;
  letter-spacing: .5px;
  white-space: nowrap;
}

.event-card-cover-glyph {
  position: relative;
  z-index: 1;
  display: grid;
  flex: none;
  place-items: center;
  width: 60px;
  height: 60px;
  margin-right: 2px;
  transition: transform .2s ease;
}

.event-card:hover .event-card-cover-glyph { transform: rotate(-4deg) translateY(-2px) scale(1.04); }

.event-card-body {
  position: relative;
  z-index: 1;
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 10px;
  min-width: 0;
  padding: 10px 14px 12px;
}

.event-card-header {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: start;
  gap: 8px;
}

.event-card-heading h2 {
  margin: 0 0 3px;
  font-size: 17px;
  font-weight: 600;
  line-height: 1.4;
}

.event-card-title {
  color: var(--catalog-ink);
  text-decoration: none;
}

.event-card-title:hover {
  color: var(--catalog-accent);
  text-decoration: underline;
}

.event-card-status { display: flex; align-items: center; gap: 8px; }
.event-card-status :deep(.el-checkbox) { height: 24px; margin-right: 0; }

.event-subtitle,
.popular-meta,
.event-empty,
.matched-projects > span {
  color: var(--catalog-muted);
  font-size: 12px;
}

.event-subtitle { display: flex; flex-wrap: wrap; gap: 2px 8px; line-height: 1.5; }
.event-subtitle span + span::before { content: '·'; margin-right: 8px; }
.event-subtitle span:first-child { color: var(--event-accent); font-weight: 600; }

.event-empty {
  margin: 0;
}

.event-results {
  min-height: 80px;
}

.event-facts {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px 12px;
  margin: 0;
  padding: 9px 11px;
  border: 1px solid #edf3f1;
  border-radius: 9px;
  background: var(--catalog-muted-surface);
  font-size: 13px;
}

.event-fact-wide { grid-column: 1 / -1; }
.event-facts > div { min-width: 0; }

.event-facts dt {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--catalog-muted);
  font-size: 12px;
}

.event-facts dt .el-icon { color: var(--event-accent); opacity: .9; }

.event-facts dd {
  margin: 2px 0 0 18px;
  line-height: 1.4;
  font-variant-numeric: tabular-nums;
}

.event-card .catalog-footer { gap: 6px 10px; padding-top: 8px; }
.event-card .event-card-quick { gap: 5px 10px; }

.matched-projects {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 10px;
  align-items: baseline;
}

.project-links {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
}

.project-link {
  color: var(--el-color-primary);
}

.project-link:hover {
  text-decoration: underline;
}

.event-primary-link {
  display: inline-flex;
  gap: 4px;
  align-items: center;
  padding: 4px 8px;
  border-radius: 5px;
  color: var(--catalog-accent);
  background: #eaf4ef;
  font-weight: 650;
  text-decoration: none;
}

.event-primary-link:hover { background: #dceee6; }

.event-card-quick {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 12px;
  font-size: 13px;
}

.event-card-quick .project-link {
  text-decoration: none;
  font-weight: 500;
}

.event-card-quick .project-link:hover {
  text-decoration: underline;
}

.event-card-ops {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-left: auto;
}

.event-card-ops .el-button + .el-button { margin-left: 0; }

.tooltip-wrap {
  display: inline-flex;
}

.more-op-btn {
  color: var(--management-muted, #5f7078);
  font-size: 13px;
}

@container (max-width: 470px) {
  .event-filters .event-date-filter { flex-basis: 100%; }
  .event-filters .event-filter-checkbox { flex-basis: 100%; }
  .event-card { padding: 0; }
  .event-card-cover { min-height: 62px; padding: 9px 12px 10px; }
  .event-card-cover-glyph { width: 48px; height: 48px; margin-right: 0; }
  .event-card-cover-glyph :deep(.sport-glyph) { width: 46px; height: 46px; }
  .event-card-body { gap: 9px; padding: 10px 12px 11px; }
  .event-card-header { column-gap: 8px; }
  .event-card-heading h2 { font-size: 15px; }
  .event-card-status { flex-direction: column; align-items: end; gap: 3px; }
  .event-card-ops { margin-left: 0; }
}

@media (max-width: 760px) {
  .event-page .catalog-heading { padding: 20px 18px; }
  .event-page .catalog-heading h1 { font-size: 24px; }
  .event-page .catalog-heading::before { right: -50px; }
  .event-page .catalog-heading::after { display: none; }
}

</style>
