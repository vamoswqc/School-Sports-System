<template>
  <div class="page-container management-page" v-loading="loading">
    <el-card shadow="never" class="management-panel workspace-header-card">
      <div class="management-heading">
        <div class="management-title">
          <span class="management-title-icon"><el-icon :size="21"><Trophy /></el-icon></span>
          <div>
            <h1>{{ eventData.name || '赛事工作台' }}</h1>
            <div v-if="eventData.id" class="workspace-meta">
              <el-tag class="management-status" :type="managementStatusType(eventData)" round disable-transitions>
                {{ registrationStatus(eventData, true) ?? eventData.statusName }}
              </el-tag>
              <span class="management-meta">
                {{ eventData.typeName || '—' }} · {{ eventData.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}
              </span>
            </div>
          </div>
        </div>
        <div class="management-actions">
          <el-button @click="router.push({ name: 'Events' })">
            <el-icon><ArrowLeft /></el-icon>返回赛事管理
          </el-button>
          <el-button v-if="[1, 2].includes(eventData.status)" @click="openEdit">编辑赛事</el-button>
          <el-button v-if="eventData.status === 1" type="success" @click="runAction('publish', '发布')">发布赛事</el-button>
          <el-button v-if="eventData.status === 1" type="danger" plain @click="removeEvent">删除草稿</el-button>
          <el-button v-if="canCloseRegistration" type="warning" plain @click="closeRegistration">截止报名</el-button>
          <el-tooltip v-if="eventData.status === 2" :disabled="canStartEvent" :content="startDisabledReason">
            <span>
              <el-button type="success" :disabled="!canStartEvent" @click="runAction('start', '开始')">正式开赛</el-button>
            </span>
          </el-tooltip>
          <el-button v-if="eventData.status === 3" type="success" @click="runAction('finish', '结束')">结束赛事</el-button>
          <el-button v-if="[2, 3].includes(eventData.status)" type="danger" plain @click="cancelEvent">取消赛事</el-button>
          <el-button v-if="eventData.status === 4" type="primary" plain :loading="cloning" @click="cloneEvent">
            复制为新草稿
          </el-button>
          <template v-if="eventData.status === 5">
            <el-button type="primary" :loading="cloning" @click="cloneEvent">复制重办</el-button>
            <el-button type="danger" plain @click="removeEvent">删除赛事</el-button>
          </template>
        </div>
      </div>

      <!-- 赛事阶段流转条 -->
      <ol v-if="eventData.id && eventData.status !== 5" class="lifecycle-stepper" aria-label="赛事阶段进度">
        <li v-for="(step, idx) in lifecycleSteps" :key="step.key" class="lifecycle-step"
          :class="{ 'is-done': idx < currentStageIndex, 'is-active': idx === currentStageIndex }">
          <span class="lifecycle-dot">{{ idx < currentStageIndex ? '✓' : idx + 1 }}</span>
          <span class="lifecycle-label">{{ step.label }}</span>
        </li>
      </ol>

      <!-- 报名 / 待排程阶段的筹备进度检查清单 -->
      <div v-if="eventData.status === 2 && prep" class="prep-checklist"
        :class="{ 'is-ready': prep.readyToStart, 'is-attention': prep.registrationClosed && !prep.readyToStart }">
        <div class="prep-head">
          <strong>{{ prepHeadline }}</strong>
          <span class="prep-sub">{{ prepSubline }}</span>
        </div>
        <div class="prep-items">
          <button type="button" class="prep-chip" :class="prep.registrationClosed ? 'is-ok' : 'is-wait'"
            @click="changeTab('registrations')">
            <span class="prep-chip-title">报名状态</span>
            <strong>{{ registrationCountdownText }}</strong>
          </button>
          <button type="button" class="prep-chip"
            :class="prep.pendingRegistrationCount === 0 ? 'is-ok' : 'is-warn'"
            @click="changeTab('registrations')">
            <span class="prep-chip-title">报名审核</span>
            <strong>
              {{ prep.pendingRegistrationCount > 0 ? `待审 ${prep.pendingRegistrationCount} 条` : `已审完（${prep.approvedRegistrationCount} 人/队）` }}
            </strong>
          </button>
          <button type="button" class="prep-chip"
            :class="prep.activeItemCount > 0 && prep.scheduledItemCount >= prep.activeItemCount ? 'is-ok' : 'is-wait'"
            @click="changeTab('schedules')">
            <span class="prep-chip-title">赛程编排</span>
            <strong>{{ prep.scheduledItemCount }} / {{ prep.activeItemCount }} 个项目</strong>
          </button>
          <button v-if="prep.matchRequiredItemCount > 0" type="button" class="prep-chip"
            :class="prep.totalScheduleCount > 0 && prep.unpairedMatchSlotCount === 0 ? 'is-ok' : 'is-warn'"
            @click="changeTab('matches')">
            <span class="prep-chip-title">对阵编排</span>
            <strong>
              {{ prep.unpairedMatchSlotCount > 0 ? `${prep.unpairedMatchSlotCount} 场待编对阵` : '对抗场次已排妥' }}
            </strong>
          </button>
          <button type="button" class="prep-chip"
            :class="prep.totalScheduleCount > 0 && prep.publishedScheduleCount === prep.totalScheduleCount ? 'is-ok' : 'is-wait'"
            @click="changeTab('schedules')">
            <span class="prep-chip-title">赛程发布</span>
            <strong>
              {{ prep.totalScheduleCount > 0 ? `已发布 ${prep.publishedScheduleCount} / ${prep.totalScheduleCount} 场` : '尚未生成赛程' }}
            </strong>
          </button>
        </div>
      </div>

      <div v-else-if="eventData.status === 4" class="archived-notice">
        本赛事已结束归档，各项数据已锁定，仅支持查阅与导出；如需开展新一届赛事，可点击右上角「复制为新草稿」。
      </div>
      <div v-else-if="eventData.status === 5" class="archived-notice is-cancelled">
        本赛事已取消，历史记录已保留归档；如需重新筹办，可点击「复制重办」快速创建草稿，或直接删除该取消记录。
      </div>

      <dl v-if="eventData.id" class="workspace-facts">
        <div><dt>比赛日期</dt><dd>{{ dateText }}</dd></div>
        <div><dt>报名时间</dt><dd>{{ eventData.regStartDate || '—' }} 至 {{ eventData.regEndDate || '—' }}</dd></div>
        <div><dt>举办地点</dt><dd>{{ eventData.location || '待定' }}</dd></div>
        <div><dt>主办单位</dt><dd>{{ eventData.organizer || '—' }}</dd></div>
        <div v-if="eventData.contactPhone"><dt>联系电话</dt><dd>{{ eventData.contactPhone }}</dd></div>
      </dl>
    </el-card>

    <el-card shadow="never" class="management-panel mt-20">
      <!-- lazy：首次进入标签时才加载；已加载的标签保持挂载，切换后不丢筛选、页码与滚动位置 -->
      <el-tabs :model-value="activeTab" @update:model-value="changeTab">
        <el-tab-pane label="运动项目" name="items" lazy>
          <SportItemList :active="activeTab === 'items'" :embedded-event-id="eventId" :event-status="eventData.status" />
        </el-tab-pane>
        <el-tab-pane label="报名管理" name="registrations" lazy>
          <RegistrationList :active="activeTab === 'registrations'" :embedded-event-id="eventId" :event-status="eventData.status" />
        </el-tab-pane>
        <el-tab-pane label="赛程安排" name="schedules" lazy>
          <ScheduleList :active="activeTab === 'schedules'" :embedded-event-id="eventId" :event-status="eventData.status" />
        </el-tab-pane>
        <el-tab-pane label="对阵编排" name="matches" lazy>
          <MatchList :active="activeTab === 'matches'" :embedded-event-id="eventId" :event-status="eventData.status" />
        </el-tab-pane>
        <el-tab-pane label="成绩总览" name="results" lazy>
          <ResultList :active="activeTab === 'results'" :embedded-event-id="eventId" :event-status="eventData.status" />
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog v-model="editDialogVisible" title="编辑赛事" width="min(600px, calc(100vw - 24px))" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="rules" class="management-editor" label-position="top">
        <el-form-item label="赛事名称" prop="name" class="management-editor-wide">
          <el-input v-model="formData.name" maxlength="100" show-word-limit placeholder="请输入赛事名称" />
        </el-form-item>
        <el-form-item label="参赛范围">
          <el-select v-model="formData.participationScope" :disabled="formData.status !== 1">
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
        <el-button @click="editDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="submitEdit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, defineAsyncComponent, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Trophy } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import dayjs from 'dayjs'
