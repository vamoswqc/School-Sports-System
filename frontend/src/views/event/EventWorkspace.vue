<template>
  <div class="page-container management-page" v-loading="loading">
    <el-card shadow="never" class="management-panel workspace-header-card">
      <div class="management-heading">
        <div class="management-title">
          <span class="management-title-icon"><el-icon :size="21"><Trophy /></el-icon></span>
          <div>
            <h1>{{ eventData.name || '赛事工作台' }}</h1>
            <div v-if="eventData.id" class="workspace-meta">
              <el-tag class="management-status" :type="managementStatusType(eventData.status)" round disable-transitions>
                {{ registrationStatus(eventData) ?? eventData.statusName }}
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
          <el-tooltip v-if="eventData.status === 2" :disabled="canStartEvent"
            :content="`需在报名截止日期（${eventData.regEndDate || '待定'}）之后才可正式开赛`">
            <span>
              <el-button type="success" :disabled="!canStartEvent" @click="runAction('start', '开始')">正式开赛</el-button>
            </span>
          </el-tooltip>
          <el-button v-if="eventData.status === 3" type="success" @click="runAction('finish', '结束')">结束赛事</el-button>
          <el-button v-if="[2, 3].includes(eventData.status)" type="danger" plain @click="cancelEvent">取消赛事</el-button>
        </div>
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
      <el-tabs :model-value="activeTab" @update:model-value="changeTab">
        <el-tab-pane label="运动项目" name="items">
          <SportItemList v-if="activeTab === 'items'" :embedded-event-id="eventId" />
        </el-tab-pane>
        <el-tab-pane label="报名管理" name="registrations">
          <RegistrationList v-if="activeTab === 'registrations'" :embedded-event-id="eventId" />
        </el-tab-pane>
        <el-tab-pane label="赛程安排" name="schedules">
          <ScheduleList v-if="activeTab === 'schedules'" :embedded-event-id="eventId" />
        </el-tab-pane>
        <el-tab-pane label="对阵编排" name="matches">
          <MatchList v-if="activeTab === 'matches'" :embedded-event-id="eventId" />
        </el-tab-pane>
        <el-tab-pane label="成绩总览" name="results">
          <ResultList v-if="activeTab === 'results'" :embedded-event-id="eventId" />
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
import { get, post, put } from '@/utils/request'
import { managementStatusType, registrationStatus } from './registrationStatus'

const SportItemList = defineAsyncComponent(() => import('@/views/sportitem/list.vue'))
const RegistrationList = defineAsyncComponent(() => import('@/views/registration/list.vue'))
const ScheduleList = defineAsyncComponent(() => import('@/views/schedule/list.vue'))
const MatchList = defineAsyncComponent(() => import('@/views/match/list.vue'))
const ResultList = defineAsyncComponent(() => import('@/views/result/list.vue'))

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

const dateText = computed(() => {
  const { startDate, endDate } = eventData.value
  if (startDate && endDate && startDate !== endDate) return `${startDate} 至 ${endDate}`
  return startDate || endDate || '待定'
})

const canStartEvent = computed(() => !eventData.value.regEndDate || dayjs().format('YYYY-MM-DD') > eventData.value.regEndDate)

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

async function runAction(action: 'publish' | 'start' | 'finish', label: string) {
  await ElMessageBox.confirm(`确定要${label}该赛事吗？`, '提示', { type: 'warning' })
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
</script>

<style scoped>
.workspace-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 10px;
  margin-top: 6px;
}

.workspace-facts {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 28px;
  margin: 16px 0 0;
  padding-top: 14px;
  border-top: 1px solid var(--management-border, #e1ebea);
  font-size: 13px;
}

.workspace-facts > div {
  display: grid;
  gap: 3px;
}

.workspace-facts dt {
  color: var(--management-muted, #6c8088);
  font-size: 12px;
}

.workspace-facts dd {
  margin: 0;
  color: var(--management-ink, #243b48);
  font-weight: 500;
}

.mt-20 {
  margin-top: 18px;
}
</style>
