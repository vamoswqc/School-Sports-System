<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <div class="schedule-header">
          <span>赛程安排</span>
          <el-radio-group v-if="userStore.isAdmin" :model-value="applied.view" @update:model-value="changeView"
            aria-label="赛程查看方式">
            <el-radio-button value="agenda">日程</el-radio-button>
            <el-radio-button value="table">表格</el-radio-button>
          </el-radio-group>
        </div>
      </template>
      <el-form :inline="true" class="search-form" @submit.prevent="search">
        <el-form-item label="赛事">
          <el-select v-model="queryParams.eventId" class="event-filter" placeholder="全部赛事" clearable filterable
            @change="changeFilterEvent">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目">
          <el-select v-model="queryParams.sportItemId" class="item-filter" clearable filterable
            :disabled="!queryParams.eventId" :placeholder="queryParams.eventId ? '全部项目' : '请先选择赛事'">
            <el-option v-for="item in filterProjectOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="日期范围">
          <el-date-picker v-model="dateRange" class="date-filter" type="daterange" value-format="YYYY-MM-DD"
            start-placeholder="起始日期" end-placeholder="截止日期" />
        </el-form-item>
        <el-form-item label="场地">
          <el-input v-model="queryParams.location" placeholder="输入场地名称" clearable />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="schedule-toolbar">
        <el-button-group aria-label="赛程日期快捷筛选">
          <el-button :type="selectedPeriod === 'recent' ? 'primary' : 'default'"
            @click="setPeriod('recent')">近期 7 天</el-button>
          <el-button :type="selectedPeriod === 'history' ? 'primary' : 'default'"
            @click="setPeriod('history')">历史赛程</el-button>
          <el-button :type="selectedPeriod === 'all' ? 'primary' : 'default'"
            @click="setPeriod('all')">全部赛程</el-button>
        </el-button-group>
        <el-button v-if="userStore.isAdmin" type="primary" @click="handleAdd">
          <el-icon><Plus /></el-icon>新增赛程
        </el-button>
      </div>

      <div v-if="applied.view === 'agenda'" v-loading="loading" class="agenda">
        <section v-for="group in dayGroups" :key="group.date" class="agenda-day">
          <h3>{{ formatDay(group.date) }}</h3>
          <ul class="agenda-list">
            <li v-for="row in group.schedules" :key="row.id" class="agenda-entry">
              <span class="agenda-time">{{ row.startTime || '时间待定' }}<template v-if="row.endTime">–{{ row.endTime }}</template></span>
              <div class="agenda-content">
                <strong>{{ row.sportItemName || '运动项目' }}<template v-if="row.scheduleName"> · {{ row.scheduleName }}</template></strong>
                <div class="agenda-meta">
                  <span>{{ row.eventName || '赛事' }}</span>
                  <span v-if="row.roundNo">第 {{ row.roundNo }} 轮</span>
                  <span v-if="row.groupNo">{{ row.groupNo }}</span>
                </div>
              </div>
              <div class="agenda-location">{{ row.location || '场地待定' }}</div>
              <el-tag :type="getStatusType(row.status)">{{ getStatusName(row.status) }}</el-tag>
              <StudentScheduleAction v-if="userStore.isStudent" class="agenda-action"
                :schedule="row" :publication="publicationFor(row)" />
            </li>
          </ul>
        </section>
        <el-empty v-if="!loading && !tableData.length" :description="emptyText">
          <el-button v-if="!loadFailed && appliedPeriod === 'recent'" @click="setPeriod('history')">查看历史赛程</el-button>
        </el-empty>
      </div>
      <el-table v-else :data="tableData" v-loading="loading" :empty-text="emptyText" border stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="eventName" label="赛事名称" min-width="150" />
        <el-table-column prop="sportItemName" label="运动项目" width="120" />
        <el-table-column prop="scheduleName" label="赛程名称" width="100" />
        <el-table-column prop="roundNo" label="轮次" width="80" />
        <el-table-column prop="groupNo" label="分组" width="80" />
        <el-table-column prop="matchDate" label="比赛日期" width="120" />
        <el-table-column prop="startTime" label="开始时间" width="100" />
        <el-table-column prop="endTime" label="结束时间" width="100" />
        <el-table-column prop="location" label="场地" width="150" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)">{{ getStatusName(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="userStore.isAdmin" label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 1" type="primary" link @click="handleEdit(row)">编辑</el-button>
            <el-button v-if="row.status === 1" type="success" link @click="handleStart(row)">开始</el-button>
            <el-button v-if="row.status === 2" type="warning" link @click="handleComplete(row)">完成</el-button>
            <el-button v-if="row.status === 1" type="danger" link @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 分页 -->
      <el-pagination
        v-if="total > 0"
        class="mt-20"
        :current-page="applied.current"
        :page-size="applied.size"
        :page-sizes="pageSizes"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        @update:page-size="changePageSize"
        @update:current-page="changePage"
      />
    </el-card>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="100px">
        <el-form-item label="所属赛事" prop="eventId">
          <span v-if="editingSchedule" class="schedule-reference">{{ editingSchedule.eventName || '—' }}</span>
          <el-select v-else v-model="formData.eventId" placeholder="请选择" filterable @change="onEventChange">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目" prop="sportItemId">
          <span v-if="editingSchedule" class="schedule-reference">{{ editingSchedule.sportItemName || '—' }}</span>
          <el-select v-else v-model="formData.sportItemId" placeholder="请选择" filterable :disabled="!formData.eventId">
            <el-option v-for="item in sportItemOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="赛程名称" prop="scheduleName">
          <el-input v-model="formData.scheduleName" placeholder="如：预赛、决赛" />
        </el-form-item>
        <el-form-item label="轮次" prop="roundNo">
          <el-input-number v-model="formData.roundNo" :min="1" :max="10" />
        </el-form-item>
        <el-form-item label="分组" prop="groupNo">
          <el-input v-model="formData.groupNo" placeholder="如：A组、B组" />
        </el-form-item>
        <el-form-item label="比赛日期" prop="matchDate">
          <el-date-picker v-model="formData.matchDate" type="date" placeholder="选择日期" value-format="YYYY-MM-DD" />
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
        <el-form-item label="备注" prop="remark">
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
import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import { useUserStore } from '@/stores/user'
import { get, post, put, del } from '@/utils/request'
import StudentScheduleAction from './StudentScheduleAction.vue'
import { useProjectPublication } from './useProjectPublication'

