<template>
  <div class="page-container management-page">
    <el-card shadow="never" class="management-panel">
      <template #header>
        <div class="management-heading">
          <div>
            <h1>{{ userStore.isCoach ? '对阵管理' : '对阵进度（督导）' }}</h1>
            <p v-if="userStore.isEventOrganizer" class="management-heading-note">
              赛事组织者只读督导视图，具体对阵抽签、按轮发布与比分录入由各项目裁判执行
            </p>
          </div>
          <div class="management-actions">
            <el-button v-if="view === 'arranged' && queryParams.sportItemId" @click="returnToSchedule">返回赛程安排</el-button>
            <el-radio-group :model-value="view" aria-label="对阵管理视图" @update:model-value="changeView">
              <el-radio-button value="planning">编排与发布</el-radio-button>
              <el-radio-button value="arranged">场次与比分</el-radio-button>
            </el-radio-group>
          </div>
        </div>
      </template>
      <!-- 搜索 -->
      <el-form :inline="true" class="search-form">
        <el-form-item label="赛事">
          <el-select v-model="queryParams.eventId" placeholder="请选择" clearable filterable @change="onQueryEventChange">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目">
          <el-select v-model="queryParams.sportItemId" placeholder="请选择" clearable filterable @change="clearRoundScope">
            <el-option v-for="item in queryItemOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="view === 'arranged'" label="比赛状态">
          <el-select v-model="queryParams.status" placeholder="全部" clearable>
            <el-option label="未开始" :value="1" />
            <el-option label="进行中" :value="2" />
            <el-option label="已结束" :value="3" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <MatchPlanningPanel v-if="view === 'planning' || (queryParams.sportItemId && queryParams.roundNo)"
        :event-id="queryParams.eventId" :sport-item-id="queryParams.sportItemId"
        :round-no="view === 'arranged' ? queryParams.roundNo : undefined" :revision="planningRevision"
        @open-round="openRound" />

      <template v-if="view === 'arranged'">
      <div class="management-results-bar">
        <div>
          <strong>{{ queryParams.scheduleId ? '当前场次对阵' : queryParams.roundNo ? '第 ' + queryParams.roundNo + ' 轮对阵' : '全部场次对阵' }}</strong>
          <div v-if="scopedSchedule" class="management-meta">
            {{ [scopedSchedule.scheduleName, scopedSchedule.matchDate, scopedSchedule.startTime, scopedSchedule.location].filter(Boolean).join(' · ') }}
          </div>
        </div>
        <el-button v-if="userStore.isCoach" type="primary" @click="handleAdd">
          <el-icon><Plus /></el-icon>新增对阵
        </el-button>
      </div>

      <el-table :data="tableData" v-loading="loading" class="management-table">
        <el-table-column label="对阵双方" min-width="178">
          <template #default="{ row }">
            <strong>{{ row.player1Name || '待定' }}</strong>
            <span> 对 </span>
            <strong>{{ row.player2Name || '待定' }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="比分" width="90" align="center">
          <template #default="{ row }">
            <strong>{{ row.score1 ?? '-' }} : {{ row.score2 ?? '-' }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusType(row.status)">{{ row.statusName }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="胜者" min-width="115">
          <template #default="{ row }">
            <span v-if="row.winnerName">{{ row.winnerName }}</span>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column prop="sportItemName" label="运动项目" min-width="132" />
        <el-table-column prop="roundName" label="轮次" width="100" />
        <el-table-column prop="matchTime" label="比赛时间" width="160" />
        <el-table-column prop="location" label="场地" min-width="128" show-overflow-tooltip />
        <el-table-column prop="eventName" label="赛事" min-width="150" show-overflow-tooltip />
        <el-table-column prop="groupNo" label="分组" width="80" />
        <el-table-column prop="id" label="编号" width="72" />
        <el-table-column v-if="userStore.isCoach" label="操作" width="108" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status !== 4" type="primary" link @click="handleEdit(row)">编辑</el-button>
            <el-button v-if="row.status === 1" type="danger" link @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        class="mt-20"
        v-model:current-page="queryParams.current"
        v-model:page-size="queryParams.size"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="loadData"
        @current-change="loadData"
      />
      </template>
    </el-card>

    <!-- 新增/编辑 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="700px" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="100px">
        <el-form-item label="赛事" prop="eventId">
          <el-select v-model="formData.eventId" :disabled="!!editingId || !!queryParams.roundNo" placeholder="请选择" filterable @change="onFormEventChange">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目" prop="sportItemId">
          <el-select v-model="formData.sportItemId" :disabled="!!editingId || !!queryParams.roundNo" placeholder="请选择" filterable @change="onFormItemChange">
            <el-option v-for="item in formItemOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="关联赛程" prop="scheduleId">
          <el-select v-model="formData.scheduleId" :disabled="(!!editingId && !!originalScheduleId) || !!queryParams.scheduleId" placeholder="选择对应场次" filterable>
            <el-option v-for="item in scheduleOptions" :key="item.id"
              :disabled="!editingId && (item.matchesPublished || item.status !== 1)"
              :label="[item.scheduleName, item.matchDate, item.startTime, item.location].filter(Boolean).join(' · ')" :value="item.id" />
          </el-select>
          <el-button v-if="!editingId" link type="primary" :disabled="!selectedSchedule || selectedSchedule.matchesPublished"
            :loading="submitLoading" @click="generateMatches">整轮抽签</el-button>
          <el-button v-if="!editingId && formData.sportItemId && !scheduleOptions.length" link type="primary"
            @click="router.push({ name: 'Schedules', query: { eventId: formData.eventId, sportItemId: formData.sportItemId } })">
            去安排赛程
          </el-button>
        </el-form-item>
        <el-form-item label="参赛方一" prop="player1Id">
          <el-select v-model="formData.player1Id" placeholder="请选择" filterable :disabled="lockedPlayers">
            <el-option v-for="p in playerOptions" :key="p.userId" :label="(p.teamName || p.realName || p.username)" :value="p.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="参赛方二" prop="player2Id">
          <el-select v-model="formData.player2Id" placeholder="请选择" filterable :disabled="lockedPlayers">
            <el-option v-for="p in playerOptions" :key="p.userId" :label="(p.teamName || p.realName || p.username)" :value="p.userId" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="editingId && selectedSchedule && selectedSchedule.status !== 1" label="比分">
          <el-input-number v-model="formData.score1" :min="0" :max="999" />
          <span class="score-sep">:</span>
          <el-input-number v-model="formData.score2" :min="0" :max="999" />
          <span class="form-tip">双方比分都填后自动判定胜者</span>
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
import { computed, ref, reactive, onMounted, watch } from 'vue'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { useRoute, useRouter } from 'vue-router'
import { get, post, put, del } from '@/utils/request'
import MatchPlanningPanel from './MatchPlanningPanel.vue'

const userStore = useUserStore()
const route = useRoute()
const router = useRouter()
const loading = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
const eventOptions = ref<any[]>([])
const queryItemOptions = ref<any[]>([])
const view = computed(() => route.query.tab === 'arranged' ? 'arranged' : 'planning')
const planningRevision = ref(0)
const scopedSchedule = ref<any>()

const queryParams = reactive({
  current: 1,
  size: 10,
  eventId: readId(route.query.eventId),
  sportItemId: readId(route.query.eventId) ? readId(route.query.sportItemId) : null,
  scheduleId: null as number | null,
  roundNo: null as number | null,
  status: null as number | null
})

const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)

const formItemOptions = ref<any[]>([])
const playerOptions = ref<any[]>([])
const scheduleOptions = ref<any[]>([])
const originalScheduleId = ref<number | null>(null)

const formData = reactive({
  scheduleId: null as number | null,
  eventId: null as number | null,
  sportItemId: null as number | null,
  roundName: '小组赛',
  roundNo: 1,
  groupNo: '',
  player1Id: null as number | null,
  player2Id: null as number | null,
  score1: null as number | null,
  score2: null as number | null,
  matchTime: '',
  location: '',
  remark: ''
})
const selectedSchedule = computed(() => scheduleOptions.value.find(item => item.id === formData.scheduleId))
const lockedPlayers = computed(() => !!editingId.value
  && selectedSchedule.value && (selectedSchedule.value.matchesPublished || selectedSchedule.value.status !== 1))

const rules: FormRules = {
  eventId: [{ required: true, message: '请选择赛事', trigger: 'change' }],
  sportItemId: [{ required: true, message: '请选择运动项目', trigger: 'change' }],
  scheduleId: [{ required: true, message: '请选择赛程', trigger: 'change' }],
  player1Id: [{ required: true, message: '请选择选手1', trigger: 'change' }],
  player2Id: [{ required: true, message: '请选择选手2', trigger: 'change' }]
}

onMounted(() => {
  void loadEventOptions()
})

watch(() => route.fullPath, () => {
  if (route.name !== 'Matches') return
  queryParams.eventId = readId(route.query.eventId)
  queryParams.sportItemId = queryParams.eventId ? readId(route.query.sportItemId) : null
  queryParams.roundNo = queryParams.sportItemId ? readId(route.query.roundNo) : null
  queryParams.scheduleId = queryParams.sportItemId ? readId(route.query.scheduleId) : null
  queryParams.current = 1
  planningRevision.value++
  scopedSchedule.value = undefined
  const scheduleId = queryParams.scheduleId
  if (scheduleId) {
    void get('/schedules/' + scheduleId).then(({ data }) => {
      if (queryParams.scheduleId === scheduleId) scopedSchedule.value = data
    }).catch(() => {})
  }
  void loadItems(queryParams.eventId, queryItemOptions)
  if (view.value === 'arranged') void loadData()
}, { immediate: true })

function changeView(value: unknown) {
  if (value !== 'planning' && value !== 'arranged') return
  void router.push({ name: 'Matches', query: {
    tab: value === 'arranged' ? value : undefined,
    eventId: queryParams.eventId, sportItemId: queryParams.sportItemId
  } })
}

function openRound(row: { eventId: number; sportItemId: number; roundNo: number }) {
  void router.push({ name: 'Matches', query: {
    tab: 'arranged', eventId: row.eventId, sportItemId: row.sportItemId, roundNo: row.roundNo
  } })
}

function returnToSchedule() {
  const back = router.options.history.state.back
  if (typeof back === 'string' && router.resolve(back).name === 'Schedules') router.back()
  else void router.push({ name: 'Schedules', query: { eventId: queryParams.eventId, sportItemId: queryParams.sportItemId } })
}

function clearRoundScope() {
  queryParams.roundNo = null
  queryParams.scheduleId = null
  scopedSchedule.value = undefined
}

function search() {
  queryParams.current = 1
  if (view.value === 'arranged') void loadData()
  planningRevision.value++
}

function readId(value: unknown) {
  const id = typeof value === 'string' ? Number(value) : NaN
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

async function loadEventOptions() {
  const res = await get('/events', { size: 100 })
  if (res.code === 200) {
    eventOptions.value = res.data.records || []
  }
}

async function loadItems(eventId: number | null, target: any) {
  if (!eventId) {
    target.value = []
    return
  }
  const res = await get('/sport-items', { eventId, size: 100 })
  if (res.code === 200) {
    const items = (res.data.records || []).filter((item: any) => item.requiresMatch ?? (item.type === 'BALL' || item.scoreType === 'WIN_LOSS'))
    target.value = userStore.isCoach
      ? items.filter((item: any) => item.responsibleCoachId === userStore.userInfo?.userId)
      : items
  }
}

async function loadPlayers(eventId: number | null, sportItemId: number | null) {
  if (!eventId || !sportItemId) {
    playerOptions.value = []
    return
  }
  const res = await get<{ pending: number; participants: any[] }>('/matches/roster', { eventId, sportItemId })
  if (res.code === 200) {
    playerOptions.value = res.data.participants || []
  }
}

async function onQueryEventChange(eventId: number) {
  queryParams.sportItemId = null
  clearRoundScope()
  await loadItems(eventId, queryItemOptions)
  search()
}

async function loadData() {
  loading.value = true
  try {
    const res = await get('/matches', queryParams)
    if (res.code === 200) {
      tableData.value = res.data.records
      total.value = res.data.total
    }
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  queryParams.eventId = null
  queryParams.sportItemId = null
  queryParams.status = null
  clearRoundScope()
  queryItemOptions.value = []
  search()
}

async function handleAdd() {
  editingId.value = null
  dialogTitle.value = '新增对阵'
  originalScheduleId.value = null
  scheduleOptions.value = []
  Object.assign(formData, {
    eventId: queryParams.eventId, sportItemId: queryParams.sportItemId, scheduleId: queryParams.scheduleId, roundName: '',
    roundNo: queryParams.roundNo ?? 1,
    groupNo: '', player1Id: null, player2Id: null,
    score1: null, score2: null, matchTime: '', location: '', remark: ''
  })
  formItemOptions.value = []
  playerOptions.value = []
  dialogVisible.value = true
  await Promise.all([
    loadItems(formData.eventId, formItemOptions),
    loadPlayers(formData.eventId, formData.sportItemId),
    loadSchedules(formData.eventId, formData.sportItemId)
  ])
  if (!formData.scheduleId && queryParams.roundNo && scheduleOptions.value.length === 1) {
    formData.scheduleId = scheduleOptions.value[0].id
  }
}

async function handleEdit(row: any) {
  editingId.value = row.id
  dialogTitle.value = '编辑对阵'
  await loadItems(row.eventId, formItemOptions)
  await loadPlayers(row.eventId, row.sportItemId)
  await loadSchedules(row.eventId, row.sportItemId)
  originalScheduleId.value = row.scheduleId || null
  Object.assign(formData, { ...row, scheduleId: originalScheduleId.value })
  dialogVisible.value = true
}

async function onFormEventChange(eventId: number) {
  formData.sportItemId = null
  formData.scheduleId = null
  scheduleOptions.value = []
  formData.player1Id = null
  formData.player2Id = null
  playerOptions.value = []
  await loadItems(eventId, formItemOptions)
}

async function onFormItemChange(sportItemId: number) {
  formData.player1Id = null
  formData.player2Id = null
  formData.scheduleId = null
  await Promise.all([loadPlayers(formData.eventId, sportItemId), loadSchedules(formData.eventId, sportItemId)])
}

async function loadSchedules(eventId: number | null, sportItemId: number | null) {
  if (!eventId || !sportItemId) {
    scheduleOptions.value = []
    return
  }
  const res = await get('/schedules', { eventId, sportItemId, size: 100 })
  scheduleOptions.value = res.data.records.filter((row: any) => row.status !== 4
    && (!queryParams.roundNo || (row.roundNo ?? 1) === queryParams.roundNo))
}

async function generateMatches() {
  if (!formData.scheduleId || submitLoading.value) return
  submitLoading.value = true
  try {
    const schedule = scheduleOptions.value.find(row => row.id === formData.scheduleId)
    let explanation = '按上一轮胜者统一抽签，并分配到本轮全部已安排场次？'
    if (!schedule?.roundNo || schedule.roundNo === 1) {
      const { data: roster } = await get<{ pending: number; participants: any[] }>('/matches/roster', {
        eventId: formData.eventId, sportItemId: formData.sportItemId
      })
      if (roster.pending) {
        ElMessage.warning(`该项目还有 ${roster.pending} 条报名待审核`)
        return
      }
      const approved = roster.participants.length
      if (approved < 2 || approved % 2 !== 0) {
        ElMessage.warning('自动抽签需要至少两人或两队，且数量为偶数。')
        return
      }
      explanation = `已通过 ${approved} 位/支参赛方。统一抽签并分配到本轮全部已安排场次？`
    }
    const confirmed = await ElMessageBox.confirm(explanation, '确认抽签', { type: 'warning' }).then(() => true, () => false)
    if (!confirmed) return
    const res = await post<number>('/matches/generate', null, { params: { scheduleId: formData.scheduleId } })
    ElMessage.success('已生成 ' + res.data + ' 场对阵')
    dialogVisible.value = false
    const target = { name: 'Matches', query: {
      tab: 'arranged', eventId: formData.eventId, sportItemId: formData.sportItemId, roundNo: schedule?.roundNo ?? 1
    } }
    if (router.resolve(target).fullPath === route.fullPath) search()
    else await router.replace(target)
  } finally {
    submitLoading.value = false
  }
}

async function handleSubmit() {
  if (!formRef.value || submitLoading.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    if (formData.player1Id && formData.player1Id === formData.player2Id) {
      ElMessage.warning('双方选手不能相同')
      return
    }
    submitLoading.value = true
    try {
      if (editingId.value) {
        await put(`/matches/${editingId.value}`, formData)
        ElMessage.success('更新成功')
      } else {
        await post('/matches', formData)
        ElMessage.success('新增成功')
      }
      dialogVisible.value = false
      search()
    } finally {
      submitLoading.value = false
    }
  })
}

async function handleDelete(row: any) {
  const confirmed = await ElMessageBox.confirm('确定删除该对阵吗？', '删除对阵', { type: 'warning' })
    .then(() => true, () => false)
  if (!confirmed) return
  await del(`/matches/${row.id}`)
  ElMessage.success('删除成功')
  search()
}

function statusType(status: number): any {
  return status === 1 ? 'info' : status === 2 ? 'primary' : 'success'
}
</script>

<style scoped>
.score-sep {
  margin: 0 8px;
  font-size: 16px;
  color: #64748b;
}
.form-tip {
  margin-left: 10px;
  color: #94a3b8;
  font-size: 12px;
}
</style>
