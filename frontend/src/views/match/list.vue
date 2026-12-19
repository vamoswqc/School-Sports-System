<template>
  <div :class="isEmbedded ? 'management-page embedded-pane' : 'page-container management-page'">
    <el-card shadow="never" :class="isEmbedded ? 'embedded-card' : 'management-panel'">
      <template v-if="!isEmbedded" #header>
        <div class="management-heading">
          <div>
            <h1>对阵管理</h1>
          </div>
          <div class="management-actions">
            <el-button v-if="view === 'arranged' && queryParams.sportItemId" @click="returnToSchedule">返回赛程</el-button>
            <el-radio-group :model-value="view" aria-label="对阵管理视图" @update:model-value="changeView">
              <el-radio-button value="planning">编排与发布</el-radio-button>
              <el-radio-button value="arranged">场次与比分</el-radio-button>
            </el-radio-group>
          </div>
        </div>
      </template>
      <!-- 搜索 -->
      <div class="match-toolbar">
        <el-form :inline="true" class="search-form" @submit.prevent="search">
          <el-form-item v-if="!isEmbedded" label="赛事">
            <el-select v-model="queryParams.eventId" placeholder="全部赛事" clearable filterable @change="onQueryEventChange">
              <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="运动项目">
            <el-select v-model="queryParams.sportItemId" placeholder="全部对抗项目" clearable filterable @change="onQueryItemChange">
              <el-option v-for="item in queryItemOptions" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item v-if="view === 'arranged'" label="比赛状态">
            <el-select v-model="queryParams.status" placeholder="全部" clearable style="width: 120px">
              <el-option label="未开始" :value="1" />
              <el-option label="进行中" :value="2" />
              <el-option label="已结束" :value="3" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
            <el-button @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <div v-if="isEmbedded" class="management-actions">
          <el-radio-group :model-value="view" aria-label="对阵管理视图" @update:model-value="changeView">
            <el-radio-button value="planning">编排与发布</el-radio-button>
            <el-radio-button value="arranged">场次与比分</el-radio-button>
          </el-radio-group>
        </div>
      </div>

      <MatchPlanningPanel v-if="view === 'planning' || (queryParams.sportItemId && queryParams.roundNo)"
        :event-id="queryParams.eventId" :sport-item-id="queryParams.sportItemId"
        :round-no="view === 'arranged' ? queryParams.roundNo : undefined"
        :hide-event-name="isEmbedded" :revision="planningRevision"
        @open-round="openRound" @changed="loadData" />

      <template v-if="view === 'arranged'">
      <div class="management-results-bar">
        <div>
          <strong>{{ queryParams.scheduleId ? '当前场次对阵' : queryParams.roundNo ? '第 ' + queryParams.roundNo + ' 轮对阵' : '全部场次对阵' }}</strong>
          <div v-if="scopedSchedule" class="management-meta">
            {{ [scopedSchedule.scheduleName, scopedSchedule.matchDate, scopedSchedule.startTime, scopedSchedule.location].filter(Boolean).join(' · ') }}
          </div>
        </div>
        <el-button v-if="canManageMatches" type="primary" @click="handleAdd">
          <el-icon><Plus /></el-icon>新增对阵
        </el-button>
      </div>

      <div v-loading="loading">
        <div v-if="tableData.length" class="vs-match-grid">
          <article v-for="row in tableData" :key="row.id" class="vs-match-card">
            <header class="vs-match-head">
              <div>
                <strong>{{ row.sportItemName }}</strong>
                <span class="management-meta">
                  {{ [row.roundName, row.groupNo].filter(Boolean).join(' · ') }}
                </span>
              </div>
              <el-tag size="small" :type="statusType(row.status)" round>{{ row.statusName }}</el-tag>
            </header>

            <div class="vs-board">
              <div class="vs-side" :class="{ 'is-winner': row.winnerId && row.winnerId === row.player1Id }">
                <span class="vs-name">{{ row.player1Name || '待定' }}</span>
                <el-tag v-if="row.winnerId && row.winnerId === row.player1Id" size="small" type="success" effect="plain">胜</el-tag>
              </div>
              <div class="vs-score-box">
                <strong>{{ row.score1 ?? '-' }} : {{ row.score2 ?? '-' }}</strong>
              </div>
              <div class="vs-side is-right" :class="{ 'is-winner': row.winnerId && row.winnerId === row.player2Id }">
                <el-tag v-if="row.winnerId && row.winnerId === row.player2Id" size="small" type="success" effect="plain">胜</el-tag>
                <span class="vs-name">{{ row.player2Name || '待定' }}</span>
              </div>
            </div>

            <div class="vs-meta">
              <span v-if="!isEmbedded && row.eventName">{{ row.eventName }}</span>
              <span v-if="row.matchTime">{{ row.matchTime }}</span>
              <span>{{ row.location || '场地待定' }}</span>
            </div>

            <footer v-if="canEditMatchRow(row) || canScoreMatchRow(row)"
              class="vs-footer">
              <template v-if="canEditMatchRow(row)">
                <el-button type="primary" link @click="handleEdit(row)">编辑</el-button>
                <el-button type="danger" link @click="handleDelete(row)">删除</el-button>
              </template>
              <el-button v-else-if="canScoreMatchRow(row)"
                type="primary" link @click="handleEdit(row)">录入比分</el-button>
            </footer>
          </article>
        </div>
        <el-empty v-else-if="!loading" :image-size="70" description="暂无对阵场次" />
      </div>

      <el-pagination
        v-if="total > queryParams.size"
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
          <el-select v-model="formData.eventId" :disabled="isEmbedded || !!editingId || !!queryParams.roundNo" placeholder="请选择" filterable @change="onFormEventChange">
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
        <el-form-item v-if="editingId && userStore.isCoach && selectedSchedule && selectedSchedule.status !== 1" label="比分">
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

