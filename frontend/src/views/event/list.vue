<template>
  <div class="page-container" :class="{ 'management-page': !userStore.isStudent }">
    <el-card v-if="userStore.isStudent" shadow="never" class="popular-section" v-loading="popularLoading">
      <template #header><h2 class="section-title">近期热门项目</h2></template>
      <div v-if="popularProjects.length" class="popular-grid">
        <RouterLink v-for="project in popularProjects" :key="project.sportItemId" class="popular-project"
          :to="eventDetailLink(project.eventId, project.sportItemId, '')">
          <strong>{{ project.name }}</strong>
          <span class="event-subtitle">{{ project.eventName }}</span>
          <span class="popular-meta">
            <span>报名截止 {{ project.regEndDate }}</span>
            <span v-if="project.currentParticipants > 0">已报名 {{ project.currentParticipants }}{{ project.participationMode === 'TEAM' ? '队' : '人' }}</span>
          </span>
        </RouterLink>
      </div>
      <p v-else-if="!popularLoading" class="event-empty" role="status">
        {{ popularFailed ? '热门项目加载失败' : '暂无开放报名且有剩余名额的项目' }}
        <el-button v-if="popularFailed" type="primary" link @click="loadPopularProjects">重试</el-button>
      </p>
    </el-card>
    <el-card shadow="never" :class="{ 'management-panel': !userStore.isStudent }">
      <template #header>
        <h2 v-if="userStore.isStudent" class="section-title">赛事列表</h2>
        <div v-else class="management-heading">
          <div class="management-title">
            <span class="management-title-icon"><el-icon :size="21"><Trophy /></el-icon></span>
            <div>
              <h1>{{ eventPageTitle }}</h1>
              <p v-if="teacherHeadingNote" class="management-heading-note">
                {{ teacherHeadingNote }}
              </p>
            </div>
          </div>
          <el-button v-if="userStore.isEventOrganizer" type="primary" @click="handleAdd">
            <el-icon><Plus /></el-icon>新增赛事
          </el-button>
        </div>
      </template>
      <!-- 搜索表单 -->
      <el-form :inline="userStore.isStudent" :label-position="userStore.isStudent ? 'right' : 'top'"
        :class="userStore.isStudent ? 'search-form' : 'management-filters'" @submit.prevent="search">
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
        <el-form-item label="开赛日期" :class="{ 'management-date-range': !userStore.isStudent }">
          <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD"
            start-placeholder="起始日期" end-placeholder="截止日期" />
        </el-form-item>
        <el-form-item v-if="userStore.isStudent">
          <el-checkbox v-model="queryParams.openForRegistration">仅显示有可报名项目的赛事</el-checkbox>
        </el-form-item>
        <el-form-item>
          <div class="management-actions">
            <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
            <el-button @click="resetQuery">重置</el-button>
          </div>
        </el-form-item>
      </el-form>

      <div v-if="!userStore.isStudent" class="management-results-bar">
        <div class="event-status-filters" role="group" aria-label="按赛事状态筛选">
          <button v-for="filter in eventStatusFilters" :key="filter.key" type="button"
            :aria-pressed="isActiveStatusFilter(filter)" @click="selectStatusFilter(filter)">
            {{ filter.label }}
          </button>
        </div>
        <div v-if="!listFailed" class="management-actions">
          <el-switch v-if="canFilterOnlyMine" v-model="queryParams.onlyMine"
            :active-text="onlyMineLabel" @change="search" />
          <span class="management-meta" aria-live="polite">
            {{ loading ? '加载中' : '共 ' + total + ' 场赛事' }}
          </span>
          <template v-if="userStore.isEventOrganizer && selection.length">
            <span class="management-meta">已选 {{ selection.length }} 场</span>
            <el-button size="small" :disabled="!canBatchPublish" :loading="batchLoading" @click="batchStatus('publish')">批量发布</el-button>
            <el-button size="small" :disabled="!canBatchCancel" :loading="batchLoading" @click="batchStatus('cancel')">批量取消</el-button>
          </template>
        </div>
      </div>

      <!-- 数据表格 -->
      <div v-if="userStore.isStudent" class="student-event-results" v-loading="loading">
        <div v-if="tableData.length" class="event-grid">
          <article v-for="event in tableData" :key="event.id" class="event-card">
            <header class="event-card-header">
              <RouterLink :to="eventDetailLink(event.id)" class="event-name">{{ event.name }}</RouterLink>
              <el-tag :type="studentEventStatus(event).type" effect="light">{{ studentEventStatus(event).text }}</el-tag>
            </header>
            <div class="event-subtitle">
              {{ event.typeName || '—' }} · {{ event.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}<template v-if="typeof event.sportItemCount === 'number'"> · {{ event.sportItemCount }} 个项目</template>
            </div>
            <dl class="event-facts">
              <div><dt>比赛日期</dt><dd>{{ event.startDate === event.endDate ? event.startDate || '—' : `${event.startDate} 至 ${event.endDate}` }}</dd></div>
              <div><dt>比赛地点</dt><dd>{{ event.location || '—' }}</dd></div>
              <div v-if="event.status === 2"><dt>报名截止</dt><dd>{{ event.regEndDate || '—' }}</dd></div>
            </dl>
            <div v-if="searchedProject && event.matchingProjects?.length" class="matched-projects">
              <span>匹配项目</span>
              <div class="project-links">
                <RouterLink v-for="item in event.matchingProjects" :key="item.id" class="project-link"
                  :to="eventDetailLink(event.id, item.id)">{{ item.name }}</RouterLink>
              </div>
            </div>
            <footer class="event-card-footer">
              <div class="event-card-quick">
                <RouterLink class="project-link" :to="eventDetailLink(event.id)">
                  {{ studentEventStatus(event).text === '报名中' ? '查看详情 / 去报名' : '查看详情' }}
                </RouterLink>
                <RouterLink class="project-link" :to="shortcut({ name: 'Schedules', query: { eventId: event.id } })">
                  查看赛程
                </RouterLink>
                <RouterLink class="project-link" :to="shortcut({ name: 'Registrations', query: { view: 'public', eventId: event.id } })">
                  参赛名单
                </RouterLink>
                <RouterLink v-if="[3, 4].includes(event.status)" class="project-link"
                  :to="shortcut({ name: 'StudentResults', query: { tab: 'published', eventId: event.id } })">
                  公示成绩
                </RouterLink>
              </div>
            </footer>
          </article>
        </div>
        <el-empty v-else-if="!loading" :description="listFailed ? '赛事加载失败' : '暂无符合条件的赛事'">
          <el-button v-if="listFailed" type="primary" @click="loadData">重试</el-button>
        </el-empty>
      </div>
      <div v-else class="student-event-results" v-loading="loading">
        <div v-if="tableData.length" class="event-grid">
          <article v-for="row in tableData" :key="row.id" class="event-card">
            <header class="event-card-header">
              <div class="event-card-title-row">
                <el-checkbox v-if="userStore.isEventOrganizer"
                  :model-value="selectedIdSet.has(row.id)"
                  @change="val => toggleRowSelection(row, Boolean(val))" />
                <RouterLink class="management-row-title event-card-title" :to="eventDetailLink(row.id)">
                  {{ row.name }}
                </RouterLink>
              </div>
              <el-tag class="management-status" :type="managementStatusType(row)" effect="light" round disable-transitions>
                {{ registrationStatus(row, true) ?? row.statusName }}
              </el-tag>
            </header>
            <div class="event-subtitle">
              {{ row.typeName || '—' }} · {{ row.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}
              <template v-if="typeof row.sportItemCount === 'number'"> · {{ row.sportItemCount }} 个项目</template>
            </div>
            <dl class="event-facts">
              <div><dt>比赛日期</dt><dd>{{ row.startDate === row.endDate ? row.startDate || '—' : `${row.startDate || '—'} 至 ${row.endDate || '—'}` }}</dd></div>
              <div><dt>报名截止</dt><dd>{{ row.regEndDate || '—' }}</dd></div>
              <div><dt>举办地点</dt><dd>{{ row.location || '待定' }}</dd></div>
            </dl>
            <div v-if="searchedProject && row.matchingProjects?.length" class="matched-projects">
              <span>匹配项目</span>
              <div class="project-links">
                <RouterLink v-for="item in row.matchingProjects" :key="item.id" class="project-link"
                  :to="eventDetailLink(row.id, item.id)">{{ item.name }}</RouterLink>
              </div>
            </div>
            <footer class="event-card-footer">
              <template v-if="userStore.isEventOrganizer">
                <div class="event-card-quick">
                  <el-button type="primary" size="small" plain @click="router.push(workspaceLink(row.id))">
                    进入工作台
                  </el-button>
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
              <template v-else>
                <div class="event-card-quick">
                  <RouterLink class="project-link" :to="eventDetailLink(row.id)">查看详情</RouterLink>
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
        class="mt-20 management-pagination"
        v-model:current-page="queryParams.current"
        v-model:page-size="queryParams.size"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        :layout="userStore.isStudent ? 'total, sizes, prev, pager, next, jumper' : 'sizes, prev, pager, next, jumper'"
        @size-change="search"
        @current-change="updateQuery"
      />
    </el-card>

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
import { isPendingSchedule, managementStatusType, registrationStatus } from './registrationStatus'
import dayjs from 'dayjs'
import { useUserStore } from '@/stores/user'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import { Trophy, ArrowDown } from '@element-plus/icons-vue'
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

const loading = ref(false)
const listFailed = ref(false)
const tableData = ref<EventListEntry[]>([])
const total = ref(0)
const dateRange = ref<[string, string] | null>(null)
const selection = ref<{ id: number; status: number }[]>([])
const selectedIdSet = computed(() => new Set(selection.value.map(item => item.id)))
const eventPageTitle = computed(() => {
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
  const map: Record<number, string> = {
    1: 'info',
    2: 'primary',
    3: 'success',
    4: 'warning',
    5: 'danger'
  }
  return map[status] || 'info'
}

function studentEventStatus(event: EventListEntry) {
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
.event-filter-select {
  width: 130px;
}

.section-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
}

.popular-section {
  margin-bottom: 20px;
}

.popular-grid,
.event-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 250px), 1fr));
  gap: 12px;
}