import { del, get, post, put } from '@/utils/request'
import { isPendingSchedule, managementStatusType, registrationStatus } from './registrationStatus'

const SportItemList = defineAsyncComponent(() => import('@/views/sportitem/list.vue'))
const RegistrationList = defineAsyncComponent(() => import('@/views/registration/list.vue'))
const ScheduleList = defineAsyncComponent(() => import('@/views/schedule/list.vue'))
const MatchList = defineAsyncComponent(() => import('@/views/match/list.vue'))
const ResultList = defineAsyncComponent(() => import('@/views/result/list.vue'))

interface PreparationSummary {
  registrationClosed: boolean
  activeItemCount: number
  pendingRegistrationCount: number
  approvedRegistrationCount: number
  scheduledItemCount: number
  totalScheduleCount: number
  publishedScheduleCount: number
  matchRequiredItemCount: number
  unpairedMatchSlotCount: number
  readyToStart: boolean
}

const props = defineProps<{ eventId: number }>()
const route = useRoute()
const router = useRouter()

type WorkspaceTab = 'items' | 'registrations' | 'schedules' | 'matches' | 'results'
const validTabs = new Set<WorkspaceTab>(['items', 'registrations', 'schedules', 'matches', 'results'])
const activeTab = computed<WorkspaceTab>(() => {
  const raw = typeof route.query.tab === 'string' ? (route.query.tab as WorkspaceTab) : 'items'
  return validTabs.has(raw) ? raw : 'items'
})

