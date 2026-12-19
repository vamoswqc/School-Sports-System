<template>
  <div :class="isEmbedded ? 'management-page embedded-pane' : ['page-container', { 'management-page': !userStore.isStudent }]">
    <el-card shadow="never" :class="isEmbedded ? 'embedded-card' : { 'management-panel': !userStore.isStudent }">
      <template v-if="!isEmbedded" #header>
        <div class="schedule-top-header">
          <div class="management-title">
            <span v-if="!userStore.isStudent" class="management-title-icon"><el-icon :size="21"><Calendar /></el-icon></span>
            <div>
              <h1 v-if="!userStore.isStudent">{{ userStore.isEventOrganizer ? '赛程总览' : '赛程查看' }}</h1>
              <span v-else class="student-schedule-title">赛程查看</span>
            </div>
          </div>
          <div class="management-actions schedule-header-controls">
            <el-select
              :model-value="applied.eventId"
              class="schedule-event-select"
              placeholder="筛选赛事（全部赛事）"
              clearable
              filterable
              :loading="loadingEvents"
              @update:model-value="onHeaderEventSelect"
            >
              <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
            <el-button v-if="eventReturnLabel" @click="router.back()">
              <el-icon><ArrowLeft /></el-icon>{{ eventReturnLabel }}
            </el-button>
            <el-radio-group v-if="usesWorkspace" :model-value="applied.view"
              @update:model-value="changeView" aria-label="赛程查看方式">
              <el-radio-button value="agenda">日程</el-radio-button>
              <el-radio-button value="table">表格</el-radio-button>
            </el-radio-group>
            <el-button v-if="userStore.isEventOrganizer && applied.eventId" type="primary" plain
              @click="router.push({ name: 'EventDetail', params: { id: applied.eventId }, query: { tab: 'schedules', sportItemId: applied.sportItemId || undefined } })">
              进入赛事编排
            </el-button>
          </div>
        </div>
      </template>

      <div v-if="isEmbedded && planningEvent" class="embedded-planning-bar" v-loading="planningLoading">
        <div class="embedded-planning-top">
          <div class="management-actions">
            <el-radio-group :model-value="applied.view" @update:model-value="changeView" aria-label="赛程查看方式">
              <el-radio-button value="agenda">日程</el-radio-button>
              <el-radio-button value="table">表格</el-radio-button>
            </el-radio-group>
            <el-input v-if="planningProjects.length > 6" v-model="projectKeyword" class="planning-project-search"
              style="margin-bottom: 0;" aria-label="查找运动项目" placeholder="查找运动项目" clearable />
          </div>
          <div v-if="canPlanEvent" class="management-actions">
            <el-button type="success" plain :disabled="!planningProjects.length" @click="openAutoSchedule">
              一键排赛程
            </el-button>
            <el-button type="primary" plain :disabled="!total" :loading="publicationSaving"
              @click="changeBatchPublication(true)">
              {{ selectedPlanningProject ? '发布本项目' : '发布全部赛程' }}
            </el-button>
            <el-button :disabled="!total" :loading="publicationSaving"
              @click="changeBatchPublication(false)">
              {{ selectedPlanningProject ? '撤回本项目' : '撤回发布' }}
            </el-button>
            <el-button type="primary" :disabled="!selectedActiveProject" @click="handleAdd">
              <el-icon><Plus /></el-icon>新增赛程
            </el-button>
          </div>
        </div>
        <div v-if="planningProjects.length" class="planning-projects" role="group" aria-label="选择要编排的运动项目">
          <button type="button" class="planning-project" :aria-pressed="!applied.sportItemId" @click="selectPlanningProject(null)">
            <strong>全部项目</strong>
            <span>{{ planningProjects.length }} 个项目</span>
          </button>
          <button v-for="project in visiblePlanningProjects" :key="project.id" type="button" class="planning-project"
            :aria-pressed="applied.sportItemId === project.id" @click="selectPlanningProject(project.id)">
            <strong>{{ project.name }}</strong>
            <span>
              {{ project.status !== 1 ? '已停用' : project.participationMode === 'TEAM' ? '团队项目' : '个人项目' }}
              <template v-if="isOwnProject(project.id)"> · 我负责</template>
            </span>
          </button>
        </div>
        <el-empty v-else-if="!planningLoading" :image-size="60" description="本赛事暂无运动项目" />
      </div>

      <div v-if="applied.view === 'agenda'" class="schedule-calendar" aria-label="按日查看赛程">
        <div class="calendar-toolbar">
          <div class="calendar-heading">
            <strong>{{ calendarTitle }}</strong>
            <el-button v-if="!showingCalendarWeek" type="primary" link @click="selectWeek(calendarWeek[0])">查看整周</el-button>
            <el-button v-if="applied.dateRange" type="primary" link @click="clearDateRange">查看全部日期</el-button>
          </div>
          <el-button-group aria-label="切换赛程日期">
            <el-button size="small" @click="moveWeek(-7)">上一周</el-button>
            <el-button size="small" @click="selectDay(todayDate)">回到今天</el-button>
            <el-button size="small" @click="moveWeek(7)">下一周</el-button>
          </el-button-group>
        </div>
        <div class="calendar-days" role="group" aria-label="选择比赛日期">
          <button v-for="day in calendarDays" :key="day.date"
            :class="['calendar-day', { 'has-schedule': day.count > 0 }]" type="button"
            :aria-label="`${day.date} ${day.label}${day.count ? `，${day.count} 场赛程` : '，暂无赛程'}`"
            :aria-pressed="selectedDay === day.date"
            :aria-current="day.date === todayDate ? 'date' : undefined"
            @click="selectDay(day.date)">
            <span class="calendar-day-label">{{ day.label }}</span>
            <strong class="calendar-day-date">{{ day.shortDate }}</strong>
            <span v-if="day.count > 0" class="calendar-day-badge">
              <i class="calendar-day-dot" aria-hidden="true"></i>{{ day.count }} 场
            </span>
            <span v-else class="calendar-day-empty">—</span>
          </button>
        </div>
      </div>
      <el-form :inline="userStore.isStudent" :label-position="userStore.isStudent ? 'right' : 'top'"
        :class="userStore.isStudent ? 'search-form' : 'management-filters'" @submit.prevent="search">
        <el-form-item label="日期范围" :class="{ 'management-date-range': !userStore.isStudent }">
          <el-date-picker v-model="dateRange" class="date-filter" type="daterange" value-format="YYYY-MM-DD"
            start-placeholder="起始日期不限" end-placeholder="截止日期不限" />
        </el-form-item>
        <el-form-item label="场地">
          <el-input v-model="queryParams.location" placeholder="输入场地名称" clearable />
        </el-form-item>
        <el-form-item v-if="!isEmbedded && userStore.isProjectResponsible" label="筛选范围">
          <el-switch v-model="onlyMine" active-text="只看我负责的项目" @change="search" />
        </el-form-item>
        <el-form-item v-if="userStore.isStudent">
          <el-switch v-model="onlyMyEnrolled" active-text="只看我报名的项目" />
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
        <span class="management-meta" aria-live="polite">
          {{ loading ? '加载中' : `共 ${total} 场赛程` }}
        </span>
      </div>

      <div v-if="applied.view === 'agenda'" v-loading="loading" class="agenda">
        <section v-for="group in dayGroups" :key="group.date" class="agenda-day">
          <h3>
            {{ formatDay(group.date) }}
            <span v-if="!userStore.isStudent && group.date === todayDate" class="agenda-today">今天</span>
          </h3>
          <ul class="agenda-list">
            <li v-for="row in group.schedules" :key="row.id" class="agenda-entry" :class="`agenda-entry--s${row.status}`">
              <span class="agenda-time">{{ formatTimeRange(row) }}</span>
              <div class="agenda-content">
                <strong>{{ row.sportItemName || '运动项目' }}<template v-if="row.scheduleName"> · {{ row.scheduleName }}</template></strong>
                <div class="agenda-meta">
                  <RouterLink v-if="!isEmbedded && row.eventName" class="schedule-event-link" :to="eventLink(row.eventId)">
                    {{ row.eventName }}
                  </RouterLink>
                  <span v-if="row.responsibleCoachName">项目负责人：{{ row.responsibleCoachName }}</span>
                  <span v-if="row.referee">执裁裁判：{{ row.referee }}</span>
                  <span v-if="row.roundNo">第 {{ row.roundNo }} 轮</span>
                  <span v-if="row.groupNo">{{ row.groupNo }}</span>
                </div>
              </div>
              <div class="agenda-location">
                <el-icon v-if="!userStore.isStudent"><Location /></el-icon>{{ row.location || '场地待定' }}
              </div>
              <div class="agenda-tags">
                <el-tag v-if="usesWorkspace && row.status === 1" class="management-status"
                  :type="row.published ? 'success' : 'warning'" round disable-transitions>
                  {{ row.published ? '已发布' : '草稿' }}
                </el-tag>
                <el-tag :class="{ 'management-status': !userStore.isStudent }" :type="getStatusType(row.status)"
                  :round="!userStore.isStudent" :disable-transitions="!userStore.isStudent">{{ getStatusName(row.status) }}</el-tag>
              </div>
              <StudentScheduleAction v-if="userStore.isStudent" class="agenda-action"
                :schedule="row" :publication="publicationFor(row)" />
              <div v-if="!usesWorkspace && row.matchesPublished && row.status !== 4" class="agenda-action">
                <PublishedMatchList :schedule-id="row.id" :title="matchDialogTitle(row)" />
              </div>
              <div v-if="usesWorkspace && !row.matchRequired && row.status !== 4" class="agenda-action">
                <ScheduleParticipantsDialog :schedule-id="row.id" :title="matchDialogTitle(row)"
                  :status="row.status" :can-score="false" @saved="loadData" />
              </div>
              <div v-if="usesWorkspace && row.matchRequired && row.status !== 4" class="agenda-action management-actions">
                <RouterLink v-if="userStore.isEventOrganizer || isOwnProject(row.sportItemId)" class="schedule-event-link"
                  :to="matchLink(row)">{{ matchActionText(row) }}</RouterLink>
                <PublishedMatchList v-else-if="row.matchesPublished" :schedule-id="row.id" :title="matchDialogTitle(row)" />
              </div>
              <div v-if="usesWorkspace && userStore.isEventOrganizer && !isEmbedded" class="agenda-action">
                <RouterLink class="schedule-event-link"
                  :to="{ name: 'EventDetail', params: { id: row.eventId }, query: { tab: 'schedules', sportItemId: row.sportItemId } }">
                  进入赛事编排
                </RouterLink>
              </div>
              <ScheduleManagementActions v-if="canPlanEvent"
                class="agenda-action" :status="row.status" :published="row.published"
                :can-manage="canPlanEvent" :can-control="false"
                :can-start="false" :can-edit="row.projectActive"
                @edit="handleEdit(row)" @publish="changeSinglePublication(row, true)"
                @unpublish="changeSinglePublication(row, false)" @start="handleStart(row)"
                @complete="handleComplete(row)" @remove="handleDelete(row)" />
            </li>
          </ul>
        </section>
        <el-empty v-if="!loading && !displayRows.length" :image-size="!userStore.isStudent ? 78 : undefined" :description="emptyText">
          <el-button v-if="loadFailed && !userStore.isStudent" @click="loadData">重试</el-button>
        </el-empty>
      </div>
      <el-table v-else class="management-table" :data="displayRows" v-loading="loading">
        <el-table-column prop="sportItemName" label="项目与场次" min-width="176">
          <template #default="{ row }">
            <strong>{{ row.sportItemName || '运动项目' }}</strong>
            <div class="management-meta">
              <span v-if="!isEmbedded && row.eventName">{{ row.eventName }} · </span>
              {{ [row.scheduleName, row.roundNo ? '第 ' + row.roundNo + ' 轮' : '', row.groupNo].filter(Boolean).join(' · ') }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="比赛时间" width="132">
          <template #default="{ row }">
            <time>{{ row.matchDate }}</time>
            <div class="management-meta">{{ formatTimeRange(row) }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="赛程状态" width="136">
          <template #default="{ row }">
            <div class="agenda-tags">
              <el-tag v-if="usesWorkspace" class="management-status" :type="row.published ? 'success' : 'warning'" round disable-transitions>
                {{ row.published ? '已发布' : '草稿' }}
              </el-tag>
              <el-tag class="management-status" :type="getStatusType(row.status)" round disable-transitions>{{ getStatusName(row.status) }}</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="location" label="场地" min-width="110" show-overflow-tooltip>
          <template #default="{ row }">{{ row.location || '场地待定' }}</template>
        </el-table-column>
        <el-table-column prop="referee" label="执裁裁判" min-width="110">
          <template #default="{ row }">{{ row.referee || '待分配' }}</template>
        </el-table-column>
        <el-table-column prop="responsibleCoachName" label="项目负责人" min-width="120">
          <template #default="{ row }">{{ row.responsibleCoachName || '未指派' }}</template>
        </el-table-column>
        <el-table-column v-if="usesWorkspace" label="操作" width="235">
          <template #default="{ row }">
            <template v-if="row.matchRequired && row.status !== 4">
              <RouterLink v-if="userStore.isEventOrganizer || isOwnProject(row.sportItemId)" class="schedule-event-link"
                :to="matchLink(row)">{{ matchActionText(row) }}</RouterLink>
              <PublishedMatchList v-else-if="row.matchesPublished" :schedule-id="row.id" :title="matchDialogTitle(row)" />
            </template>
            <ScheduleParticipantsDialog v-else-if="!row.matchRequired && row.status !== 4"
              :schedule-id="row.id" :title="matchDialogTitle(row)"
              :status="row.status" :can-score="false" @saved="loadData" />
            <RouterLink v-if="userStore.isEventOrganizer && !isEmbedded" class="schedule-event-link" style="margin-left: 8px;"
              :to="{ name: 'EventDetail', params: { id: row.eventId }, query: { tab: 'schedules', sportItemId: row.sportItemId } }">
              去编排
            </RouterLink>
            <ScheduleManagementActions v-if="canPlanEvent"
              :status="row.status" :published="row.published"
              :can-manage="canPlanEvent" :can-control="false"
              :can-start="false" :can-edit="row.projectActive"
              @edit="handleEdit(row)" @publish="changeSinglePublication(row, true)"
              @unpublish="changeSinglePublication(row, false)" @start="handleStart(row)"
              @complete="handleComplete(row)" @remove="handleDelete(row)" />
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

    <!-- 新增/编辑弹窗（仅赛事组织者） -->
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
        <el-form-item label="执裁裁判（体育学院/体育部教师）" class="management-editor-wide">
          <el-select v-model="formData.refereeId" clearable filterable placeholder="自动或手动选择本场执裁教师" style="width: 100%">
            <el-option v-for="coach in peCoachOptions" :key="coach.id" :value="coach.id"
              :label="`${coach.name}（${coach.username}）${coach.college ? ' · ' + coach.college : ''}`" />
          </el-select>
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

    <!-- 一键排赛程弹窗（仅赛事组织者） -->
    <el-dialog v-if="canEditSchedules" v-model="autoDialogVisible" title="一键统筹排赛程" width="min(560px, 94vw)" destroy-on-close>
      <el-alert type="info" :closable="false" show-icon class="mb-10"
        title="仅在赛事报名截止且无待审核报名时可执行"
        description="系统按项目赛制生成草稿赛程：同一时段内，场地、执裁裁判和参赛者均不冲突的场次可并行开赛，任一冲突都不会排入。淘汰赛按签位处理轮空并生成首轮对阵，后续轮次由组织者继续编排。" />
      <el-form :model="autoForm" label-width="120px">
        <el-form-item label="每场时长(分钟)">
          <el-input-number v-model="autoForm.slotMinutes" :min="20" :max="180" :step="5" />
        </el-form-item>
        <el-form-item label="场间间隔(分钟)">
          <el-input-number v-model="autoForm.breakMinutes" :min="0" :max="60" :step="5" />
        </el-form-item>
        <el-form-item label="每日排程时段">
          <el-time-picker v-model="autoForm.dayStart" format="HH:mm" value-format="HH:mm" style="width: 120px" />
          <span style="margin: 0 8px">至</span>
          <el-time-picker v-model="autoForm.dayEnd" format="HH:mm" value-format="HH:mm" style="width: 120px" />
        </el-form-item>
        <el-form-item label="覆盖已有草稿">
          <el-switch v-model="autoForm.overwriteDrafts" />
          <span class="management-meta" style="margin-left: 10px">仅替换未发布且未开赛的草稿赛程，保留已发布场次</span>
        </el-form-item>
      </el-form>
      <div v-if="autoResult" class="auto-result-box">
        <el-alert type="success" :closable="false" show-icon
          :title="`已排程 ${autoResult.scheduledItems} 个项目，生成 ${autoResult.schedulesCreated} 场赛程草稿、${autoResult.matchesCreated} 组对阵`" />
        <div v-if="autoResult.warnings.length" class="mt-10">
          <strong>提示与微调建议：</strong>
          <ul><li v-for="w in autoResult.warnings" :key="w">{{ w }}</li></ul>
        </div>
        <div v-if="autoResult.skippedItems.length" class="mt-10">
          <strong>未自动排程项目：</strong>
          <ul><li v-for="s in autoResult.skippedItems" :key="s.sportItemId">{{ s.sportItemName }}：{{ s.reason }}</li></ul>
        </div>
      </div>
      <template #footer>
        <el-button @click="autoDialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="autoLoading" @click="submitAutoSchedule">开始自动编排</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import { ArrowLeft, Calendar, Location } from '@element-plus/icons-vue'
import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import { useUserStore } from '@/stores/user'
import { get, post, put, del } from '@/utils/request'
import ScheduleManagementActions from './ScheduleManagementActions.vue'
import ScheduleParticipantsDialog from './ScheduleParticipantsDialog.vue'
import PublishedMatchList from './PublishedMatchList.vue'
import { type PlanningEvent } from './planningEvent'
import { useProjectPublication } from './useProjectPublication'

const props = defineProps<{ embeddedEventId?: number; eventStatus?: number; active?: boolean }>()
const isEmbedded = computed(() => !!props.embeddedEventId)

const userStore = useUserStore()
const route = useRoute()
const router = useRouter()
const publicationFor = useProjectPublication()
type View = 'agenda' | 'table'
type DateRange = [string, string]
type ScheduleOption = { id: number; name: string; status?: number; participationScope?: string; sportItemCount?: number; startDate?: string; location?: string; participationMode?: string }
type PlanningProject = ScheduleOption & { status: number; participationMode?: string; responsibleCoachId?: number | null }
type ScheduleRow = {
  id: number
  eventId: number
  sportItemId: number
  responsibleCoachId?: number | null
  responsibleCoachName?: string
  referee?: string
  refereeId?: number | null
  projectActive: boolean
  matchRequired: boolean
  published: boolean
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
type PeCoach = { id: number; name: string; username: string; college?: string }
type AutoScheduleResult = {
  schedulesCreated: number
  matchesCreated: number
  scheduledItems: number
  skippedItems: { sportItemId: number; sportItemName: string; reason: string }[]
  warnings: string[]
}
type ScheduleQuery = {
  eventId: number | null
  sportItemId: number | null
  location: string
  dateRange: DateRange | null
  legacyHistory: boolean
  onlyMine: boolean
  current: number
  size: number
  view: View
}

const canEditSchedules = computed(() => userStore.isEventOrganizer)
const usesWorkspace = computed(() => userStore.isStaff)
const defaultView: View = 'agenda'
const defaultSize = usesWorkspace.value ? 10 : 20
const pageSizes = [10, 20, 50, 100]
const dateRange = ref<DateRange | null>(null)
const todayDate = dayjs().format('YYYY-MM-DD')
const onlyMine = ref(false)
const onlyMyEnrolled = ref(false)
const enrolledProjectKeys = ref<Set<string>>(new Set())
const embeddedState = reactive<ScheduleQuery>({
  eventId: props.embeddedEventId ?? null,
  sportItemId: queryId(route.query.sportItemId),
  location: '',
  dateRange: null,
  legacyHistory: false,
  onlyMine: false,
  current: 1,
  size: defaultSize,
  view: 'agenda'
})
const applied = computed<ScheduleQuery>(() => (isEmbedded.value ? { ...embeddedState } : readQuery()))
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
const calendarWeek = computed(() => {
  const anchor = applied.value.dateRange?.[0]
    ?? (isEmbedded.value ? (dayGroups.value[0]?.date ?? planningEvent.value?.startDate ?? todayDate) : todayDate)
  return weekRange(anchor)
})
const showingCalendarWeek = computed(() => applied.value.dateRange?.[0] === calendarWeek.value[0]
  && applied.value.dateRange?.[1] === calendarWeek.value[1])
const calendarStart = computed(() => dayjs(calendarWeek.value[0]).locale('zh-cn'))
const calendarTitle = computed(() => {
  const end = dayjs(calendarWeek.value[1])
  const endFormat = end.year() === calendarStart.value.year() ? 'M月D日' : 'YYYY年M月D日'
  return `${calendarStart.value.format('YYYY年M月D日')} – ${end.format(endFormat)}`
})
const weekSchedules = ref<ScheduleRow[]>([])
let weekSummaryRequest = 0
const weekScheduleCounts = computed(() => {
  const counts = new Map<string, number>()
  for (const row of filterDisplayRows(weekSchedules.value)) {
    counts.set(row.matchDate, (counts.get(row.matchDate) ?? 0) + 1)
  }
  return counts
})
const calendarDays = computed(() => Array.from({ length: 7 }, (_, index) => {
  const day = calendarStart.value.add(index, 'day')
  const date = day.format('YYYY-MM-DD')
  return {
    date,
    label: date === todayDate ? '今天' : day.format('ddd'),
    shortDate: day.format('M/D'),
    count: weekScheduleCounts.value.get(date) ?? 0
  }
}))
let scheduleRequest = 0
const loading = ref(false)
const loadFailed = ref(false)
const tableData = ref<ScheduleRow[]>([])
const total = ref(0)
const eventOptions = ref<ScheduleOption[]>([])
const loadingEvents = ref(false)
const filterProjectOptions = ref<ScheduleOption[]>([])
const planningEvent = ref<PlanningEvent>()
const planningProjects = ref<PlanningProject[]>([])
const planningLoading = ref(false)
const planningFailed = ref(false)
const projectKeyword = ref('')
let planningRequest = 0

const canPlanEvent = computed(() =>
  isEmbedded.value && canEditSchedules.value && [2, 3].includes(props.eventStatus ?? planningEvent.value?.status ?? 0)
)
const selectedPlanningProject = computed(() => planningProjects.value.find(project => project.id === applied.value.sportItemId))
const selectedActiveProject = computed(() => selectedPlanningProject.value?.status === 1)
function isOwnProject(sportItemId?: number | null) {
  if (!userStore.isCoach || !sportItemId) return false
  return userStore.managesProject(sportItemId)
}
const visiblePlanningProjects = computed(() => {
  const keyword = projectKeyword.value.trim().toLowerCase()
  return planningProjects.value.filter(project => project.name.toLowerCase().includes(keyword))
})

const queryParams = reactive({
  location: '',
  eventId: null as number | null,
  sportItemId: null as number | null
})

function filterDisplayRows(rows: ScheduleRow[]) {
  if (userStore.isStudent && onlyMyEnrolled.value) {
    return rows.filter(row => enrolledProjectKeys.value.has(`${row.eventId}:${row.sportItemId}`))
  }
  return rows
}

const displayRows = computed(() => filterDisplayRows(tableData.value))

const dayGroups = computed(() => {
  const groups = new Map<string, ScheduleRow[]>()
  for (const row of displayRows.value) {
    if (!groups.has(row.matchDate)) groups.set(row.matchDate, [])
    groups.get(row.matchDate)?.push(row)
  }
  return Array.from(groups, ([date, schedules]) => ({ date, schedules }))
})

const emptyText = computed(() => {
  if (loadFailed.value) return '赛程加载失败，请重新查询'
  if (applied.value.onlyMine) return '当前筛选范围内暂无我负责项目的赛程'
  if (onlyMyEnrolled.value) return '当前筛选范围内暂无我报名项目的赛程'
  if (selectedDay.value) return `${dayjs(selectedDay.value).format('M月D日')}没有符合条件的赛程`
  if (showingCalendarWeek.value) return '这周没有符合条件的赛程'
  if (isEmbedded.value && !applied.value.dateRange && !applied.value.location && !applied.value.legacyHistory) {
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
const peCoachOptions = ref<PeCoach[]>([])
const publicationSaving = ref(false)
const autoDialogVisible = ref(false)
const autoLoading = ref(false)
const autoResult = ref<AutoScheduleResult | null>(null)
const autoForm = reactive({
  slotMinutes: 45,
  breakMinutes: 15,
  dayStart: '08:30',
  dayEnd: '18:00',
  overwriteDrafts: true
})

const formData = reactive({
  eventId: null as number | null,
  sportItemId: null as number | null,
  scheduleName: '',
  refereeId: null as number | null,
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
  const view: View = usesWorkspace.value && query.view === 'table' ? 'table' : defaultView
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
    onlyMine: query.onlyMine === '1' || query.onlyMine === 'true',
    current: queryId(query.current) || 1,
    size: size && pageSizes.includes(size) ? size : defaultSize,
    view
  }
}

onMounted(async () => {
  if (userStore.isStudent) {
    try {
      const res = await get<{ eventId: number; sportItemId: number; status: string }[]>('/registrations/my')
      const keys = new Set<string>()
      for (const r of (res.data || [])) {
        if (r.status === 'APPROVED') keys.add(`${r.eventId}:${r.sportItemId}`)
      }
      enrolledProjectKeys.value = keys
    } catch {
      // ignore
    }
  }
})

watch(() => props.embeddedEventId, id => {
  if (!id) return
  embeddedState.eventId = id
  embeddedState.sportItemId = queryId(route.query.sportItemId)
  embeddedState.current = 1
  void loadPlanningEvent(id)
  void loadData()
})

// 工作台切回本标签时保留日期、场地筛选，只刷新项目与赛程数据
watch(() => props.active, active => {
  if (!active || !props.embeddedEventId) return
  void loadPlanningEvent(props.embeddedEventId)
  void loadData()
})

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
  if (isEmbedded.value) {
    queryParams.eventId = props.embeddedEventId ?? null
    queryParams.sportItemId = state.sportItemId
    queryParams.location = state.location
    dateRange.value = state.dateRange
    if (!previous || previous.eventId !== state.eventId) {
      dialogVisible.value = false
      projectKeyword.value = ''
      void loadPlanningEvent(state.eventId)
    }
    void loadData()
    return
  }
  if (route.name !== 'Schedules') return
  const eventChanged = queryParams.eventId !== state.eventId
  queryParams.eventId = state.eventId
  queryParams.sportItemId = state.sportItemId
  queryParams.location = state.location
  onlyMine.value = state.onlyMine
  dateRange.value = state.dateRange
  if (!previous || eventChanged) {
    if (!eventOptions.value.length || (state.eventId && !eventOptions.value.some(event => event.id === state.eventId))) {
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
      planningProjects.value = projects.data
    }
  } catch {
    if (request === planningRequest) planningFailed.value = true
  } finally {
    if (request === planningRequest) planningLoading.value = false
  }
}

function selectPlanningProject(sportItemId: number | null) {
  if (sportItemId === applied.value.sportItemId) return
  void updateQuery({ ...applied.value, sportItemId, current: 1 })
}

async function loadEventOptions(eventId: number | null) {
  loadingEvents.value = true
  try {
    const res = await get<{ records: ScheduleOption[] }>('/events', { size: 100 })
    eventOptions.value = res.data.records || []
    if (eventId && !eventOptions.value.some(event => event.id === eventId) && queryParams.eventId === eventId) {
      const detail = await get<ScheduleOption>(`/events/${eventId}`)
      if (queryParams.eventId === eventId) eventOptions.value.push(detail.data)
    }
  } catch {
    // 请求错误由全局提示处理
  } finally {
    loadingEvents.value = false
  }
}

async function loadFilterProjects() {
  const eventId = queryParams.eventId
  filterProjectOptions.value = []
  if (!eventId) return
  try {
    const res = await get<ScheduleOption[]>(`/sport-items/event/${eventId}`, { includeInactive: !userStore.isStudent })
    if (queryParams.eventId === eventId) {
      filterProjectOptions.value = res.data || []
    }
  } catch {
    // 请求错误由全局提示处理
  }
}

function onHeaderEventSelect(val: number | string | null | undefined) {
  const eventId = typeof val === 'number' && val > 0 ? val : null
  queryParams.eventId = eventId
  queryParams.sportItemId = null
  void updateQuery({
    ...applied.value,
    eventId,
    sportItemId: null,
    dateRange: eventId ? null : defaultDates(applied.value.view, null),
    current: 1
  })
}

function changeFilterEvent() {
  queryParams.sportItemId = null
  void loadFilterProjects()
}

watch(calendarWeek, () => {
  if (applied.value.view === 'agenda') void loadWeekSummary()
})

async function loadWeekSummary() {
  if (applied.value.view !== 'agenda') return
  const request = ++weekSummaryRequest
  if (showingCalendarWeek.value && !loadFailed.value && total.value <= tableData.value.length) {
    weekSchedules.value = tableData.value
    return
  }
  const state = applied.value
  try {
    const res = await get<{ records: ScheduleRow[]; total: number }>('/schedules', {
      eventId: state.eventId,
      sportItemId: state.sportItemId,
      location: state.location || undefined,
      fromDate: calendarWeek.value[0],
      toDate: calendarWeek.value[1],
      onlyMine: state.onlyMine || undefined,
      current: 1,
      size: 200
    })
    if (request !== weekSummaryRequest || (!isEmbedded.value && route.name !== 'Schedules')) return
    weekSchedules.value = res.data.records || []
  } catch {
    if (request === weekSummaryRequest) weekSchedules.value = []
  }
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
      onlyMine: state.onlyMine || undefined,
      current: state.current,
      size: state.size
    })
    if (request !== scheduleRequest || (!isEmbedded.value && route.name !== 'Schedules')) return
    const lastPage = Math.max(1, Math.ceil(res.data.total / state.size))
    if (state.current > lastPage) {
      void updateQuery({ ...state, current: lastPage })
      return
    }
    tableData.value = res.data.records
    total.value = res.data.total
    void loadWeekSummary()
  } catch {
    if (request === scheduleRequest) {
      tableData.value = []
      total.value = 0
      weekSchedules.value = []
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
    onlyMine: onlyMine.value,
    current: 1
  })
}

function updateQuery(state: ScheduleQuery) {
  if (isEmbedded.value) {
    Object.assign(embeddedState, state)
    return Promise.resolve()
  }
  const to = {
    name: 'Schedules',
    query: {
      eventId: state.eventId ?? undefined,
      sportItemId: state.sportItemId ?? undefined,
      location: state.location || undefined,
      fromDate: state.dateRange?.[0],
      toDate: state.dateRange?.[1],
      period: state.legacyHistory ? 'history' : !state.dateRange && defaultDates(state.view, state.eventId) ? 'all' : undefined,
      onlyMine: state.onlyMine ? '1' : undefined,
      current: state.current > 1 ? state.current : undefined,
      size: state.size === defaultSize ? undefined : state.size,
      view: state.view === defaultView ? undefined : state.view
    }
  }
  return router.resolve(to).fullPath === route.fullPath ? loadData() : router.replace(to)
}

function clearDateRange() {
  dateRange.value = null
  search()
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

function resetQuery() {
  queryParams.location = ''
  onlyMine.value = false
  onlyMyEnrolled.value = false
  if (!isEmbedded.value) {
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
  if (userStore.isEventOrganizer) {
    return { name: 'EventDetail', params: { id: row.eventId }, query: {
      tab: 'matches', sportItemId: row.sportItemId, scheduleId: row.id, roundNo: row.roundNo ?? 1
    } }
  }
  return { name: 'Results', query: {
    tab: 'matches', eventId: row.eventId, sportItemId: row.sportItemId, scheduleId: row.id
  } }
}

function matchDialogTitle(row: ScheduleRow) {
  return [row.eventName, row.sportItemName, row.scheduleName].filter(Boolean).join(' · ')
}

function matchActionText(row: ScheduleRow) {
  const locked = isEmbedded.value && [4, 5].includes(props.eventStatus ?? planningEvent.value?.status ?? 0)
  if (locked) return '查看对阵'
  if (!userStore.isEventOrganizer) return row.matchesPublished && row.status !== 3 ? '去成绩管理录分' : '查看对阵'
  return row.matchesPublished || row.status !== 1 ? '查看对阵' : '编排对阵'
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

async function ensurePeCoaches() {
  if (!userStore.isEventOrganizer || peCoachOptions.value.length) return
  try {
    peCoachOptions.value = (await get<PeCoach[]>('/schedules/coaches')).data || []
  } catch {
    // 错误由全局提示处理
  }
}

async function handleAdd() {
  const event = planningEvent.value
  const project = selectedPlanningProject.value
  if (!canPlanEvent.value || !event || project?.status !== 1) return
  await ensurePeCoaches()
  const day = selectedDay.value && !outsideEventDates(dayjs(selectedDay.value).toDate()) ? selectedDay.value : undefined
  const onlyDate = event.startDate === event.endDate ? event.startDate : undefined
  editingSchedule.value = undefined
  Object.assign(formData, {
    eventId: event.id, sportItemId: project.id, scheduleName: '', refereeId: null, roundNo: 1,
    groupNo: '', matchDate: day ?? onlyDate ?? '', startTime: '', endTime: '', location: '', remark: ''
  })
  dialogVisible.value = true
}

async function handleEdit(row: ScheduleRow) {
  await ensurePeCoaches()
  editingSchedule.value = row
  Object.assign(formData, {
    eventId: row.eventId,
    sportItemId: row.sportItemId,
    scheduleName: row.scheduleName ?? '',
    refereeId: row.refereeId ?? null,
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

function openAutoSchedule() {
  if (!planningEvent.value) return
  autoResult.value = null
  autoDialogVisible.value = true
}

async function submitAutoSchedule() {
  if (!planningEvent.value || autoLoading.value) return
  autoLoading.value = true
  try {
    const res = await post<AutoScheduleResult>('/schedules/auto-arrange', {
      eventId: planningEvent.value.id,
      slotMinutes: autoForm.slotMinutes,
      breakMinutes: autoForm.breakMinutes,
      dayStart: autoForm.dayStart,
      dayEnd: autoForm.dayEnd,
      overwriteDrafts: autoForm.overwriteDrafts
    })
    autoResult.value = res.data
    ElMessage.success(`自动编排完成，生成 ${res.data.schedulesCreated} 场赛程草稿`)
    await loadData()
  } catch {
    // 接口错误由全局提示处理
  } finally {
    autoLoading.value = false
  }
}

async function changeBatchPublication(published: boolean) {
  if (!planningEvent.value || publicationSaving.value) return
  const scopeName = selectedPlanningProject.value ? `项目「${selectedPlanningProject.value.name}」` : `赛事「${planningEvent.value.name}」全部`
  const action = published ? '发布' : '撤回发布'
  const confirmed = await ElMessageBox.confirm(`确定${action}${scopeName}的赛程吗？`, `${action}赛程`, { type: 'warning' })
    .then(() => true, () => false)
  if (!confirmed) return
  publicationSaving.value = true
  try {
    await put('/schedules/publication', null, {
      params: {
        eventId: planningEvent.value.id,
        sportItemId: selectedPlanningProject.value?.id,
        published
      }
    })
    ElMessage.success(`已${action}赛程`)
    await loadData()
  } finally {
    publicationSaving.value = false
  }
}

async function changeSinglePublication(row: ScheduleRow, published: boolean) {
  if (publicationSaving.value) return
  const action = published ? '发布' : '撤回发布'
  const confirmed = await ElMessageBox.confirm(`确定${action}「${row.sportItemName || ''} · ${row.scheduleName || '该场次'}」吗？`, `${action}赛程`, { type: 'warning' })
    .then(() => true, () => false)
  if (!confirmed) return
  publicationSaving.value = true
  try {
    await put('/schedules/publication', null, {
      params: { eventId: row.eventId, scheduleId: row.id, published }
    })
    ElMessage.success(`已${action}赛程`)
    await loadData()
  } finally {
    publicationSaving.value = false
  }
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

.embedded-card {
  border: 0;
  background: transparent;
}

.embedded-card :deep(> .el-card__body) {
  padding: 4px 0 0;
}

.embedded-planning-bar {
  display: grid;
  gap: 12px;
  margin-bottom: 16px;
}

.embedded-planning-top {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: center;
  gap: 10px 14px;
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
  border-color: #a6cdbf;
}

.planning-project[aria-pressed='true'] {
  border-color: #8abda8;
  color: var(--management-accent);
  background: #eaf4f2;
}

.schedule-reference {
  color: var(--el-text-color-primary);
  overflow-wrap: anywhere;
}

.agenda-tags {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.auto-result-box {
  margin-top: 12px;
  font-size: 13px;
}

.auto-result-box ul {
  margin: 6px 0 0;
  padding-left: 18px;
  color: var(--el-text-color-regular);
}

.schedule-calendar {
  margin-bottom: 18px;
  padding: 14px 14px 12px;
  border: 1px solid var(--app-border);
  border-radius: 12px;
  background: linear-gradient(180deg, #f6f8f9 0%, #fbfcfc 100%);
}

.calendar-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.calendar-heading { display: flex; align-items: baseline; flex-wrap: wrap; gap: 10px; }
.calendar-heading strong { color: var(--app-ink); font-size: 16px; font-weight: 600; letter-spacing: .1px; }

.calendar-days {
  display: grid;
  grid-template-columns: repeat(7, minmax(56px, 1fr));
  gap: 8px;
  overflow-x: auto;
  padding: 2px 2px 5px;
  scroll-snap-type: x proximity;
  scroll-padding: 2px;
  scrollbar-width: thin;
  scrollbar-color: #afc1cb transparent;
}

.calendar-day {
  scroll-snap-align: start;
  display: grid;
  justify-items: center;
  gap: 5px;
  padding: 11px 6px 9px;
  cursor: pointer;
  border: 1px solid var(--el-border-color-light);
  border-radius: 10px;
  background: #fff;
  color: var(--el-text-color-secondary);
  font: inherit;
  white-space: nowrap;
  transition: background-color .16s ease, border-color .16s ease, color .16s ease, box-shadow .16s ease, transform .16s ease;
}

.calendar-day-label { color: var(--app-muted); font-size: 12px; letter-spacing: .3px; }
.calendar-day-date { font-size: 15px; line-height: 1.2; font-variant-numeric: tabular-nums; }

.calendar-day-badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 7px;
  border-radius: 99px;
  background: #eaf1f6;
  color: #2c6386;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.35;
}

.calendar-day-dot { width: 6px; height: 6px; border-radius: 50%; background: #356d9a; }
.calendar-day-empty { font-size: 12px; line-height: 1.4; color: var(--el-text-color-placeholder); }

.calendar-day.has-schedule {
  background: linear-gradient(180deg, #f4f8fb 0%, #e8f0f6 100%);
  border-color: #b8cedb;
  color: #254b5f;
  box-shadow: 0 2px 6px rgb(37 77 97 / 8%);
}

.calendar-day.has-schedule .calendar-day-label { color: #356d9a; font-weight: 500; }
.calendar-day[aria-current='date']:not([aria-pressed='true']) { border-color: #d8bd81; }
.calendar-day[aria-current='date']:not([aria-pressed='true']) .calendar-day-label { color: #8a641a; font-weight: 600; }
.calendar-day:hover, .calendar-day:focus-visible { color: #274d60; border-color: #8ea9b9; transform: translateY(-1px); }

.calendar-day[aria-pressed='true'],
.calendar-day.has-schedule[aria-pressed='true'] {
  background: #213b48;
  border-color: #213b48;
  color: #fff;
  box-shadow: 0 4px 12px rgb(20 46 60 / 22%);
}

.calendar-day[aria-pressed='true'] .calendar-day-label,
.calendar-day[aria-pressed='true'] .calendar-day-date,
.calendar-day[aria-pressed='true'] .calendar-day-empty { color: #fff; }
.calendar-day[aria-pressed='true'] .calendar-day-badge { background: rgba(255, 255, 255, 0.22); color: #fff; }
.calendar-day[aria-pressed='true'] .calendar-day-dot { background: #fff; }

.event-filter { width: min(240px, 60vw); }
.item-filter { width: min(190px, 60vw); }
.date-filter.el-date-editor { width: min(290px, 65vw); }

.agenda { min-height: 100px; }
.agenda-day + .agenda-day { margin-top: 22px; padding-top: 18px; border-top: 1px solid var(--app-border); }
.agenda-day h3 {
  display: flex;
  align-items: center;
  gap: 9px;
  margin: 0 0 10px;
  color: var(--app-ink);
  font-size: 16px;
  font-weight: 600;
}
.agenda-day h3::before { width: 4px; height: 15px; flex: none; border-radius: 999px; content: ''; background: #6e8fa3; }
.agenda-list { display: flex; flex-direction: column; gap: 9px; margin: 0; padding: 0; list-style: none; }

.agenda-entry {
  --agenda-accent: #889ba5;
  position: relative;
  display: grid;
  grid-template-columns: 112px minmax(0, 1fr) minmax(120px, 0.42fr) auto;
  align-items: center;
  gap: 10px 16px;
  padding: 14px 15px 13px;
  overflow-wrap: anywhere;
  border: 1px solid var(--app-border);
  border-left: 3px solid var(--agenda-accent);
  border-radius: 10px;
  background: #fff;
  box-shadow: 0 2px 7px rgb(20 33 38 / 3%);
  transition: border-color .16s ease, box-shadow .16s ease, transform .16s ease;
}

.agenda-entry:hover { border-color: #c6d5dc; border-left-color: var(--agenda-accent); box-shadow: 0 5px 15px rgb(20 33 38 / 7%); transform: translateY(-1px); }
.agenda-entry--s1 { --agenda-accent: #889ba5; }
.agenda-entry--s2 { --agenda-accent: #0f766e; }
.agenda-entry--s3 { --agenda-accent: #4e7c98; }
.agenda-entry--s4 { --agenda-accent: #b42318; }

.agenda-time {
  justify-self: start;
  display: inline-flex;
  align-items: center;
  min-height: 30px;
  padding: 4px 10px;
  border-radius: 8px;
  color: #274f61;
  background: #edf3f6;
  font-size: 13px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.agenda-entry--s2 .agenda-time { color: #0f665f; background: #e6f2ef; }
.agenda-entry--s4 .agenda-time { color: #9d2a22; background: #f9eae8; }

.agenda-content > strong { color: var(--app-ink); font-size: 15px; font-weight: 600; }
.agenda-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 4px 12px; margin-top: 5px; color: var(--app-muted); font-size: 12px; }
.agenda-location {
  justify-self: start;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 9px;
  border-radius: 999px;
  color: #526871;
  background: #f3f6f8;
  font-size: 12px;
}
.agenda-tags { display: flex; align-items: center; flex-wrap: wrap; justify-content: flex-end; gap: 6px; }
.agenda-action { grid-column: 1 / -1; justify-self: end; }
.agenda-entry .schedule-management-actions { justify-self: stretch; justify-content: flex-end; padding-top: 9px; border-top: 1px solid var(--el-border-color-lighter); }

.agenda-today {
  padding: 2px 8px;
  border: 1px solid #ead8b4;
  border-radius: 99px;
  color: #8a641a;
  background: #f7efe0;
  font-size: 12px;
  font-weight: 600;
}

.schedule-event-link { color: var(--app-brand); font-weight: 500; text-decoration: none; }
.schedule-event-link:hover, .schedule-event-link:focus-visible { text-decoration: underline; }

.schedule-top-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px 16px;
}

.student-schedule-title {
  font-size: 16px;
  font-weight: 600;
  color: #1f2a30;
}

.schedule-header-controls {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.schedule-event-select {
  width: min(260px, 72vw);
}

@media (max-width: 900px) {
  .agenda-entry { grid-template-columns: minmax(0, 1fr) auto; align-items: start; }
  .agenda-time { grid-column: 1 / -1; }
  .agenda-content { grid-column: 1 / -1; }
  .agenda-location { grid-column: 1; }
  .agenda-tags { grid-column: 2; justify-self: end; }
  .agenda-action { grid-column: 1 / -1; }
}

</style>