const userStore = useUserStore()
const route = useRoute()
const router = useRouter()
const publicationFor = useProjectPublication()
type Period = 'recent' | 'history' | 'all'
type View = 'agenda' | 'table'
type DateRange = [string, string]
type ScheduleOption = { id: number; name: string }
type ScheduleRow = {
  id: number
  eventId: number
  sportItemId: number
  projectActive: boolean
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
  period: Period
  current: number
  size: number
  view: View
}

const defaultView: View = userStore.isAdmin ? 'table' : 'agenda'
const defaultPeriod: Period = userStore.isAdmin ? 'all' : 'recent'
const defaultSize = userStore.isAdmin ? 10 : 20
const pageSizes = [10, 20, 50, 100]
const period = ref<Period>(defaultPeriod)
const dateRange = ref<DateRange | null>(null)
const selectedPeriod = computed(() => dateRange.value ? undefined : period.value)
const applied = computed<ScheduleQuery>(() => readQuery())
const appliedPeriod = computed(() => applied.value.dateRange ? undefined : applied.value.period)
let scheduleRequest = 0
const loading = ref(false)
const loadFailed = ref(false)
const tableData = ref<ScheduleRow[]>([])
const total = ref(0)
const eventOptions = ref<ScheduleOption[]>([])
const filterProjectOptions = ref<ScheduleOption[]>([])
const sportItemOptions = ref<ScheduleOption[]>([])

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
  if (appliedPeriod.value === 'recent') return '暂无近期赛程'
  if (appliedPeriod.value === 'history') return '暂无历史赛程'
  return '没有符合条件的赛程'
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
  startTime: [{ required: true, message: '请选择开始时间', trigger: 'change' }]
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
  return {
    eventId,
    sportItemId: eventId ? queryId(query.sportItemId) : null,
    location: typeof query.location === 'string' ? query.location : '',
    dateRange: fromDate && toDate && fromDate <= toDate ? [fromDate, toDate] : null,
    period: query.period === 'recent' || query.period === 'history' || query.period === 'all' ? query.period : defaultPeriod,
    current: queryId(query.current) || 1,
    size: size && pageSizes.includes(size) ? size : defaultSize,
    view: userStore.isAdmin && query.view === 'agenda' ? 'agenda' : defaultView
  }
}

function queryDate(value: unknown) {
  return typeof value === 'string' && dayjs(value).format('YYYY-MM-DD') === value ? value : undefined
}

watch(applied, (state, previous) => {
  if (route.name !== 'Schedules') return
  const eventChanged = queryParams.eventId !== state.eventId
  queryParams.eventId = state.eventId
  queryParams.sportItemId = state.sportItemId
  queryParams.location = state.location
  dateRange.value = state.dateRange
  period.value = state.period
  if (!previous || eventChanged) {
    if (!eventOptions.value.length || state.eventId && !eventOptions.value.some(event => event.id === state.eventId)) {
      void loadEventOptions(state.eventId)
    }
    void loadFilterProjects()
  }
  void loadData()
}, { immediate: true })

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