.event-grid {
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 310px), 1fr));
}

.popular-project,
.event-card {
  display: grid;
  align-content: start;
  gap: 8px;
  min-width: 0;
  padding: 20px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 12px;
  background: #fff;
  transition: border-color .18s, box-shadow .18s;
  overflow-wrap: anywhere;
}

.event-card:hover { border-color: #b9d9cd; box-shadow: 0 5px 18px rgb(24 55 61 / 5%); }

.popular-project {
  color: var(--el-text-color-primary);
  text-decoration: none;
  background: var(--el-color-primary-light-9);
}

.popular-project:hover,
.popular-project:focus-visible {
  border-color: var(--el-color-primary);
}

.event-card-header,
.popular-meta {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: baseline;
  gap: 6px 12px;
}

.event-name {
  color: var(--el-color-primary);
  text-decoration: none;
  font-weight: 600;
}

.event-name:hover,
.event-name:focus-visible {
  text-decoration: underline;
}

.event-subtitle,
.popular-meta,
.event-empty,
.matched-projects > span {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.event-empty {
  margin: 0;
}

.student-event-results {
  min-height: 80px;
}

.event-facts {
  display: grid;
  gap: 4px;
  margin: 0;
  font-size: 14px;
}

.event-facts > div {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 8px;
}

.event-facts dt {
  color: var(--el-text-color-secondary);
}

.event-facts dd {
  margin: 0;
}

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

.event-status-filters {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 6px;
}

.event-status-filters button {
  padding: 6px 10px;
  border: 1px solid transparent;
  border-radius: 7px;
  background: none;
  color: var(--management-muted);
  font: inherit;
  cursor: pointer;
}

.event-status-filters button:hover,
.event-status-filters button:focus-visible {
  border-color: var(--management-border);
  color: var(--management-accent);
}

.event-status-filters button[aria-pressed='true'] {
  border-color: #cfe4df;
  background: #eaf4f2;
  color: var(--management-accent);
  font-weight: 600;
}

.event-row-actions {
  gap: 5px 10px;
}

.event-row-actions .project-link {
  text-decoration: none;
}

.event-row-actions .project-link:hover,
.event-row-actions .project-link:focus-visible {
  text-decoration: underline;
}

.event-card-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1;
}

.event-card-title {
  font-size: 16px;
}

.event-card-footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px 12px;
  margin-top: 4px;
  padding-top: 10px;
  border-top: 1px solid var(--management-border, #e8efef);
}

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
  align-items: center;
  gap: 8px;
  margin-left: auto;
}

.tooltip-wrap {
  display: inline-flex;
}

.more-op-btn {
  color: var(--management-muted, #6c8088);
  font-size: 13px;
}
</style>
