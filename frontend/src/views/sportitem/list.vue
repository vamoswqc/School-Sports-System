<template>
  <div :class="isEmbedded ? 'management-page embedded-pane' : 'page-container management-page'">
    <el-card shadow="never" :class="isEmbedded ? 'embedded-card' : 'management-panel'">
      <template v-if="!isEmbedded" #header>
        <div class="management-heading">
          <div>
            <h1>赛事项目安排</h1>
            <p v-if="fromSchedule && scopedEventName" class="management-heading-note">{{ scopedEventName }}</p>
          </div>
          <el-button v-if="fromSchedule" @click="backToSchedules">返回赛程安排</el-button>
        </div>
      </template>
      <!-- 搜索表单 -->
      <div class="item-toolbar">
        <el-form :inline="true" class="search-form" @submit.prevent="loadData">
          <el-form-item v-if="!isEmbedded && !fromSchedule" label="赛事">
            <el-select v-model="queryParams.eventId" placeholder="全部赛事" clearable filterable style="width: 210px">
              <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="项目名称">
            <el-input v-model="queryParams.name" placeholder="搜索项目名称" clearable style="width: 180px" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
            <el-button @click="resetQuery">重置</el-button>
          </el-form-item>
        </el-form>
        <el-button v-if="canAddEmbeddedItem" type="primary" @click="handleAdd">
          <el-icon><Plus /></el-icon>新增项目
        </el-button>
      </div>

      <!-- 项目卡片网格 -->
      <div v-loading="loading">
        <div v-if="tableData.length" class="project-card-grid">
          <article v-for="row in tableData" :key="row.id" class="project-card" :class="`project-card--${row.type?.toLowerCase() || 'other'}`">
            <header class="project-card-header">
              <div class="project-card-heading">
                <span class="project-card-glyph" aria-hidden="true"><SportGlyph :name="row.name" :type="row.type" :size="24" /></span>
                <div>
                  <h3 class="project-card-title">{{ row.name }}</h3>
                  <div class="management-meta">
                    {{ typeNameOf(row.type) }}
                    <template v-if="!isEmbedded && !fromSchedule"> · {{ eventNameOf(row.eventId) }}</template>
                  </div>
                </div>
              </div>
              <el-tag class="management-status" :type="row.status === 1 ? 'success' : 'info'" round disable-transitions>
                {{ row.status === 1 ? '已启用' : '已停用' }}
              </el-tag>
            </header>

            <div class="project-tag-row">
              <el-tag size="small" effect="plain" type="info">
                {{ row.participationMode === 'TEAM' ? `团队 · ${row.minTeamSize}–${row.maxTeamSize}人` : '个人项目' }}
              </el-tag>
              <el-tag size="small" effect="plain" type="info">{{ genderNameOf(row.genderLimit) }}</el-tag>
              <el-tag size="small" effect="plain" type="primary">
                {{ scoreTypeNameOf(row.scoreType) }}{{ row.scoreUnit ? `（${row.scoreUnit}）` : '' }}
              </el-tag>
              <el-tag size="small" effect="plain" type="success">{{ formatNameOf(row) }}</el-tag>
            </div>

            <dl class="project-facts">
              <div>
                <dt>报名名额</dt>
                <dd>
                  已报 <strong>{{ projectCount(row, row.currentParticipants) }}</strong>
                  <span> · 上限 {{ row.maxParticipants ? projectCount(row, row.maxParticipants) : '不限' }}</span>
                  <span v-if="row.maxPerCollege > 0"> · 每学院 {{ projectCount(row, row.maxPerCollege) }}</span>
                </dd>
              </div>
              <div>
                <dt>项目负责人</dt>
                <dd>
                  <el-tag v-if="row.responsibleCoachName" size="small" type="primary" effect="plain">
                    {{ row.responsibleCoachName }}
                  </el-tag>
                  <span v-else class="management-meta">未指派</span>
                </dd>
              </div>
              <div v-if="row.rules">
                <dt>比赛规则</dt>
                <dd class="project-rules-line">{{ row.rules }}</dd>
              </div>
            </dl>

            <footer v-if="canAssignCoachForRow(row) || canEditRow(row)" class="project-card-footer">
              <el-button v-if="canAssignCoachForRow(row)" type="primary" link @click="openAssignCoach(row)">指派负责人</el-button>
              <el-button v-if="canEditRow(row)" type="primary" link @click="handleEdit(row)">编辑</el-button>
              <el-dropdown v-if="canEditRow(row)" trigger="click" @command="cmd => handleItemCommand(row, String(cmd))">
                <el-button link class="more-op-btn">更多<el-icon class="el-icon--right"><ArrowDown /></el-icon></el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="toggle">{{ row.status === 1 ? '停用项目' : '启用项目' }}</el-dropdown-item>
                    <el-dropdown-item command="delete">删除项目</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </footer>
          </article>
        </div>
        <el-empty v-else-if="!loading" :image-size="72" description="暂无运动项目">
          <el-button v-if="canAddEmbeddedItem" type="primary" @click="handleAdd">新增项目</el-button>
        </el-empty>
      </div>

      <!-- 分页 -->
      <el-pagination
        v-if="total > queryParams.size || queryParams.size !== 10"
        class="mt-20 management-pagination"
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
          <el-select v-model="formData.eventId" placeholder="请选择" filterable :disabled="isEmbedded || fromSchedule">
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
        <el-form-item label="比赛赛制">
          <el-select v-model="selectedFormat" placeholder="请选择赛制" style="width: 100%">
            <el-option label="分组排名赛（同场计时/计距/计分）" value="RANKING" />
            <el-option label="多方同场积分/竞速赛（多队同场排位）" value="MULTI_PARTY" />
            <el-option label="两两淘汰对阵赛（1v1 逐轮晋级）" value="KNOCKOUT" />
            <el-option label="多方单循环赛（全两两交锋积分）" value="ROUND_ROBIN" />
          </el-select>
          <div class="management-meta">淘汰赛、单循环赛仅用于“胜负”计分；排名赛、同场赛用于计时、计距、计分。</div>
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
        <el-form-item v-if="userStore.isEventOrganizer" label="项目负责人" prop="responsibleCoachId">
          <el-select v-model="formData.responsibleCoachId" placeholder="选择体育学院或体育部教师" clearable filterable style="width: 100%">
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

    <!-- 快捷指派项目负责人弹窗 -->
    <el-dialog v-model="assignDialogVisible" title="指派项目负责人" width="460px" destroy-on-close>
      <el-form label-width="96px">
        <el-form-item label="运动项目">
          <strong>{{ assigningItem?.name }}</strong>
        </el-form-item>
        <el-form-item label="项目负责人">
          <el-select v-model="assignCoachId" placeholder="选择体育学院/体育部已启用教师" clearable filterable style="width: 100%">
            <el-option v-for="coach in coachOptions" :key="coach.id" :value="coach.id"
              :label="`${coach.name}（${coach.username}）${coach.college ? ' · ' + coach.college : ''}`" />
          </el-select>
        </el-form-item>
      </el-form>
      <p class="management-meta">可选体育学院或体育部教师。负责人负责开赛后的场次管理、比分与成绩录入及校纪录申报；留空则取消指派。</p>
      <template #footer>
        <el-button @click="assignDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="assignLoading" @click="submitAssignCoach">保存指派</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, reactive, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import { ArrowDown } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { get, post, put, del } from '@/utils/request'