const props = defineProps<{ embeddedEventId?: number; eventStatus?: number; active?: boolean }>()
const isEmbedded = computed(() => !!props.embeddedEventId)
const canManageMatches = computed(() =>
  userStore.isEventOrganizer && (!isEmbedded.value || [2, 3].includes(props.eventStatus ?? 0))
)
function canEditMatchRow(row: any) {
  const status = row?.eventStatus ?? props.eventStatus
  return userStore.isEventOrganizer && row.status === 1 && (status == null || [2, 3].includes(status))
}
function canScoreMatchRow(row: any) {
  const status = row?.eventStatus ?? props.eventStatus
  return userStore.managesProject(row.sportItemId) && (row.status === 2 || row.status === 3) && status === 3
}

const userStore = useUserStore()
const route = useRoute()
const router = useRouter()
const loading = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
const eventOptions = ref<any[]>([])
const queryItemOptions = ref<any[]>([])
const embeddedView = ref<'planning' | 'arranged'>(route.query.scheduleId || route.query.roundNo ? 'arranged' : 'planning')
const view = computed(() => (isEmbedded.value ? embeddedView.value : (route.query.tab === 'arranged' ? 'arranged' : 'planning')))
const planningRevision = ref(0)
const scopedSchedule = ref<any>()

const queryParams = reactive({
  current: 1,
  size: 10,
  eventId: props.embeddedEventId ?? readId(route.query.eventId),
  sportItemId: (props.embeddedEventId ?? readId(route.query.eventId)) ? readId(route.query.sportItemId) : null,
  scheduleId: (props.embeddedEventId ?? readId(route.query.eventId)) ? readId(route.query.scheduleId) : null,
  roundNo: (props.embeddedEventId ?? readId(route.query.eventId)) ? readId(route.query.roundNo) : null,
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
  && (userStore.isCoach || (selectedSchedule.value && (selectedSchedule.value.matchesPublished || selectedSchedule.value.status !== 1))))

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

watch(() => props.embeddedEventId, id => {
  if (!id) return
  queryParams.eventId = id
  queryParams.sportItemId = null
  queryParams.roundNo = null
  queryParams.scheduleId = null
  queryParams.current = 1
  embeddedView.value = 'planning'
  planningRevision.value++
  void loadItems(id, queryItemOptions)
}, { immediate: true })

watch(() => props.active, active => {
  if (!active || !props.embeddedEventId) return
  planningRevision.value++
  void loadItems(props.embeddedEventId, queryItemOptions)
  if (view.value === 'arranged') void loadData()
})

watch(() => props.eventStatus, () => {
  planningRevision.value++
  if (view.value === 'arranged') void loadData()
})

watch(() => route.fullPath, () => {
  if (isEmbedded.value || route.name !== 'Matches') return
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
  if (isEmbedded.value) {
    embeddedView.value = value
    if (value === 'arranged') void loadData()
    return
  }
  void router.push({ name: 'Matches', query: {
    tab: value === 'arranged' ? value : undefined,
    eventId: queryParams.eventId, sportItemId: queryParams.sportItemId
  } })
}

function openRound(row: { eventId: number; sportItemId: number; roundNo: number }) {
  if (isEmbedded.value) {
    queryParams.eventId = row.eventId
    queryParams.sportItemId = row.sportItemId
    queryParams.roundNo = row.roundNo
    queryParams.scheduleId = null
    embeddedView.value = 'arranged'
    planningRevision.value++
    void loadData()
    return
  }
  void router.push({ name: 'Matches', query: {
    tab: 'arranged', eventId: row.eventId, sportItemId: row.sportItemId, roundNo: row.roundNo
  } })
}

function returnToSchedule() {
  if (queryParams.eventId) {
    void router.push({ name: 'EventDetail', params: { id: queryParams.eventId }, query: { tab: 'schedules', sportItemId: queryParams.sportItemId } })
    return
  }
  void router.push({ name: 'Schedules' })
}

function clearRoundScope() {
  queryParams.roundNo = null
  queryParams.scheduleId = null
  scopedSchedule.value = undefined
}

function syncRoute(targetTab: 'planning' | 'arranged') {
  if (isEmbedded.value) {
    embeddedView.value = targetTab
    queryParams.current = 1
    planningRevision.value++
    if (targetTab === 'arranged') void loadData()
    return
  }
  const target = {
    name: 'Matches',
    query: {
      tab: targetTab === 'arranged' ? 'arranged' : undefined,
      eventId: queryParams.eventId ? String(queryParams.eventId) : undefined,
      sportItemId: queryParams.eventId && queryParams.sportItemId ? String(queryParams.sportItemId) : undefined,
      roundNo: targetTab === 'arranged' && queryParams.roundNo ? String(queryParams.roundNo) : undefined,
      scheduleId: targetTab === 'arranged' && queryParams.scheduleId ? String(queryParams.scheduleId) : undefined
    }
  }
  if (router.resolve(target).fullPath === route.fullPath) {
    queryParams.current = 1
    planningRevision.value++
    if (targetTab === 'arranged') void loadData()
  } else {
    void router.replace(target)
  }
}

function onQueryItemChange() {
  queryParams.status = null
  clearRoundScope()
  syncRoute('planning')
}

function search() {
  queryParams.current = 1
  const eventChanged = queryParams.eventId !== readId(route.query.eventId)
  const itemChanged = queryParams.sportItemId !== readId(route.query.sportItemId)
  if (eventChanged || itemChanged) {
    clearRoundScope()
    syncRoute('planning')
    return
  }
  syncRoute(view.value)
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
    target.value = target === formItemOptions && userStore.isCoach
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

async function onQueryEventChange(eventId: number | null) {
  queryParams.sportItemId = null
  queryParams.status = null
  clearRoundScope()
  await loadItems(eventId, queryItemOptions)
  syncRoute('planning')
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
  queryParams.eventId = props.embeddedEventId ?? null
  queryParams.sportItemId = null
  queryParams.status = null
  clearRoundScope()
  if (props.embeddedEventId) {
    void loadItems(props.embeddedEventId, queryItemOptions)
  } else {
    queryItemOptions.value = []
  }
  syncRoute('planning')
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
  dialogTitle.value = userStore.isCoach ? '录入比分' : '编辑对阵'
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
    if (isEmbedded.value) {
      queryParams.sportItemId = formData.sportItemId
      queryParams.roundNo = schedule?.roundNo ?? 1
      embeddedView.value = 'arranged'
      planningRevision.value++
      void loadData()
      return
    }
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

.embedded-card {
  border: 0;
  background: transparent;
}

.embedded-card :deep(> .el-card__body) {
  padding: 4px 0 0;
}

.match-toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: flex-start;
  gap: 10px 16px;
}

.vs-match-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 330px), 1fr));
  gap: 12px;
}

.vs-match-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 15px 17px;
  border: 1px solid var(--management-border, #dde3e1);
  border-radius: 12px;
  background: #fff;
}

.vs-match-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  strong { font-size: 14px; color: var(--management-ink, #1f2a30); margin-right: 6px; }
}

.vs-board {
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--management-soft, #f8f9f7);
}

.vs-side {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: 14px;
  color: var(--management-ink, #1f2a30);
  &.is-right { justify-content: flex-end; text-align: right; }
  &.is-winner .vs-name { font-weight: 700; color: #0f766e; }
}

.vs-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.vs-score-box {
  padding: 4px 10px;
  border-radius: 8px;
  background: #fff;
  border: 1px solid var(--management-border, #dde3e1);
  font-variant-numeric: tabular-nums;
  strong { font-size: 16px; color: var(--management-ink, #1f2a30); }
}

.vs-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  font-size: 12px;
  color: var(--management-muted, #5f7078);
}

.vs-footer {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: auto;
  padding-top: 8px;
  border-top: 1px solid var(--management-border, #dde3e1);
}
</style>