const loading = ref(false)
const cloning = ref(false)
const eventData = ref<any>({})
const editDialogVisible = ref(false)
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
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

const lifecycleSteps = [
  { key: 'draft', label: '草稿筹备' },
  { key: 'registering', label: '开放报名' },
  { key: 'scheduling', label: '待排程发布' },
  { key: 'ongoing', label: '比赛进行中' },
  { key: 'ended', label: '已结束归档' }
]

const currentStageIndex = computed(() => {
  const status = eventData.value.status
  if (status === 1) return 0
  if (status === 2) return isPendingSchedule(eventData.value) ? 2 : 1
  if (status === 3) return 3
  if (status === 4) return 4
  return 0
})

const prep = computed<PreparationSummary | null>(() => eventData.value.preparation || null)

const dateText = computed(() => {
  const { startDate, endDate } = eventData.value
  if (startDate && endDate && startDate !== endDate) return `${startDate} 至 ${endDate}`
  return startDate || endDate || '待定'
})

const todayStr = computed(() => dayjs().format('YYYY-MM-DD'))

const canCloseRegistration = computed(() =>
  eventData.value.status === 2 && !isPendingSchedule(eventData.value)
)

const canStartEvent = computed(() => {
  if (eventData.value.status !== 2) return false
  if (!isPendingSchedule(eventData.value)) return false
  if (prep.value && prep.value.pendingRegistrationCount > 0) return false
  return true
})

const startDisabledReason = computed(() => {
  if (!isPendingSchedule(eventData.value)) {
    return `需在报名截止日期（${eventData.value.regEndDate || '待定'}）之后，或先点击「截止报名」后才可正式开赛`
  }
  if (prep.value && prep.value.pendingRegistrationCount > 0) {
    return `当前还有 ${prep.value.pendingRegistrationCount} 条报名待审核，请先处理完毕`
  }
  return ''
})

const registrationCountdownText = computed(() => {
  if (!eventData.value.regEndDate) return '报名时间待定'
  if (isPendingSchedule(eventData.value)) return '报名已截止'
  if (eventData.value.regStartDate && todayStr.value < eventData.value.regStartDate) {
    return `${eventData.value.regStartDate} 开放报名`
  }
  const diff = dayjs(eventData.value.regEndDate).diff(dayjs(todayStr.value), 'day')
  if (diff === 0) return '今日 24:00 截止'
  return `剩余 ${diff} 天截止`
})

