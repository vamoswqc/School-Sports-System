<template>
  <div class="page-container" :class="{ 'management-page': !userStore.isStudent }">
    <ScheduleEventPicker v-if="usesWorkspace && !applied.eventId" />
    <el-card v-if="usesWorkspace && applied.eventId" shadow="never" class="management-panel planning-panel" v-loading="planningLoading">
      <template #header>
        <div class="management-heading">
          <div class="management-title">
            <span class="management-title-icon"><el-icon :size="21"><Calendar /></el-icon></span>
            <div>
              <h1>{{ planningEvent?.name || '赛事赛程安排' }}</h1>
              <div v-if="planningEvent" class="planning-event-meta">
                <el-tag class="management-status" :type="managementStatusType(planningEvent.status)" round disable-transitions>
                  {{ registrationStatus(planningEvent) ?? planningEvent.statusName }}
                </el-tag>
                <span class="management-meta">{{ eventDateText(planningEvent) }}</span>
                <span v-if="planningEvent.location" class="management-meta">{{ planningEvent.location }}</span>
              </div>
            </div>
          </div>
          <div class="management-actions">
            <el-button @click="returnToEventPicker"><el-icon><ArrowLeft /></el-icon>返回赛事选择</el-button>
            <el-button v-if="planningEvent" @click="router.push(eventLink(planningEvent.id))">赛事详情</el-button>
          </div>
        </div>
      </template>
      <el-empty v-if="planningFailed" :image-size="78" description="赛事信息加载失败">
        <el-button @click="loadPlanningEvent(applied.eventId)">重试</el-button>
      </el-empty>
      <template v-else-if="planningEvent">
        <div class="planning-project-heading management-heading">
          <div>
            <h2>选择运动项目</h2>
            <p v-if="planningHint" class="management-heading-note">{{ planningHint }}</p>
          </div>
          <el-button v-if="canMaintainProjects" type="primary" plain @click="openEventProjects()">
            赛事项目安排
          </el-button>
        </div>
        <el-empty v-if="!planningProjects.length && !planningLoading" :image-size="65"
          :description="userStore.isCoach ? '本赛事暂无指派给你负责的项目' : '本赛事暂无运动项目'">
          <el-button v-if="canMaintainProjects" type="primary" @click="openEventProjects(true)">新增项目</el-button>
        </el-empty>
        <div v-else-if="planningProjects.length">
          <el-input v-if="planningProjects.length > 8" v-model="projectKeyword" class="planning-project-search"
            aria-label="查找运动项目" placeholder="查找运动项目" clearable />
          <div class="planning-projects" role="group" aria-label="选择要编排的运动项目">
            <button type="button" class="planning-project" :aria-pressed="!applied.sportItemId" @click="selectPlanningProject(null)">
              <strong>全部项目</strong>
              <span>{{ planningProjects.length }} 个项目</span>
            </button>
            <button v-for="project in visiblePlanningProjects" :key="project.id" type="button" class="planning-project"
              :aria-pressed="applied.sportItemId === project.id" @click="selectPlanningProject(project.id)">
              <strong>{{ project.name }}</strong>
              <span>{{ project.status !== 1 ? '已停用' : project.participationMode === 'TEAM' ? '团队项目' : '个人项目' }}</span>
            </button>
          </div>
          <p v-if="!visiblePlanningProjects.length" class="management-meta">没有匹配的项目</p>
        </div>
      </template>
    </el-card>

    <el-card v-if="!usesWorkspace || planningEvent" shadow="never" :class="{ 'management-panel': !userStore.isStudent }">
      <template #header>
        <span v-if="userStore.isStudent">赛程查看</span>
        <div v-else class="management-heading">
          <h2 v-if="usesWorkspace">{{ selectedPlanningProject ? selectedPlanningProject.name + (canEditSchedules ? ' · 场次安排' : ' · 场次进度') : '赛事场次' }}</h2>
          <div v-else class="management-title">
            <span class="management-title-icon"><el-icon :size="21"><Calendar /></el-icon></span>
            <h1>赛程查看</h1>
          </div>
          <div class="management-actions">
            <el-button v-if="!usesWorkspace && eventReturnLabel" @click="router.back()">
              <el-icon><ArrowLeft /></el-icon>{{ eventReturnLabel }}
            </el-button>
            <el-radio-group v-if="usesWorkspace" :model-value="applied.view"
              @update:model-value="changeView" aria-label="赛程查看方式">
              <el-radio-button value="agenda">日程</el-radio-button>
              <el-radio-button value="table">表格</el-radio-button>
            </el-radio-group>
            <el-button v-if="canPlanEvent" type="primary" :disabled="!selectedActiveProject" @click="handleAdd">
              <el-icon><Plus /></el-icon>新增赛程
            </el-button>
          </div>
        </div>
      </template>
      <div v-if="applied.view === 'agenda'" class="schedule-calendar" aria-label="按日查看赛程">
        <div class="calendar-toolbar">
          <div class="calendar-heading">
            <strong>{{ calendarTitle }}</strong>
            <el-button v-if="!showingCalendarWeek" type="primary" link @click="selectWeek(calendarWeek[0])">查看整周</el-button>
          </div>
          <el-button-group aria-label="切换赛程日期">
            <el-button size="small" @click="moveWeek(-7)">上一周</el-button>
            <el-button size="small" @click="selectDay(todayDate)">回到今天</el-button>
            <el-button size="small" @click="moveWeek(7)">下一周</el-button>
          </el-button-group>
        </div>
        <div class="calendar-days" role="group" aria-label="选择比赛日期">
          <button v-for="day in calendarDays" :key="day.date" class="calendar-day" type="button"
            :aria-label="`${day.date} ${day.label}`" :aria-pressed="selectedDay === day.date"
            :aria-current="day.date === todayDate ? 'date' : undefined"
            @click="selectDay(day.date)">
            <span>{{ day.label }}</span>
            <strong>{{ day.shortDate }}</strong>
          </button>
        </div>
      </div>
      <el-form :inline="userStore.isStudent" :label-position="userStore.isStudent ? 'right' : 'top'"
        :class="userStore.isStudent ? 'search-form' : 'management-filters'" @submit.prevent="search">
        <el-form-item v-if="!usesWorkspace" label="赛事">
          <el-select v-model="queryParams.eventId" class="event-filter" placeholder="全部赛事" clearable filterable
            @change="changeFilterEvent">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="!usesWorkspace" label="运动项目">
          <el-select v-model="queryParams.sportItemId" class="item-filter" clearable filterable
            :disabled="!queryParams.eventId" :placeholder="queryParams.eventId ? '全部项目' : '请先选择赛事'">
            <el-option v-for="item in filterProjectOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="日期范围" :class="{ 'management-date-range': !userStore.isStudent }">
          <el-date-picker v-model="dateRange" class="date-filter" type="daterange" value-format="YYYY-MM-DD"
            start-placeholder="起始日期不限" end-placeholder="截止日期不限" />
        </el-form-item>
        <el-form-item label="场地">
          <el-input v-model="queryParams.location" placeholder="输入场地名称" clearable />
        </el-form-item>
        <el-form-item>
          <div class="management-actions">
            <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
            <el-button @click="resetQuery">重置</el-button>
          </div>
        </el-form-item>
      </el-form>

      <div v-if="!userStore.isStudent && !loadFailed" class="management-results-bar">
        <strong>{{ scheduleRangeLabel }}</strong>
        <span class="management-meta" aria-live="polite">{{ loading ? '加载中' : '共 ' + total + ' 场赛程' }}</span>
      </div>

      <div v-if="applied.view === 'agenda'" v-loading="loading" class="agenda">
        <section v-for="group in dayGroups" :key="group.date" class="agenda-day">
          <h3>
            {{ formatDay(group.date) }}
            <span v-if="!userStore.isStudent && group.date === todayDate" class="agenda-today">今天</span>
          </h3>
          <ul class="agenda-list">
            <li v-for="row in group.schedules" :key="row.id" class="agenda-entry">
              <span class="agenda-time">{{ formatTimeRange(row) }}</span>
              <div class="agenda-content">
                <strong>{{ row.sportItemName || '运动项目' }}<template v-if="row.scheduleName"> · {{ row.scheduleName }}</template></strong>
                <div class="agenda-meta">
                  <RouterLink v-if="!usesWorkspace && userStore.isCoach && row.eventName" class="schedule-event-link" :to="eventLink(row.eventId)">
                    {{ row.eventName }}
                  </RouterLink>
                  <el-button v-else-if="!usesWorkspace && row.eventName && applied.eventId !== row.eventId" type="primary" link
                    @click="filterAgendaEvent(row.eventId)">{{ row.eventName }}</el-button>
                  <span v-else-if="!usesWorkspace">{{ row.eventName || '赛事' }}</span>
                  <span v-if="row.responsibleCoachName">项目裁判：{{ row.responsibleCoachName }}</span>
                  <span v-if="row.roundNo">第 {{ row.roundNo }} 轮</span>
                  <span v-if="row.groupNo">{{ row.groupNo }}</span>
                </div>
              </div>
              <div class="agenda-location">
                <el-icon v-if="!userStore.isStudent"><Location /></el-icon>{{ row.location || '场地待定' }}
              </div>
              <el-tag :class="{ 'management-status': !userStore.isStudent }" :type="getStatusType(row.status)"
                :round="!userStore.isStudent" :disable-transitions="!userStore.isStudent">{{ getStatusName(row.status) }}</el-tag>
              <StudentScheduleAction v-if="userStore.isStudent" class="agenda-action"
                :schedule="row" :publication="publicationFor(row)" />
              <div v-if="!usesWorkspace && row.matchesPublished && row.status !== 4" class="agenda-action">
                <PublishedMatchList :schedule-id="row.id" :title="matchDialogTitle(row)" />
              </div>
              <div v-if="usesWorkspace && row.matchRequired && row.status !== 4" class="agenda-action">
                <RouterLink class="schedule-event-link" :to="matchLink(row)">{{ matchActionText(row) }}</RouterLink>
              </div>
              <ScheduleManagementActions v-if="canPlanEvent && isOwnProject(row.sportItemId)" class="agenda-action" :status="row.status"
                :can-start="canStartSchedule(row)" :can-edit="row.projectActive"
                @edit="handleEdit(row)" @start="handleStart(row)" @complete="handleComplete(row)" @remove="handleDelete(row)" />
            </li>
          </ul>
        </section>
        <el-empty v-if="!loading && !tableData.length" :image-size="!userStore.isStudent ? 78 : undefined" :description="emptyText">
          <el-button v-if="loadFailed && !userStore.isStudent" @click="loadData">重试</el-button>
        </el-empty>
      </div>
      <el-table v-else class="management-table" :data="tableData" v-loading="loading">
        <el-table-column prop="sportItemName" label="项目与场次" min-width="176">
          <template #default="{ row }">
            <strong>{{ row.sportItemName || '运动项目' }}</strong>
            <div class="management-meta">{{ [row.scheduleName, row.roundNo ? '第 ' + row.roundNo + ' 轮' : '', row.groupNo].filter(Boolean).join(' · ') }}</div>
          </template>
        </el-table-column>
        <el-table-column label="比赛时间" width="132">
          <template #default="{ row }">
            <time>{{ row.matchDate }}</time>
            <div class="management-meta">{{ formatTimeRange(row) }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="92">
          <template #default="{ row }">
            <el-tag class="management-status" :type="getStatusType(row.status)" round disable-transitions>{{ getStatusName(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="location" label="场地" min-width="110" show-overflow-tooltip>
          <template #default="{ row }">{{ row.location || '场地待定' }}</template>
        </el-table-column>
        <el-table-column prop="responsibleCoachName" label="项目裁判" min-width="125">
          <template #default="{ row }">{{ row.responsibleCoachName || '未指派' }}</template>
        </el-table-column>
        <el-table-column v-if="usesWorkspace" label="操作" width="168">
          <template #default="{ row }">
            <RouterLink v-if="row.matchRequired && row.status !== 4" class="schedule-event-link" :to="matchLink(row)">
              {{ matchActionText(row) }}
            </RouterLink>
            <ScheduleManagementActions v-if="canPlanEvent && isOwnProject(row.sportItemId)" :status="row.status" :can-start="canStartSchedule(row)" :can-edit="row.projectActive"
              @edit="handleEdit(row)" @start="handleStart(row)"
              @complete="handleComplete(row)" @remove="handleDelete(row)" />
            <span v-else-if="userStore.isEventOrganizer && !row.matchRequired" class="management-meta">由项目裁判执裁</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty :image-size="78" :description="emptyText">
            <el-button v-if="loadFailed" @click="loadData">重试</el-button>
          </el-empty>
        </template>
      </el-table>

      <!-- 分页 -->
      <el-pagination
        v-if="userStore.isStudent ? total > 0 : total > applied.size || applied.size !== defaultSize"
        class="mt-20 management-pagination"
        :current-page="applied.current"
        :page-size="applied.size"
        :page-sizes="pageSizes"
        :total="total"
        :layout="userStore.isStudent ? 'total, sizes, prev, pager, next, jumper' : 'sizes, prev, pager, next, jumper'"
        @update:page-size="changePageSize"
        @update:current-page="changePage"
      />
    </el-card>

    <!-- 新增/编辑弹窗（仅项目裁判） -->
    <el-dialog v-if="canEditSchedules" v-model="dialogVisible" :title="dialogTitle" width="min(600px, calc(100vw - 24px))" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="rules" class="management-editor" label-position="top">
        <el-form-item label="所属赛事" prop="eventId">
          <span class="schedule-reference">{{ planningEvent?.name || editingSchedule?.eventName || '—' }}</span>
        </el-form-item>
        <el-form-item label="运动项目" prop="sportItemId">
          <span class="schedule-reference">{{ editingSchedule?.sportItemName || selectedPlanningProject?.name || '—' }}</span>
        </el-form-item>
        <el-form-item label="赛程名称" prop="scheduleName" class="management-editor-wide">
          <el-input v-model="formData.scheduleName" placeholder="如：预赛、决赛" />
        </el-form-item>
        <el-form-item label="轮次" prop="roundNo">
          <el-input-number v-model="formData.roundNo" :min="1" :max="10" />
        </el-form-item>
        <el-form-item label="分组" prop="groupNo">
          <el-input v-model="formData.groupNo" placeholder="如：A组、B组" />
        </el-form-item>
        <el-form-item label="比赛日期" prop="matchDate">
          <el-date-picker v-model="formData.matchDate" type="date" placeholder="选择日期" value-format="YYYY-MM-DD"
            :disabled-date="outsideEventDates" />
        </el-form-item>
        <el-form-item label="开始时间" prop="startTime">
          <el-time-picker v-model="formData.startTime" placeholder="选择时间" format="HH:mm" value-format="HH:mm" />
        </el-form-item>
        <el-form-item label="结束时间" prop="endTime">
          <el-time-picker v-model="formData.endTime" placeholder="选择时间" format="HH:mm" value-format="HH:mm" />
        </el-form-item>
        <el-form-item label="场地" prop="location">
          <el-input v-model="formData.location" maxlength="200" placeholder="请输入比赛场地" />
        </el-form-item>
        <el-form-item label="项目裁判" class="management-editor-wide">
          <span class="schedule-reference">{{ userStore.userInfo?.realName || '本人' }}（由赛事组织者在项目安排中指派）</span>
        </el-form-item>
        <el-form-item label="备注" prop="remark" class="management-editor-wide">
          <el-input v-model="formData.remark" type="textarea" :rows="2" placeholder="请输入备注" />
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
import { computed, ref, reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import { ArrowLeft, Calendar, Location } from '@element-plus/icons-vue'
import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import { useUserStore } from '@/stores/user'
import { get, post, put, del } from '@/utils/request'
import { managementStatusType, registrationStatus } from '../event/registrationStatus'
import StudentScheduleAction from './StudentScheduleAction.vue'
import ScheduleEventPicker from './ScheduleEventPicker.vue'
import ScheduleManagementActions from './ScheduleManagementActions.vue'
import PublishedMatchList from './PublishedMatchList.vue'
import { eventDateText, type PlanningEvent } from './planningEvent'
import { useProjectPublication } from './useProjectPublication'

const userStore = useUserStore()
const route = useRoute()
const router = useRouter()
const publicationFor = useProjectPublication()
type View = 'agenda' | 'table'
type DateRange = [string, string]
type ScheduleOption = { id: number; name: string }
type PlanningProject = ScheduleOption & { status: number; participationMode?: string; responsibleCoachId?: number | null }
type ScheduleRow = {
  id: number
  eventId: number
  sportItemId: number
  responsibleCoachId?: number | null
  responsibleCoachName?: string
  projectActive: boolean
  matchRequired: boolean
  matchesPublished: boolean
  matchDate: string
  startTime?: string
  endTime?: string
  eventName?: string
  sportItemName?: string
  scheduleName?: string
  roundNo?: number
  groupNo?: string
  location?: string
  remark?: string
  status: number
}
type ScheduleQuery = {
  eventId: number | null
  sportItemId: number | null
  location: string
  dateRange: DateRange | null
  legacyHistory: boolean
  current: number
  size: number
  view: View
}

const canEditSchedules = computed(() => userStore.isCoach && userStore.isProjectResponsible)
const usesWorkspace = computed(() => userStore.isEventOrganizer || canEditSchedules.value)
const defaultView: View = usesWorkspace.value ? 'table' : 'agenda'
const defaultSize = usesWorkspace.value ? 10 : 20
const pageSizes = [10, 20, 50, 100]
const dateRange = ref<DateRange | null>(null)
const todayDate = dayjs().format('YYYY-MM-DD')
const applied = computed<ScheduleQuery>(() => readQuery())
const eventReturnLabel = computed(() => {
  if (route.name !== 'Schedules') return undefined
  const back = router.options.history.state.back
  if (typeof back !== 'string') return undefined
  const name = router.resolve(back).name
  if (name === 'EventDetail') return '返回赛事详情'
  if (name === 'Events') return '返回赛事列表'
  return undefined
})
const selectedDay = computed(() => {
  const range = applied.value.dateRange
  return range && range[0] === range[1] ? range[0] : undefined
})
const calendarWeek = computed(() => weekRange(applied.value.dateRange?.[0] ?? todayDate))
const showingCalendarWeek = computed(() => applied.value.dateRange?.[0] === calendarWeek.value[0]
  && applied.value.dateRange?.[1] === calendarWeek.value[1])
const calendarStart = computed(() => dayjs(calendarWeek.value[0]).locale('zh-cn'))
const calendarTitle = computed(() => {
  const end = dayjs(calendarWeek.value[1])
  const endFormat = end.year() === calendarStart.value.year() ? 'M月D日' : 'YYYY年M月D日'
  return `${calendarStart.value.format('YYYY年M月D日')} – ${end.format(endFormat)}`
})
const calendarDays = computed(() => Array.from({ length: 7 }, (_, index) => {
  const day = calendarStart.value.add(index, 'day')
  const date = day.format('YYYY-MM-DD')
  return { date, label: date === todayDate ? '今天' : day.format('ddd'), shortDate: day.format('M/D') }
}))
let scheduleRequest = 0
const loading = ref(false)
const loadFailed = ref(false)
const tableData = ref<ScheduleRow[]>([])
const total = ref(0)
const eventOptions = ref<ScheduleOption[]>([])
const filterProjectOptions = ref<ScheduleOption[]>([])
const planningEvent = ref<PlanningEvent>()
const planningProjects = ref<PlanningProject[]>([])
const planningLoading = ref(false)
const planningFailed = ref(false)
const projectKeyword = ref('')
let planningRequest = 0

const canMaintainProjects = computed(() => userStore.isEventOrganizer && [1, 2].includes(planningEvent.value?.status ?? 0))
const canPlanEvent = computed(() => canEditSchedules.value && [2, 3].includes(planningEvent.value?.status ?? 0))
const selectedPlanningProject = computed(() => planningProjects.value.find(project => project.id === applied.value.sportItemId))
const selectedActiveProject = computed(() => selectedPlanningProject.value?.status === 1 && isOwnProject(selectedPlanningProject.value.id))
function isOwnProject(sportItemId?: number | null) {
  if (!canEditSchedules.value || !sportItemId) return false
  const project = planningProjects.value.find(item => item.id === sportItemId)
  if (!project) return true
  return project.responsibleCoachId === userStore.userInfo?.userId
}
const visiblePlanningProjects = computed(() => {
  const keyword = projectKeyword.value.trim().toLowerCase()
  return planningProjects.value.filter(project => project.name.toLowerCase().includes(keyword))
})
const planningHint = computed(() => {
  if (userStore.isEventOrganizer) {
    return planningEvent.value?.status === 1
      ? '可点击右侧「赛事项目安排」配置项目并指派项目裁判；赛事发布后由各项目裁判安排场次。'
      : '赛事组织者只读督导视图；具体场次编排、开赛与完赛由各项目裁判负责。'
  }
  if (!canPlanEvent.value) return '当前赛事可查阅项目与赛程。'
  if (applied.value.sportItemId && !selectedPlanningProject.value) return '所选项目不在你负责的项目中，请重新选择。'
  if (selectedPlanningProject.value && !selectedActiveProject.value) return '该项目已停用，可查阅已有场次。'
  if (planningProjects.value.length && !selectedPlanningProject.value) return '选择一个本人负责的项目即可新增该项目的赛程。'
  return ''
})

const queryParams = reactive({
  location: '',
  eventId: null as number | null,
  sportItemId: null as number | null
})

const dayGroups = computed(() => {
  const groups = new Map<string, ScheduleRow[]>()
  for (const row of tableData.value) {
    if (!groups.has(row.matchDate)) groups.set(row.matchDate, [])
    groups.get(row.matchDate)?.push(row)
  }
  return Array.from(groups, ([date, schedules]) => ({ date, schedules }))
})

const emptyText = computed(() => {
  if (loadFailed.value) return '赛程加载失败，请重新查询'
  if (selectedDay.value) return `${dayjs(selectedDay.value).format('M月D日')}没有符合条件的赛程`
  if (showingCalendarWeek.value) return '这周没有符合条件的赛程'
  if (usesWorkspace.value && !applied.value.dateRange && !applied.value.location && !applied.value.legacyHistory) {
    return selectedPlanningProject.value ? '该项目暂无赛程' : '本赛事暂无赛程'
  }
  return '没有符合条件的赛程'
})
const scheduleRangeLabel = computed(() => {
  if (selectedDay.value) return '当日赛程'
  if (showingCalendarWeek.value) return calendarWeek.value[0] === weekRange(todayDate)[0] ? '本周赛程' : '所选周赛程'
  if (applied.value.dateRange) return applied.value.dateRange.join(' 至 ')
  return applied.value.legacyHistory ? '历史日期内的赛程' : '不限日期'
})

const dialogVisible = ref(false)
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const editingSchedule = ref<ScheduleRow>()
const dialogTitle = computed(() => editingSchedule.value ? '编辑赛程' : '新增赛程')

const formData = reactive({
  eventId: null as number | null,
  sportItemId: null as number | null,
  scheduleName: '',
  responsibleCoachId: null as number | null,
  roundNo: 1,
  groupNo: '',
  matchDate: '',
  startTime: '',
  endTime: '',
  location: '',
  remark: ''
})

const rules: FormRules = {
  eventId: [{ required: true, message: '请选择所属赛事', trigger: 'change' }],
  sportItemId: [{ required: true, message: '请选择运动项目', trigger: 'change' }],
  matchDate: [{ required: true, message: '请选择比赛日期', trigger: 'change' }],
  startTime: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  endTime: [{ required: true, message: '请选择结束时间', trigger: 'change' }],
  location: [{ required: true, whitespace: true, message: '请输入比赛场地', trigger: 'blur' }]
}

function queryId(value: unknown) {
  const id = typeof value === 'string' ? Number(value) : NaN
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

function readQuery(): ScheduleQuery {
  const query = route.query
  const eventId = queryId(query.eventId)
  const fromDate = queryDate(query.fromDate)
  const toDate = queryDate(query.toDate)
  const size = queryId(query.size)
  const view: View = usesWorkspace.value && query.view === 'agenda' ? 'agenda' : defaultView
  const explicitRange: DateRange | null = fromDate && toDate && fromDate <= toDate ? [fromDate, toDate] : null
  const legacyHistory = !explicitRange && query.period === 'history'
  let dates = explicitRange
  if (!dates && query.period === 'recent') {
    dates = [todayDate, dayjs(todayDate).add(6, 'day').format('YYYY-MM-DD')]
  }
  if (!dates && !legacyHistory && query.period !== 'all') dates = defaultDates(view, eventId)
  return {
    eventId,
    sportItemId: eventId ? queryId(query.sportItemId) : null,
    location: typeof query.location === 'string' ? query.location : '',
    dateRange: dates,
    legacyHistory,
    current: queryId(query.current) || 1,
    size: size && pageSizes.includes(size) ? size : defaultSize,
    view
  }
}

function queryDate(value: unknown) {
  return typeof value === 'string' && dayjs(value).format('YYYY-MM-DD') === value ? value : undefined
}

function weekRange(date: string): DateRange {
  const monday = dayjs(date).locale('zh-cn').startOf('week')
  return [monday.format('YYYY-MM-DD'), monday.add(6, 'day').format('YYYY-MM-DD')]
}

function defaultDates(view: View, eventId: number | null): DateRange | null {
  return view === 'agenda' && !eventId ? weekRange(todayDate) : null
}

watch(applied, (state, previous) => {
  if (route.name !== 'Schedules') return
  const eventChanged = queryParams.eventId !== state.eventId
  queryParams.eventId = state.eventId
  queryParams.sportItemId = state.sportItemId
  queryParams.location = state.location
  dateRange.value = state.dateRange
  if (usesWorkspace.value) {
    if (!previous || previous.eventId !== state.eventId) {
      dialogVisible.value = false
      projectKeyword.value = ''
      tableData.value = []
      total.value = 0
      void loadPlanningEvent(state.eventId)
    }
    if (!state.eventId) {
      ++scheduleRequest
      loading.value = false
      return
    }
  } else if (!previous || eventChanged) {
    if (!eventOptions.value.length || state.eventId && !eventOptions.value.some(event => event.id === state.eventId)) {
      void loadEventOptions(state.eventId)
    }
    void loadFilterProjects()
  }
  void loadData()
}, { immediate: true })

async function loadPlanningEvent(eventId: number | null) {
  const request = ++planningRequest
  planningEvent.value = undefined
  planningProjects.value = []
  planningFailed.value = false
  planningLoading.value = !!eventId
  if (!eventId) return
  try {
    const [event, projects] = await Promise.all([
      get<PlanningEvent>('/events/' + eventId),
      get<PlanningProject[]>('/sport-items/event/' + eventId, { includeInactive: true })
    ])
    if (request === planningRequest) {
      planningEvent.value = event.data
      planningProjects.value = userStore.isCoach
        ? projects.data.filter(project => project.responsibleCoachId === userStore.userInfo?.userId)
        : projects.data
    }
  } catch {
    if (request === planningRequest) planningFailed.value = true
  } finally {
    if (request === planningRequest) planningLoading.value = false
  }
}

function returnToEventPicker() {
  const back = router.options.history.state.back
  if (typeof back === 'string') {
    const previous = router.resolve(back)
    if (previous.name === 'Schedules' && !queryId(previous.query.eventId)) {
      router.back()
      return
    }
  }
  void router.push({ name: 'Schedules' })
}

function selectPlanningProject(sportItemId: number | null) {
  if (sportItemId === applied.value.sportItemId) return
  void updateQuery({ ...applied.value, sportItemId, current: 1 })
}

function openEventProjects(create = false) {
  if (!canMaintainProjects.value || !planningEvent.value) return
  void router.push({ name: 'SportItems', query: {
    eventId: planningEvent.value.id, fromSchedule: '1', create: create ? '1' : undefined
  } })
}

async function loadEventOptions(eventId: number | null) {
  try {
    const res = await get<{ records: ScheduleOption[] }>('/events', { size: 100 })
    eventOptions.value = res.data.records || []
    if (eventId && !eventOptions.value.some(event => event.id === eventId) && queryParams.eventId === eventId) {
      const detail = await get<ScheduleOption>(`/events/${eventId}`)
      if (queryParams.eventId === eventId) eventOptions.value.push(detail.data)
    }
  } catch {
    // 请求错误由全局提示处理
  }
}

async function loadFilterProjects() {
  const eventId = queryParams.eventId
  filterProjectOptions.value = []
  if (!eventId) return
  try {
    const res = await get<ScheduleOption[]>(`/sport-items/event/${eventId}`, { includeInactive: !userStore.isStudent })
    if (queryParams.eventId === eventId) filterProjectOptions.value = res.data
  } catch {
    // 请求错误由全局提示处理
  }
}

function changeFilterEvent() {
  queryParams.sportItemId = null
  void loadFilterProjects()
}

async function loadData() {
  const request = ++scheduleRequest
  const state = applied.value
  loading.value = true
  loadFailed.value = false
  try {
    const res = await get<{ records: ScheduleRow[]; total: number }>('/schedules', {
      eventId: state.eventId,
      sportItemId: state.sportItemId,
      location: state.location || undefined,
      fromDate: state.dateRange?.[0],
      toDate: state.legacyHistory ? dayjs(todayDate).subtract(1, 'day').format('YYYY-MM-DD') : state.dateRange?.[1],
      latestFirst: state.legacyHistory || (!usesWorkspace.value && state.view === 'agenda' && !state.dateRange),
      current: state.current,
      size: state.size
    })
    if (request !== scheduleRequest || route.name !== 'Schedules') return
    const lastPage = Math.max(1, Math.ceil(res.data.total / state.size))
    if (state.current > lastPage) {
      void updateQuery({ ...state, current: lastPage })
      return
    }
    tableData.value = res.data.records
    total.value = res.data.total
  } catch {
    if (request === scheduleRequest) {
      tableData.value = []
      total.value = 0
      loadFailed.value = true
    }
  } finally {
    if (request === scheduleRequest) loading.value = false
  }
}

function search() {
  void updateQuery({
    ...applied.value,
    eventId: queryParams.eventId,
    sportItemId: queryParams.sportItemId,
    location: queryParams.location.trim(),
    dateRange: dateRange.value,
    legacyHistory: false,
    current: 1
  })
}

function updateQuery(state: ScheduleQuery) {
  const to = {
    name: 'Schedules',
    query: {
      eventId: state.eventId ?? undefined,
      sportItemId: state.sportItemId ?? undefined,
      location: state.location || undefined,
      fromDate: state.dateRange?.[0],
      toDate: state.dateRange?.[1],
      period: state.legacyHistory ? 'history' : !state.dateRange && defaultDates(state.view, state.eventId) ? 'all' : undefined,
      current: state.current > 1 ? state.current : undefined,
      size: state.size === defaultSize ? undefined : state.size,
      view: state.view === defaultView ? undefined : state.view
    }
  }
  return router.resolve(to).fullPath === route.fullPath ? loadData() : router.replace(to)
}

function changeView(value: unknown) {
  if (usesWorkspace.value && (value === 'agenda' || value === 'table') && value !== applied.value.view) {
    const state = applied.value
    const dates = state.legacyHistory ? null : state.dateRange || defaultDates(value, state.eventId)
    void updateQuery({ ...state, view: value, dateRange: dates, current: 1 })
  }
}

function changePage(page: number) {
  if (page !== applied.value.current) void updateQuery({ ...applied.value, current: page })
}

function changePageSize(size: number) {
  if (size !== applied.value.size) void updateQuery({ ...applied.value, size, current: 1 })
}

function selectDay(date: string) {
  dateRange.value = [date, date]
  search()
}

function selectWeek(date: string) {
  dateRange.value = weekRange(date)
  search()
}

function moveWeek(days: number) {
  const date = dayjs(selectedDay.value ?? calendarWeek.value[0]).add(days, 'day').format('YYYY-MM-DD')
  if (selectedDay.value) selectDay(date)
  else selectWeek(date)
}

function filterAgendaEvent(eventId: number) {
  void updateQuery({ ...applied.value, eventId, sportItemId: null, current: 1 })
}

function resetQuery() {
  queryParams.location = ''
  if (!usesWorkspace.value) {
    queryParams.eventId = null
    changeFilterEvent()
  }
  dateRange.value = defaultDates(applied.value.view, queryParams.eventId)
  search()
}

function formatDay(date: string) {
  return dayjs(date).locale('zh-cn').format('YYYY年M月D日 dddd')
}

function formatTimeRange(row: ScheduleRow) {
  if (!row.startTime) return '时间待定'
  const start = row.startTime.slice(0, 5)
  return row.endTime ? start + '–' + row.endTime.slice(0, 5) : start
}

function eventLink(eventId: number) {
  return { name: 'EventDetail', params: { id: eventId } }
}

function matchLink(row: ScheduleRow) {
  return { name: 'Matches', query: {
    tab: 'arranged', eventId: row.eventId, sportItemId: row.sportItemId, scheduleId: row.id, roundNo: row.roundNo ?? 1
  } }
}

function matchDialogTitle(row: ScheduleRow) {
  return [row.eventName, row.sportItemName, row.scheduleName].filter(Boolean).join(' · ')
}

function matchActionText(row: ScheduleRow) {
  if (!canEditSchedules.value) return '查看对阵'
  return row.matchesPublished || row.status !== 1 ? '查看对阵' : '编排对阵'
}

function canStartSchedule(row: ScheduleRow) {
  return planningEvent.value?.status === 3 && row.projectActive && (!row.matchRequired || row.matchesPublished)
}

function outsideEventDates(date: Date) {
  const value = dayjs(date).format('YYYY-MM-DD')
  const { startDate, endDate } = planningEvent.value ?? {}
  return Boolean((startDate && value < startDate) || (endDate && value > endDate))
}

function getStatusType(status: number): any {
  const map: Record<number, string> = {
    1: 'info',      // 未开始
    2: 'primary',   // 进行中
    3: 'success',   // 已结束
    4: 'danger'     // 已取消
  }
  return map[status] || 'info'
}

function getStatusName(status: number) {
  const map: Record<number, string> = {
    1: '未开始',
    2: '进行中',
    3: '已结束',
    4: '已取消'
  }
  return map[status] || '未知'
}

async function handleAdd() {
  const event = planningEvent.value
  const project = selectedPlanningProject.value
  if (!canPlanEvent.value || !event || project?.status !== 1) return
  const day = selectedDay.value && !outsideEventDates(dayjs(selectedDay.value).toDate()) ? selectedDay.value : undefined
  const onlyDate = event.startDate === event.endDate ? event.startDate : undefined
  editingSchedule.value = undefined
  Object.assign(formData, {
    eventId: event.id, sportItemId: project.id, scheduleName: '', roundNo: 1,
    groupNo: '', matchDate: day ?? onlyDate ?? '', startTime: '', endTime: '', location: '', remark: ''
  })
  dialogVisible.value = true
}

async function handleEdit(row: ScheduleRow) {
  editingSchedule.value = row
  Object.assign(formData, {
    eventId: row.eventId,
    sportItemId: row.sportItemId,
    scheduleName: row.scheduleName ?? '',
    roundNo: row.roundNo ?? 1,
    groupNo: row.groupNo ?? '',
    matchDate: row.matchDate,
    startTime: row.startTime ?? '',
    endTime: row.endTime ?? '',
    location: row.location ?? '',
    remark: row.remark ?? ''
  })
  dialogVisible.value = true
}

async function handleSubmit() {
  if (!formRef.value || submitLoading.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    if (formData.startTime >= formData.endTime) {
      ElMessage.warning('比赛开始时间必须早于结束时间')
      return
    }
    submitLoading.value = true
    try {
      if (editingSchedule.value) {
        await put(`/schedules/${editingSchedule.value.id}`, formData)
        ElMessage.success('更新成功')
      } else {
        await post('/schedules', formData)
        ElMessage.success('创建成功')
      }
      dialogVisible.value = false
      const state = applied.value
      const outsideRange = state.dateRange && (formData.matchDate < state.dateRange[0] || formData.matchDate > state.dateRange[1])
      const outsideVenue = state.location && !formData.location.toLowerCase().includes(state.location.toLowerCase())
      if (outsideRange || outsideVenue || state.legacyHistory) {
        void updateQuery({ ...state, dateRange: [formData.matchDate, formData.matchDate], location: '', legacyHistory: false, current: 1 })
      } else {
        void loadData()
      }
    } finally {
      submitLoading.value = false
    }
  })
}

async function handleStart(row: ScheduleRow) {
  const confirmed = await ElMessageBox.confirm('确定要开始该场比赛吗？', '开始比赛', { type: 'warning' })
    .then(() => true, () => false)
  if (!confirmed) return
  await post(`/schedules/${row.id}/start`)
  ElMessage.success('比赛已开始')
  loadData()
}

async function handleComplete(row: ScheduleRow) {
  const confirmed = await ElMessageBox.confirm('确定要完成该场比赛吗？', '完成比赛', { type: 'warning' })
    .then(() => true, () => false)
  if (!confirmed) return
  await post(`/schedules/${row.id}/complete`)
  ElMessage.success('比赛已完成')
  loadData()
}

async function handleDelete(row: ScheduleRow) {
  const confirmed = await ElMessageBox.confirm('确定要删除该赛程吗？', '删除赛程', { type: 'warning' })
    .then(() => true, () => false)
  if (!confirmed) return
  await del(`/schedules/${row.id}`)
  ElMessage.success('删除成功')
  loadData()
}
</script>

<style scoped>
.planning-panel {
  margin-bottom: 16px;
}

.planning-event-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 5px 10px;
  margin-top: 6px;
}

.planning-project-heading {
  margin-bottom: 12px;
}

.planning-project-search {
  width: min(260px, 100%);
  margin-bottom: 9px;
}

.planning-projects {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 155px), 1fr));
  gap: 8px;
  max-height: 210px;
  overflow: auto;
  padding: 2px;
}

.planning-project {
  display: grid;
  align-content: start;
  gap: 4px;
  min-width: 0;
  padding: 9px 11px;
  border: 1px solid var(--management-border);
  border-radius: 8px;
  color: var(--management-ink);
  background: #fff;
  text-align: left;
  overflow-wrap: anywhere;
  font: inherit;
  cursor: pointer;
}

.planning-project span {
  color: var(--management-muted);
  font-size: 12px;
}

.planning-project:hover,
.planning-project:focus-visible {
  border-color: #a3c4ee;
}

.planning-project[aria-pressed='true'] {
  border-color: #83ace3;
  color: var(--management-accent);
  background: #eaf3ff;
}

.schedule-reference {
  color: var(--el-text-color-primary);
  overflow-wrap: anywhere;
}

.schedule-calendar { margin-bottom: 18px; }
.calendar-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
}
.calendar-heading { display: flex; align-items: baseline; flex-wrap: wrap; gap: 10px; }
.calendar-days {
  display: grid;
  grid-template-columns: repeat(7, minmax(56px, 1fr));
  gap: 6px;
  overflow-x: auto;
  padding: 2px;
}
.calendar-day {
  display: grid;
  justify-items: center;
  gap: 4px;
  padding: 8px 4px;
  cursor: pointer;
  border: 1px solid var(--el-border-color-light);
  border-radius: var(--el-border-radius-base);
  background: var(--el-fill-color-lighter);
  color: var(--el-text-color-regular);
  font: inherit;
  white-space: nowrap;
}
.calendar-day span { font-size: 12px; }
.calendar-day[aria-current='date'] span { color: var(--el-color-primary); }
.calendar-day:hover, .calendar-day:focus-visible, .calendar-day[aria-pressed='true'] {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary);
}
.calendar-day[aria-pressed='true'] { background: var(--el-color-primary-light-9); }