import SportGlyph from '@/components/SportGlyph.vue'

const props = defineProps<{ embeddedEventId?: number; eventStatus?: number; active?: boolean }>()
const isEmbedded = computed(() => !!props.embeddedEventId)

function resolveEventStatus(eventId?: number | null) {
  if (isEmbedded.value && props.eventStatus != null) return props.eventStatus
  if (!eventId) return undefined
  return eventOptions.value.find(event => event.id === eventId)?.status
}

const canAddEmbeddedItem = computed(() => {
  if (!userStore.isEventOrganizer) return false
  if (!isEmbedded.value) return true
  return [1, 2].includes(props.eventStatus ?? 0)
})

function canEditRow(row: any) {
  if (!userStore.isEventOrganizer) return false
  const status = resolveEventStatus(row?.eventId)
  return status == null ? !isEmbedded.value : [1, 2].includes(status)
}

function canAssignCoachForRow(row: any) {
  if (!userStore.isEventOrganizer) return false
  const status = resolveEventStatus(row?.eventId)
  return status == null ? !isEmbedded.value : [1, 2, 3].includes(status)
}

const userStore = useUserStore()
const route = useRoute()
const router = useRouter()
const preselectedEvent = !props.embeddedEventId && typeof route.query.eventId === 'string' ? Number(route.query.eventId) : null
const fromSchedule = !props.embeddedEventId && userStore.isEventOrganizer && route.query.fromSchedule === '1' && Number.isSafeInteger(preselectedEvent) && (preselectedEvent ?? 0) > 0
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
  eventId: props.embeddedEventId ?? (preselectedEvent && Number.isSafeInteger(preselectedEvent) && preselectedEvent > 0 ? preselectedEvent : null),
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
  competitionFormat: null as string | null,
  scoreUnit: '分',
  sortRule: 'DESC',
  responsibleCoachId: null as number | null
})
const selectedFormat = computed({
  get() {
    if (formData.competitionFormat) return formData.competitionFormat
    const needs = formData.requiresMatch ?? (formData.type === 'BALL' || formData.scoreType === 'WIN_LOSS')
    return needs ? 'KNOCKOUT' : 'RANKING'
  },
  set(val: string) {
    formData.competitionFormat = val
    formData.requiresMatch = val === 'KNOCKOUT' || val === 'ROUND_ROBIN'
  }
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
  if (!isEmbedded.value) {
    const event = eventOptions.value.find(event => event.id === preselectedEvent)
    if (fromSchedule && route.query.create === '1' && [1, 2].includes(event?.status)) handleAdd()
  }
})

watch(() => props.embeddedEventId, id => {
  if (!id) return
  queryParams.eventId = id
  queryParams.current = 1
  void loadData()
})