const prepHeadline = computed(() => {
  if (!prep.value) return ''
  if (!prep.value.registrationClosed) return '当前处于报名阶段'
  if (prep.value.readyToStart) return '报名已截止 · 赛程已全部发布，可正式开赛'
  return '报名已截止 · 请完成以下筹备后发布赛程并开赛'
})

const prepSubline = computed(() => {
  if (!prep.value) return ''
  if (!prep.value.registrationClosed) {
    return '可点击右上角「截止报名」提前锁定名单，也可预先编排赛程草稿'
  }
  if (prep.value.pendingRegistrationCount > 0) {
    return `请处理 ${prep.value.pendingRegistrationCount} 条待审报名，完成后即可发布赛程`
  }
  if (prep.value.totalScheduleCount === 0) {
    return '名单已审定，请进入「赛程安排」编排并发布赛程'
  }
  if (prep.value.unpairedMatchSlotCount > 0) {
    return `尚有 ${prep.value.unpairedMatchSlotCount} 个对抗场次待排定对阵，完成后即可发布`
  }
  if (prep.value.publishedScheduleCount < prep.value.totalScheduleCount) {
    return `尚有 ${prep.value.totalScheduleCount - prep.value.publishedScheduleCount} 场赛程为草稿，请前往发布`
  }
  return '赛前准备已完成，可点击右上角「正式开赛」'
})

watch(() => props.eventId, () => {
  void loadEvent()
}, { immediate: true })

async function loadEvent() {
  if (!props.eventId) return
  loading.value = true
  try {
    const res = await get(`/events/${props.eventId}`)
    eventData.value = res.data || {}
  } finally {
    loading.value = false
  }
}

function changeTab(tab: string | number) {
  const next = String(tab) as WorkspaceTab
  if (!validTabs.has(next) || next === activeTab.value) return
  void router.replace({
    name: 'EventDetail',
    params: { id: props.eventId },
    query: next === 'items' ? {} : { tab: next }
  })
  void loadEvent()
}

function openEdit() {
  Object.assign(formData, { participationScope: 'OPEN' }, eventData.value)
  editDialogVisible.value = true
}

async function submitEdit() {
  if (!formRef.value || submitLoading.value) return
  await formRef.value.validate(async valid => {
    if (!valid) return
    submitLoading.value = true
    try {
      await put(`/events/${props.eventId}`, formData)
      ElMessage.success('更新成功')
      editDialogVisible.value = false
      await loadEvent()
    } finally {
      submitLoading.value = false
    }
  })
}

async function closeRegistration() {
  await ElMessageBox.confirm(
    '提前截止报名后，学生端将立即停止提交新报名，赛事进入「待排程」阶段，您可以立刻审定名单并发布赛程。确定继续吗？',
    '截止报名确认',
    { type: 'warning', confirmButtonText: '确认截止', cancelButtonText: '再等等' }
  )
  await post(`/events/${props.eventId}/close-registration`)
  ElMessage.success('报名已截止，现已进入待排程阶段')
  await loadEvent()
}

async function runAction(action: 'publish' | 'start' | 'finish', label: string) {
  const hint = action === 'finish'
    ? '结束赛事后将锁定本项目设置、报名、赛程、对阵与成绩，归档为历史赛事，确定要结束吗？'
    : `确定要${label}该赛事吗？`
  await ElMessageBox.confirm(hint, '提示', { type: 'warning' })
  await post(`/events/${props.eventId}/${action}`)
  ElMessage.success(`${label}赛事成功`)
  await loadEvent()
}

async function cancelEvent() {
  await ElMessageBox.confirm('取消后关联的待审核或已通过报名、未结束赛程与对阵将一并取消。确定继续吗？', '提示', { type: 'warning' })
  await post(`/events/${props.eventId}/cancel`)
  ElMessage.success('取消成功')
  await loadEvent()
}

async function cloneEvent() {
  const isCancelled = eventData.value.status === 5
  await ElMessageBox.confirm(
    isCancelled
      ? '将基于该赛事的基本信息与有效运动项目创建一场全新草稿赛事（不含原取消的报名和赛程），方便调整日期后重新发布。确定继续吗？'
      : '将复制该赛事的基本信息与有效运动项目生成新草稿赛事，方便快速筹办新一届赛事。确定继续吗？',
    isCancelled ? '复制重办' : '复制为新草稿',
    { type: 'info' }
  )
  cloning.value = true
  try {
    const res = await post<number>(`/events/${props.eventId}/clone`)
    ElMessage.success('已创建新草稿赛事，请核对日期后发布')
    if (res.data) {
      await router.push({ name: 'EventDetail', params: { id: res.data } })
    }
  } finally {
    cloning.value = false
  }
}