.event-filter { width: min(240px, 60vw); }
.item-filter { width: min(190px, 60vw); }
.date-filter.el-date-editor { width: min(290px, 65vw); }

.agenda { min-height: 100px; }
.agenda-day + .agenda-day { margin-top: 22px; }
.agenda-day h3 { margin: 0 0 8px; font-size: 16px; }
.agenda-list { margin: 0; padding: 0; list-style: none; }

.agenda-entry {
  display: grid;
  grid-template-columns: minmax(110px, auto) minmax(0, 1fr) minmax(100px, 0.45fr) auto;
  align-items: center;
  gap: 10px 16px;
  padding: 12px 14px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  overflow-wrap: anywhere;
}

.agenda-entry + .agenda-entry { margin-top: 8px; }
.agenda-time { font-weight: 600; font-variant-numeric: tabular-nums; }
.agenda-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 12px; margin-top: 4px; font-size: 13px; }
.agenda-meta, .agenda-location { color: var(--el-text-color-secondary); }
.agenda-action { grid-column: 1 / -1; justify-self: end; }

.management-page .schedule-calendar {
  padding: 13px 14px;
  border: 1px solid var(--management-border);
  border-radius: 10px;
  background: var(--management-soft);
}

.management-page .calendar-heading,
.management-page .agenda-day h3 {
  color: var(--management-ink);
}