// 工作台切回本标签时保留筛选与页码，只刷新数据
watch(() => props.active, active => {
  if (active) void loadData()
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
    ElMessage.success('项目负责人指派已更新')
    assignDialogVisible.value = false
    loadData()
  } finally {
    assignLoading.value = false
  }
}

function backToSchedules() {
  if (preselectedEvent && Number.isSafeInteger(preselectedEvent)) {
    void router.push({ name: 'EventDetail', params: { id: preselectedEvent }, query: { tab: 'schedules' } })
    return
  }
  void router.push({ name: 'Schedules' })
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

const formatNameMap: Record<string, string> = {
  RANKING: '分组排名赛',
  MULTI_PARTY: '多方同场赛',
  KNOCKOUT: '两两淘汰赛',
  ROUND_ROBIN: '单循环赛'
}

function formatNameOf(row: { competitionFormat?: string; requiresMatch?: boolean; type?: string; scoreType?: string }): string {
  if (row.competitionFormat && formatNameMap[row.competitionFormat]) return formatNameMap[row.competitionFormat]
  const needs = row.requiresMatch ?? (row.type === 'BALL' || row.scoreType === 'WIN_LOSS')
  return needs ? '两两淘汰赛' : '分组排名赛'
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
  queryParams.eventId = props.embeddedEventId ?? (fromSchedule ? preselectedEvent : null)
  queryParams.name = ''
  queryParams.current = 1
  loadData()
}

function handleItemCommand(row: any, command: string) {
  if (command === 'toggle') void handleToggleStatus(row)
  else if (command === 'delete') void handleDelete(row)
}

async function handleToggleStatus(row: any) {
  await post(`/sport-items/${row.id}/toggle-status`)
  ElMessage.success(row.status === 1 ? '项目已停用' : '项目已启用')
  loadData()
}

function handleAdd() {
  editingId.value = null
  dialogTitle.value = '新增项目'
  Object.assign(formData, {
    eventId: queryParams.eventId, name: '', type: 'TRACK',
    genderLimit: 0, maxParticipants: 100, maxPerCollege: 0, rules: '',
    participationMode: 'INDIVIDUAL', minTeamSize: 2, maxTeamSize: 2,
    scoreType: 'SCORE', requiresMatch: null, competitionFormat: null, scoreUnit: '分', sortRule: 'DESC',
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
  Object.assign(formData, { ...row, requiresMatch: row.requiresMatch ?? null, competitionFormat: row.competitionFormat ?? null, responsibleCoachId: row.responsibleCoachId ?? null })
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

<style scoped>
.embedded-card {
  border: 0;
  background: transparent;
}

.embedded-card :deep(> .el-card__body) {
  padding: 4px 0 0;
}

.item-toolbar {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: flex-start;
  gap: 10px 16px;
  margin-bottom: 14px;
}

.item-toolbar .search-form {
  margin-bottom: 0;
}

.project-card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 300px), 1fr));
  gap: 12px;
}

.project-card {
  --project-accent: #0f766e;
  --project-accent-soft: #e8f2ef;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px 18px;
  border: 1px solid var(--management-border, #dde3e1);
  border-radius: 12px;
  background: linear-gradient(180deg, #fff 0%, #fcfdfd 100%);
  transition: border-color .16s, box-shadow .16s, transform .16s;
}

.project-card--field, .project-card--ball { --project-accent: #8a551d; --project-accent-soft: #fbf1e2; }
.project-card--swimming, .project-card--water { --project-accent: #1d6fa5; --project-accent-soft: #e8f2f9; }
.project-card--other { --project-accent: #6d4a9e; --project-accent-soft: #f2edf8; }


.project-card:hover {
  border-color: #b7d7cb;
  box-shadow: 0 8px 20px rgb(24 55 61 / 7%);
  transform: translateY(-2px);
}

.project-card-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 10px;
}

.project-card-heading {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  min-width: 0;
}

.project-card-glyph {
  display: grid;
  flex: none;
  place-items: center;
  width: 42px;
  height: 42px;
  border-radius: 12px;
  color: var(--project-accent, var(--management-accent));
  background: var(--project-accent-soft, var(--app-brand-soft));
  box-shadow: inset 0 0 0 1px rgb(255 255 255 / 50%);
}

.project-card-title {
  margin: 0;
  font-size: 16px;
  color: var(--management-ink, #1f2a30);
}

.project-tag-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.project-facts {
  display: grid;
  gap: 6px;
  margin: 0;
  font-size: 13px;
}

.project-facts > div {
  display: grid;
  grid-template-columns: 72px 1fr;
  gap: 8px;
  align-items: baseline;
}

.project-facts dt {
  color: var(--management-muted, #5f7078);
}

.project-facts dd {
  margin: 0;
  color: var(--management-ink, #1f2a30);
}

.project-rules-line {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  color: var(--management-muted, #5f7078);
}

.project-card-footer {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: auto;
  padding-top: 10px;
  border-top: 1px solid var(--management-border, #dde3e1);
}

.project-card-footer .more-op-btn {
  margin-left: auto;
  color: var(--management-muted, #5f7078);
  font-size: 13px;
}
</style>
