<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <div class="schedule-header">
          <span>赛程安排</span>
          <el-radio-group v-if="userStore.isAdmin" v-model="view" aria-label="赛程查看方式">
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

      <div v-if="!userStore.isAdmin || view === 'agenda'" v-loading="loading" class="agenda">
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
        v-model:current-page="queryParams.current"
        v-model:page-size="queryParams.size"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="changePageSize"
        @current-change="loadData"
      />
    </el-card>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="100px">
        <el-form-item label="所属赛事" prop="eventId">
          <el-select v-model="formData.eventId" placeholder="请选择" filterable @change="onEventChange">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目" prop="sportItemId">
          <el-select v-model="formData.sportItemId" placeholder="请选择" filterable>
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
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import { useUserStore } from '@/stores/user'
import { get, post, put, del } from '@/utils/request'

const userStore = useUserStore()
const route = useRoute()
type Period = 'recent' | 'history' | 'all'
type ScheduleOption = { id: number; name: string }
type ScheduleRow = {
  id: number
  matchDate: string
  startTime?: string
  endTime?: string
  eventName?: string
  sportItemName?: string
  scheduleName?: string
  roundNo?: number
  groupNo?: string
  location?: string
  status: number
}
type ScheduleFilters = {
  eventId?: number | null
  sportItemId?: number | null
  location?: string
  fromDate?: string
  toDate?: string
  latestFirst?: boolean
}

const view = ref<'agenda' | 'table'>(userStore.isAdmin ? 'table' : 'agenda')
const defaultPeriod: Period = userStore.isAdmin ? 'all' : 'recent'
const period = ref<Period>(defaultPeriod)
const dateRange = ref<[string, string] | null>(null)
const selectedPeriod = computed(() => dateRange.value ? undefined : period.value)
const appliedPeriod = ref<Period | undefined>(defaultPeriod)
let appliedFilters: ScheduleFilters = {}
let scheduleRequest = 0
const loading = ref(false)
const loadFailed = ref(false)
const tableData = ref<ScheduleRow[]>([])
const total = ref(0)
const eventOptions = ref<ScheduleOption[]>([])
const filterProjectOptions = ref<ScheduleOption[]>([])
const sportItemOptions = ref<any[]>([])

const queryParams = reactive({
  location: '',
  current: 1,
  size: userStore.isAdmin ? 10 : 20,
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
const dialogTitle = ref('')
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)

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

watch(() => route.query, () => {
  if (route.name !== 'Schedules') return
  queryParams.eventId = queryId(route.query.eventId)
  queryParams.sportItemId = queryParams.eventId ? queryId(route.query.sportItemId) : null
  queryParams.location = ''
  dateRange.value = null
  period.value = defaultPeriod
  void loadEventOptions(queryParams.eventId)
  void loadFilterProjects()
  search()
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
  if (eventId) {
    const res = await get('/sport-items', { eventId, size: 100 })
    if (res.code === 200) {
      sportItemOptions.value = res.data.records || []
    }
  } else {
    sportItemOptions.value = []
  }
}

async function loadData() {
  const request = ++scheduleRequest
  loading.value = true
  loadFailed.value = false
  try {
    const res = await get<{ records: ScheduleRow[]; total: number }>('/schedules', {
      ...appliedFilters, current: queryParams.current, size: queryParams.size
    })
    if (request === scheduleRequest) {
      tableData.value = res.data.records
      total.value = res.data.total
    }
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
  const today = dayjs().startOf('day')
  const recent = selectedPeriod.value === 'recent'
  const history = selectedPeriod.value === 'history'
  appliedPeriod.value = selectedPeriod.value
  appliedFilters = {
    eventId: queryParams.eventId,
    sportItemId: queryParams.sportItemId,
    location: queryParams.location.trim() || undefined,
    fromDate: recent ? today.format('YYYY-MM-DD') : dateRange.value?.[0],
    toDate: recent ? today.add(6, 'day').format('YYYY-MM-DD')
      : history ? today.subtract(1, 'day').format('YYYY-MM-DD') : dateRange.value?.[1],
    latestFirst: history
  }
  queryParams.current = 1
  void loadData()
}

function changePageSize() {
  queryParams.current = 1
  void loadData()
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
  editingId.value = null
  dialogTitle.value = '新增赛程'
  Object.assign(formData, {
    eventId: null, sportItemId: null, scheduleName: '', roundNo: 1,
    groupNo: '', matchDate: '', startTime: '', endTime: '', location: '', remark: ''
  })
  sportItemOptions.value = []
  dialogVisible.value = true
}

function handleEdit(row: any) {
  editingId.value = row.id
  dialogTitle.value = '编辑赛程'
  Object.assign(formData, row)
  onEventChange(row.eventId)
  dialogVisible.value = true
}

async function handleSubmit() {
  if (!formRef.value || submitLoading.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (editingId.value) {
        await put(`/schedules/${editingId.value}`, formData)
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

@media (max-width: 900px) {
  .agenda-entry { grid-template-columns: minmax(0, 1fr) auto; }
  .agenda-entry .el-tag { grid-area: 1 / 2; }
  .agenda-content, .agenda-location { grid-column: 1 / -1; }
}
</style>