async function removeEvent() {
  const isCancelled = eventData.value.status === 5
  await ElMessageBox.confirm(
    isCancelled ? '确定要删除这条已取消的赛事记录吗？删除后将不再在列表中显示。' : '确定要删除该草稿赛事吗？关联的运动项目、公告、报名等数据也会一并删除，删除后不可恢复。',
    '删除确认',
    { type: 'warning' }
  )
  await del(`/events/${props.eventId}`)
  ElMessage.success('删除成功')
  await router.push({ name: 'Events' })
}
</script>

<style scoped>
.workspace-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 10px;
  margin-top: 6px;
}

.lifecycle-stepper {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 8px;
  list-style: none;
  margin: 16px 0 0;
  padding: 12px 14px;
  border-radius: 10px;
  background: #f8f9f7;
  border: 1px solid #e3efec;
}

.lifecycle-step {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #7d9299;
  min-width: 0;
}

.lifecycle-dot {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 600;
  flex-shrink: 0;
  background: #e5eff0;
  color: #6f848c;
}

.lifecycle-step.is-done {
  color: #197a6e;
}

.lifecycle-step.is-done .lifecycle-dot {
  background: #d9f3ec;
  color: #0f766e;
}

.lifecycle-step.is-active {
  color: #133b44;
  font-weight: 600;
}

.lifecycle-step.is-active .lifecycle-dot {
  background: #0f766e;
  color: #fff;
}

.lifecycle-label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.prep-checklist {
  margin-top: 12px;
  padding: 12px 14px;
  border-radius: 10px;
  border: 1px solid #d9ebe6;
  background: #fbfdfc;
}

.prep-checklist.is-attention {
  border-color: #f0d7a8;
  background: #fffcf5;
}

.prep-checklist.is-ready {
  border-color: #bfe6d7;
  background: #f2fbf7;
}

.prep-head {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  justify-content: space-between;
  gap: 6px 14px;
  margin-bottom: 10px;
}

.prep-head strong {
  font-size: 14px;
  color: #1f2a30;
}

.prep-sub {
  font-size: 12px;
  color: #637981;
}

.prep-items {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.prep-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  border-radius: 8px;
  border: 1px solid #d9e7e5;
  background: #fff;
  cursor: pointer;
  font-size: 12px;
  color: #365059;
  transition: border-color 0.16s, background-color 0.16s;
}

.prep-chip:hover {
  border-color: #0f766e;
  background: #f3faf8;
}

.prep-chip-title {
  color: #6d838b;
}

.prep-chip strong {
  font-weight: 600;
  color: #1e3d47;
}

.prep-chip.is-ok {
  border-color: #c2e7d9;
  background: #f4fcf8;
}

.prep-chip.is-ok strong {
  color: #137a67;
}

.prep-chip.is-warn {
  border-color: #f3d299;
  background: #fff9ec;
}

.prep-chip.is-warn strong {
  color: #b76e00;
}

.archived-notice {
  margin-top: 12px;
  padding: 10px 14px;
  border-radius: 8px;
  background: #f4f7f8;
  border: 1px solid #e1e8eb;
  color: #556b73;
  font-size: 13px;
}

.archived-notice.is-cancelled {
  background: #fef5f5;
  border-color: #f6d5d5;
  color: #9e3d3d;
}

.workspace-facts {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 28px;
  margin: 16px 0 0;
  padding-top: 14px;
  border-top: 1px solid var(--management-border, #dde3e1);
  font-size: 13px;
}

.workspace-facts > div {
  display: grid;
  gap: 3px;
}

.workspace-facts dt {
  color: var(--management-muted, #5f7078);
  font-size: 12px;
}

.workspace-facts dd {
  margin: 0;
  color: var(--management-ink, #1f2a30);
  font-weight: 500;
}

.mt-20 {
  margin-top: 18px;
}

@media (max-width: 760px) {
  .lifecycle-stepper {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