.management-page .calendar-days {
  gap: 8px;
}

.management-page .calendar-day {
  background: #fff;
  border-color: var(--management-border);
  border-radius: 9px;
}

.management-page .calendar-day[aria-current='date'] {
  color: var(--management-accent);
  border-color: #a6c8f8;
}

.management-page .calendar-day[aria-pressed='true'] {
  background: #e8f2ff;
  color: var(--management-accent);
  border-color: #79a8e9;
}

.management-page .agenda-day h3 {
  display: flex;
  align-items: center;
  gap: 9px;
  margin: 0;
  padding: 10px 0;
}

.agenda-today {
  border-radius: 99px;
  background: #eaf3ff;
  color: var(--management-accent);
  padding: 2px 8px;
  font-size: 12px;
}

.management-page .agenda-entry {
  grid-template-columns: 112px minmax(0, 1fr) minmax(105px, 0.4fr) auto;
  border-color: var(--management-border);
  border-radius: 9px;
}

.management-page .agenda-time {
  color: var(--management-accent);
}

.management-page .agenda-content > strong {
  color: var(--management-ink);
}

.management-page .agenda-meta,
.management-page .agenda-location {
  color: var(--management-muted);
}

.management-page .agenda-location {
  display: flex;
  align-items: center;
  gap: 5px;
}

.schedule-event-link {
  color: var(--management-accent);
  text-decoration: none;
}

.schedule-event-link:hover,
.schedule-event-link:focus-visible {
  text-decoration: underline;
}

.management-page .agenda-entry .schedule-management-actions {
  padding-top: 8px;
  border-top: 1px solid var(--management-border);
  justify-self: stretch;
  justify-content: flex-end;
}

@media (max-width: 900px) {
  .agenda-entry,
  .management-page .agenda-entry { grid-template-columns: minmax(0, 1fr) auto; }
  .agenda-entry .el-tag { grid-area: 1 / 2; }
  .agenda-content, .agenda-location { grid-column: 1 / -1; }
}
</style>