async function onEventChange(eventId: number) {
  formData.sportItemId = null
  sportItemOptions.value = []
  if (!eventId) return
  try {
    const res = await get<ScheduleOption[]>(`/sport-items/event/${eventId}`)
    if (!editingSchedule.value && formData.eventId === eventId) {
      sportItemOptions.value = res.data
    }
  } catch {
    // 请求错误由全局提示处理
  }
}

async function loadData() {
  const request = ++scheduleRequest
  const state = applied.value
  const today = dayjs().startOf('day')
  const recent = appliedPeriod.value === 'recent'
  const history = appliedPeriod.value === 'history'
  loading.value = true
  loadFailed.value = false
  try {
    const res = await get<{ records: ScheduleRow[]; total: number }>('/schedules', {
      eventId: state.eventId,
      sportItemId: state.sportItemId,
      location: state.location || undefined,
      fromDate: recent ? today.format('YYYY-MM-DD') : state.dateRange?.[0],
      toDate: recent ? today.add(6, 'day').format('YYYY-MM-DD')
        : history ? today.subtract(1, 'day').format('YYYY-MM-DD') : state.dateRange?.[1],
      latestFirst: history,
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
    period: period.value,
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
      period: state.period === defaultPeriod ? undefined : state.period,
      current: state.current > 1 ? state.current : undefined,
      size: state.size === defaultSize ? undefined : state.size,
      view: state.view === defaultView ? undefined : state.view
    }
  }
  return router.resolve(to).fullPath === route.fullPath ? loadData() : router.replace(to)
}

function changeView(value: unknown) {
  if (userStore.isAdmin && (value === 'agenda' || value === 'table') && value !== applied.value.view) {
    void updateQuery({ ...applied.value, view: value })
  }
}

function changePage(page: number) {
  if (page !== applied.value.current) void updateQuery({ ...applied.value, current: page })
}

function changePageSize(size: number) {
  if (size !== applied.value.size) void updateQuery({ ...applied.value, size, current: 1 })
}

function setPeriod(value: Period) {
  dateRange.value = null
  period.value = value
  search()
}

function resetQuery() {
  queryParams.location = ''
  queryParams.eventId = null
  changeFilterEvent()
  setPeriod(defaultPeriod)
}

function formatDay(date: string) {
  return dayjs(date).locale('zh-cn').format('YYYY年M月D日 dddd')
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

function handleAdd() {
  editingSchedule.value = undefined
  Object.assign(formData, {
    eventId: null, sportItemId: null, scheduleName: '', roundNo: 1,
    groupNo: '', matchDate: '', startTime: '', endTime: '', location: '', remark: ''
  })
  sportItemOptions.value = []
  dialogVisible.value = true
}

function handleEdit(row: ScheduleRow) {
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
      loadData()
    } finally {
      submitLoading.value = false
    }
  })
}

async function handleStart(row: any) {
  await ElMessageBox.confirm('确定要开始该场比赛吗？', '提示', { type: 'warning' })
  await post(`/schedules/${row.id}/start`)
  ElMessage.success('比赛已开始')
  loadData()
}

async function handleComplete(row: any) {
  await ElMessageBox.confirm('确定要完成该场比赛吗？', '提示', { type: 'warning' })
  await post(`/schedules/${row.id}/complete`)
  ElMessage.success('比赛已完成')
  loadData()
}

async function handleDelete(row: any) {
  await ElMessageBox.confirm('确定要删除该赛程吗？', '提示', { type: 'warning' })
  await del(`/schedules/${row.id}`)
  ElMessage.success('删除成功')
  loadData()
}
</script>

<style scoped>
.schedule-header,
.schedule-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.schedule-reference {
  color: var(--el-text-color-primary);
  overflow-wrap: anywhere;
}

.schedule-toolbar {
  margin-bottom: 16px;
}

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
.agenda-meta { display: flex; flex-wrap: wrap; gap: 4px 12px; margin-top: 4px; font-size: 13px; }
.agenda-meta, .agenda-location { color: var(--el-text-color-secondary); }
.agenda-action { grid-column: 1 / -1; justify-self: end; }

@media (max-width: 900px) {
  .agenda-entry { grid-template-columns: minmax(0, 1fr) auto; }
  .agenda-entry .el-tag { grid-area: 1 / 2; }
  .agenda-content, .agenda-location { grid-column: 1 / -1; }
}
</style>
