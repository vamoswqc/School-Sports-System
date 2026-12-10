<template>
  <div class="page-container management-page">
    <el-card shadow="never" class="management-panel">
      <template #header>
        <div class="management-heading">
          <div>
            <h1>赛事项目安排</h1>
            <p v-if="fromSchedule && scopedEventName" class="management-heading-note">{{ scopedEventName }}</p>
          </div>
          <el-button v-if="fromSchedule" @click="backToSchedules">返回赛程安排</el-button>
        </div>
      </template>
      <!-- 搜索表单 -->
      <el-form :inline="true" class="search-form">
        <el-form-item v-if="!fromSchedule" label="赛事">
          <el-select v-model="queryParams.eventId" placeholder="请选择" clearable filterable>
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="项目名称">
          <el-input v-model="queryParams.name" placeholder="请输入项目名称" clearable />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="loadData">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- 操作按钮 -->
      <div class="mb-10">
        <el-button v-if="userStore.isEventOrganizer" type="primary" @click="handleAdd">
          <el-icon><Plus /></el-icon>新增项目
        </el-button>
      </div>

      <!-- 数据表格 -->
      <el-table :data="tableData" v-loading="loading" class="management-table">
        <el-table-column prop="name" label="项目名称" min-width="178">
          <template #default="{ row }">
            <strong class="management-row-title">{{ row.name }}</strong>
            <div class="management-meta">{{ typeNameOf(row.type) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="参赛形式" width="140">
          <template #default="{ row }">
            {{ row.participationMode === 'TEAM' ? ('团队 · ' + row.minTeamSize + '–' + row.maxTeamSize + '人') : '个人' }}
          </template>
        </el-table-column>
        <el-table-column label="报名名额" width="132">
          <template #default="{ row }">
            <span>已报 {{ projectCount(row, row.currentParticipants) }}</span>
            <div class="management-meta">上限 {{ row.maxParticipants ? projectCount(row, row.maxParticipants) : '不限' }}</div>
            <div v-if="row.maxPerCollege > 0" class="management-meta">每学院 {{ projectCount(row, row.maxPerCollege) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="项目状态" width="108">
          <template #default="{ row }">
            <el-tag class="management-status" :type="row.status === 1 ? 'success' : 'info'" disable-transitions>
              {{ row.status === 1 ? '已启用' : '已停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="!fromSchedule" label="所属赛事" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ eventNameOf(row.eventId) }}</template>
        </el-table-column>
        <el-table-column label="项目裁判" min-width="124">
          <template #default="{ row }">
            <el-tag v-if="row.responsibleCoachName" size="small" type="primary" effect="plain">
              {{ row.responsibleCoachName }}
            </el-tag>
            <span v-else class="management-meta">未指派</span>
          </template>
        </el-table-column>
        <el-table-column label="成绩类型" width="110">
          <template #default="{ row }">{{ scoreTypeNameOf(row.scoreType) }}</template>
        </el-table-column>
        <el-table-column label="性别限制" width="100">
          <template #default="{ row }">{{ genderNameOf(row.genderLimit) }}</template>
        </el-table-column>
        <el-table-column prop="rules" label="比赛规则" min-width="152" show-overflow-tooltip />
        <el-table-column prop="id" label="编号" width="72" />
        <el-table-column v-if="userStore.isEventOrganizer" label="操作" width="168" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="openAssignCoach(row)">指派裁判</el-button>
            <el-button type="primary" link @click="handleEdit(row)">编辑</el-button>
            <el-button type="danger" link @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 分页 -->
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
    </el-card>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="100px">
        <el-form-item label="所属赛事" prop="eventId">
          <el-select v-model="formData.eventId" placeholder="请选择" filterable :disabled="fromSchedule">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="项目名称" prop="name">
          <el-input v-model="formData.name" placeholder="请输入项目名称" />
        </el-form-item>
        <el-form-item label="项目类型" prop="type">
          <el-select v-model="formData.type" placeholder="请选择">
            <el-option label="径赛(跑步)" value="TRACK" />
            <el-option label="田赛(跳跃/投掷)" value="FIELD" />
            <el-option label="球类" value="BALL" />
            <el-option label="水上项目" value="WATER" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item label="成绩类型" prop="scoreType">
          <el-select v-model="formData.scoreType" placeholder="请选择" @change="onScoreTypeChange">
            <el-option label="计时（越小越好）" value="TIME" />
            <el-option label="计距（越大越好）" value="DISTANCE" />
            <el-option label="计分（越大越好）" value="SCORE" />
            <el-option label="胜负（对抗项目）" value="WIN_LOSS" />
          </el-select>
        </el-form-item>
        <el-form-item label="需要对阵">
          <el-switch :model-value="formData.requiresMatch ?? (formData.type === 'BALL' || formData.scoreType === 'WIN_LOSS')"
            @update:model-value="formData.requiresMatch = $event === true" />
        </el-form-item>
        <el-form-item label="成绩单位" prop="scoreUnit">
          <el-input v-model="formData.scoreUnit" placeholder="秒 / 米 / 分 / 局" style="width: 180px" />
        </el-form-item>
        <el-form-item label="排序规则" prop="sortRule">
          <el-radio-group v-model="formData.sortRule">
            <el-radio label="ASC">越小越好</el-radio>
            <el-radio label="DESC">越大越好</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="性别限制" prop="genderLimit">
          <el-select v-model="formData.genderLimit" placeholder="请选择">
            <el-option label="不限" :value="0" />
            <el-option label="仅男性" :value="1" />
            <el-option label="仅女性" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item label="参赛形式" prop="participationMode">
          <el-radio-group v-model="formData.participationMode">
            <el-radio value="INDIVIDUAL">个人</el-radio>
            <el-radio value="TEAM">团队</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="formData.participationMode === 'TEAM'" label="每队人数">
          <el-input-number v-model="formData.minTeamSize" :min="2" :max="50" />
          <span class="ml-10">至</span>
          <el-input-number v-model="formData.maxTeamSize" :min="formData.minTeamSize" :max="50" />
        </el-form-item>
        <el-form-item :label="formData.participationMode === 'TEAM' ? '队伍上限' : '人数上限'" prop="maxParticipants">
          <el-input-number v-model="formData.maxParticipants" :min="0" :max="1000" />
          <span class="ml-10">0 表示不限</span>
        </el-form-item>
        <el-form-item v-if="collegeEvent" label="每学院上限" prop="maxPerCollege">
          <el-input-number v-model="formData.maxPerCollege" :min="0" :max="formData.maxParticipants || 1000" />
          <span class="ml-10">{{ formData.participationMode === 'TEAM' ? '队' : '人' }}，0 表示不限</span>
        </el-form-item>
        <el-form-item v-if="userStore.isEventOrganizer" label="项目裁判" prop="responsibleCoachId">
          <el-select v-model="formData.responsibleCoachId" placeholder="选择负责该项目赛程、对阵与录分的教师" clearable filterable style="width: 100%">
            <el-option v-for="coach in coachOptions" :key="coach.id" :value="coach.id"
              :label="`${coach.name}（${coach.username}）${coach.college ? ' · ' + coach.college : ''}`" />
          </el-select>
        </el-form-item>
        <el-form-item label="比赛规则" prop="rules">
          <el-input v-model="formData.rules" type="textarea" :rows="3" placeholder="请输入比赛规则" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 快捷指派项目裁判弹窗 -->
    <el-dialog v-model="assignDialogVisible" title="指派项目裁判" width="460px" destroy-on-close>
      <el-form label-width="90px">
        <el-form-item label="运动项目">
          <strong>{{ assigningItem?.name }}</strong>
        </el-form-item>
        <el-form-item label="项目裁判">
          <el-select v-model="assignCoachId" placeholder="选择已启用的教师账号" clearable filterable style="width: 100%">
            <el-option v-for="coach in coachOptions" :key="coach.id" :value="coach.id"
              :label="`${coach.name}（${coach.username}）${coach.college ? ' · ' + coach.college : ''}`" />
          </el-select>
        </el-form-item>
      </el-form>
      <p class="management-meta">被指派的教师负责该项目的赛程安排、对阵编排发布、临场比分与成绩录入；清空后即收回该项目权限。</p>
      <template #footer>
        <el-button @click="assignDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="assignLoading" @click="submitAssignCoach">保存指派</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, reactive, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { get, post, put, del } from '@/utils/request'

const userStore = useUserStore()
const route = useRoute()
const router = useRouter()
const preselectedEvent = typeof route.query.eventId === 'string' ? Number(route.query.eventId) : null
const fromSchedule = userStore.isEventOrganizer && route.query.fromSchedule === '1' && Number.isSafeInteger(preselectedEvent) && (preselectedEvent ?? 0) > 0
const loading = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
const eventOptions = ref<any[]>([])
const coachOptions = ref<{ id: number; name: string; username: string; college?: string }[]>([])
const assignDialogVisible = ref(false)
const assignLoading = ref(false)
const assigningItem = ref<any>(null)
const assignCoachId = ref<number | null>(null)
const scopedEventName = computed(() => eventOptions.value.find(event => event.id === preselectedEvent)?.name)

const queryParams = reactive({
  current: 1,
  size: 10,
  eventId: preselectedEvent && Number.isSafeInteger(preselectedEvent) && preselectedEvent > 0 ? preselectedEvent : null,
  name: ''
})

const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)

const formData = reactive({
  eventId: null as number | null,
  name: '',
  type: 'TRACK',
  genderLimit: 0,
  maxParticipants: 100,
  maxPerCollege: 0,
  participationMode: 'INDIVIDUAL',
  minTeamSize: 2,
  maxTeamSize: 2,
  rules: '',
  scoreType: 'SCORE',
  requiresMatch: null as boolean | null,
  scoreUnit: '分',
  sortRule: 'DESC',
  responsibleCoachId: null as number | null
})
const collegeEvent = computed(() => eventOptions.value.find(event => event.id === formData.eventId)?.participationScope === 'COLLEGE')

const rules: FormRules = {
  eventId: [{ required: true, message: '请选择所属赛事', trigger: 'change' }],
  name: [{ required: true, message: '请输入项目名称', trigger: 'blur' }],
  type: [{ required: true, message: '请选择项目类型', trigger: 'change' }]
}

onMounted(async () => {
  void loadData()
  if (userStore.isEventOrganizer) void loadCoachOptions()
  await loadEventOptions()
  const event = eventOptions.value.find(event => event.id === preselectedEvent)
  if (fromSchedule && route.query.create === '1' && [1, 2].includes(event?.status)) handleAdd()
})

async function loadCoachOptions() {
  try {
    const res = await get('/sport-items/coaches')
    if (res.code === 200) coachOptions.value = res.data || []
  } catch {
    // 全局提示
  }
}

function openAssignCoach(row: any) {
  assigningItem.value = row
  assignCoachId.value = row.responsibleCoachId ?? null
  assignDialogVisible.value = true
}

async function submitAssignCoach() {
  if (!assigningItem.value || assignLoading.value) return
  assignLoading.value = true
  try {
    await put(`/sport-items/${assigningItem.value.id}/responsible-coach`, {
      responsibleCoachId: assignCoachId.value ?? null
    })
    ElMessage.success('项目裁判指派已更新')
    assignDialogVisible.value = false
    loadData()
  } finally {
    assignLoading.value = false
  }
}

function backToSchedules() {
  const back = router.options.history.state.back
  if (typeof back === 'string') {
    const previous = router.resolve(back)
    if (previous.name === 'Schedules' && previous.query.eventId === String(preselectedEvent)) {
      router.back()
      return
    }
  }
  void router.push({ name: 'Schedules', query: { eventId: preselectedEvent } })
}

async function loadEventOptions() {
  const res = await get('/events', { size: 100 })
  if (res.code === 200) {
    eventOptions.value = res.data.records || []
    if (queryParams.eventId && !eventOptions.value.some(event => event.id === queryParams.eventId)) {
      eventOptions.value.push((await get(`/events/${queryParams.eventId}`)).data)
    }
  }
}

const typeNameMap: Record<string, string> = {
  TRACK: '径赛', FIELD: '田赛', BALL: '球类',
  WATER: '水上', SWIMMING: '游泳', OTHER: '其他'
}
const genderNameMap: Record<number, string> = { 0: '不限', 1: '男', 2: '女' }

function typeNameOf(type: string): string {
  return typeNameMap[type] || type || '-'
}

function scoreTypeNameOf(scoreType: string): string {
  const map: Record<string, string> = {
    TIME: '计时',
    DISTANCE: '计距',
    SCORE: '计分',
    WIN_LOSS: '胜负'
  }
  return map[scoreType] || scoreType || '-'
}

function genderNameOf(limit: number): string {
  return genderNameMap[limit] ?? '不限'
}

function eventNameOf(eventId: number): string {
  return eventOptions.value.find((e: any) => e.id === eventId)?.name || '-'
}

function projectCount(item: { participationMode?: string }, count?: number) {
  return (count ?? 0) + (item.participationMode === 'TEAM' ? '队' : '人')
}

async function loadData() {
  loading.value = true
  try {
    const res = await get('/sport-items', queryParams)
    if (res.code === 200) {
      tableData.value = res.data.records
      total.value = res.data.total
    }
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  queryParams.eventId = fromSchedule ? preselectedEvent : null
  queryParams.name = ''
  queryParams.current = 1
  loadData()
}

function handleAdd() {
  editingId.value = null
  dialogTitle.value = '新增项目'
  Object.assign(formData, {
    eventId: queryParams.eventId, name: '', type: 'TRACK',
    genderLimit: 0, maxParticipants: 100, maxPerCollege: 0, rules: '',
    participationMode: 'INDIVIDUAL', minTeamSize: 2, maxTeamSize: 2,
    scoreType: 'SCORE', requiresMatch: null, scoreUnit: '分', sortRule: 'DESC',
    responsibleCoachId: null
  })
  dialogVisible.value = true
}

function onScoreTypeChange(type: string) {
  const preset: Record<string, { unit: string; sort: string }> = {
    TIME: { unit: '秒', sort: 'ASC' },
    DISTANCE: { unit: '米', sort: 'DESC' },
    SCORE: { unit: '分', sort: 'DESC' },
    WIN_LOSS: { unit: '局', sort: 'DESC' }
  }
  const p = preset[type]
  if (p) {
    formData.scoreUnit = p.unit
    formData.sortRule = p.sort
  }
}

function handleEdit(row: any) {
  editingId.value = row.id
  dialogTitle.value = '编辑项目'
  Object.assign(formData, { ...row, requiresMatch: row.requiresMatch ?? null, responsibleCoachId: row.responsibleCoachId ?? null })
  dialogVisible.value = true
}

async function handleSubmit() {
  if (!formRef.value || submitLoading.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (editingId.value) {
        await put(`/sport-items/${editingId.value}`, { ...formData, maxPerCollege: collegeEvent.value ? formData.maxPerCollege : 0 })
        ElMessage.success('更新成功')
      } else {
        await post('/sport-items', { ...formData, maxPerCollege: collegeEvent.value ? formData.maxPerCollege : 0 })
        ElMessage.success('创建成功')
      }
      dialogVisible.value = false
      loadData()
    } finally {
      submitLoading.value = false
    }
  })
}

async function handleDelete(row: any) {
  await ElMessageBox.confirm('确定要删除该项目吗？', '提示', { type: 'warning' })
  await del(`/sport-items/${row.id}`)
  ElMessage.success('删除成功')
  loadData()
}
</script>
