<template>
  <EventWorkspace v-if="userStore.isEventOrganizer" :event-id="Number(route.params.id)" />
  <div v-else class="page-container" :class="{ 'management-page': !userStore.isStudent }">
    <el-card shadow="never" v-loading="loading" :class="{ 'management-panel': !userStore.isStudent }">
      <template #header>
        <div v-if="userStore.isStudent" class="card-header">
          <span class="event-heading">{{ eventData.name || '赛事详情' }}</span>
          <div class="event-header-actions">
            <el-button v-if="eventData.id" type="primary" plain @click="showProjects">查看项目</el-button>
            <el-button v-if="userStore.isStudent && [3, 4].includes(eventData.status)" type="primary" plain
              @click="viewPublishedResults()">查看已发布成绩</el-button>
            <el-button v-if="!returnLabel" @click="goBack">{{ previousPage === 'Schedules' ? '返回赛程' : '返回列表' }}</el-button>
          </div>
        </div>
        <div v-else class="management-heading">
          <div class="management-title">
            <span class="management-title-icon"><el-icon :size="21"><Trophy /></el-icon></span>
            <div>
              <h1>{{ eventData.name || '赛事详情' }}</h1>
              <div v-if="eventData.id" class="event-detail-meta">
                <el-tag class="management-status" :type="managementStatusType(eventData.status)" round disable-transitions>
                  {{ registrationStatus(eventData) ?? eventData.statusName }}
                </el-tag>
                <span class="management-meta">{{ eventData.typeName }} · {{ eventData.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}</span>
              </div>
            </div>
          </div>
          <div class="management-actions">
            <el-button @click="goBack">
              <el-icon><ArrowLeft /></el-icon>{{ previousPage === 'Schedules' ? '返回赛程' : '返回列表' }}
            </el-button>
            <el-button v-if="eventData.id" type="primary" plain @click="showProjects">查看项目</el-button>
            <el-button v-if="userStore.isCoach && [3, 4].includes(eventData.status)" type="primary" plain
              @click="viewPublishedResults()">查看公示成绩</el-button>
            <el-button v-if="canOpenRegistrations" type="primary" @click="goToRegistrations()">
              报名名单
            </el-button>
          </div>
        </div>
      </template>

      <el-descriptions v-if="userStore.isStudent" :column="2" border>
        <el-descriptions-item label="赛事类型">{{ eventData.typeName }}</el-descriptions-item>
        <el-descriptions-item label="参赛范围">{{ eventData.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}</el-descriptions-item>
        <el-descriptions-item label="开始日期">{{ eventData.startDate }}</el-descriptions-item>
        <el-descriptions-item label="结束日期">{{ eventData.endDate }}</el-descriptions-item>
        <el-descriptions-item label="报名开始">{{ eventData.regStartDate }}</el-descriptions-item>
        <el-descriptions-item label="报名截止">{{ eventData.regEndDate }}</el-descriptions-item>
        <el-descriptions-item label="举办地点">{{ eventData.location }}</el-descriptions-item>
        <el-descriptions-item label="主办单位">{{ eventData.organizer }}</el-descriptions-item>
        <el-descriptions-item label="联系电话">{{ eventData.contactPhone }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="eventRegistrationStatus && !canRegister ? 'info' : getStatusType(eventData.status)">
            {{ eventRegistrationStatus ?? eventData.statusName }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="赛事描述" :span="2">{{ eventData.description }}</el-descriptions-item>
      </el-descriptions>
      <template v-else-if="eventData.id">
        <dl class="event-detail-facts">
          <div><dt>比赛日期</dt><dd>{{ registrationEventDates }}</dd></div>
          <div><dt>报名时间</dt><dd>{{ eventData.regStartDate || '—' }} 至 {{ eventData.regEndDate || '—' }}</dd></div>
          <div><dt>比赛场地</dt><dd>{{ eventData.location || '待定' }}</dd></div>
          <div v-if="userStore.isCollegeResponsible && canOpenRegistrations">
            <dt>报名审核范围</dt><dd>{{ userStore.userInfo?.college }}</dd>
          </div>
          <div v-else><dt>主办单位</dt><dd>{{ eventData.organizer || '—' }}</dd></div>
        </dl>
        <div class="event-detail-description">
          <div v-if="eventData.organizer && userStore.isCollegeResponsible && canOpenRegistrations" class="management-meta">
            主办单位 {{ eventData.organizer }}
          </div>
          <div v-if="eventData.contactPhone" class="management-meta">联系电话 {{ eventData.contactPhone }}</div>
          <p v-if="eventData.description">{{ eventData.description }}</p>
        </div>
      </template>

      <!-- 报名按钮 -->
      <div class="mt-20" v-if="canRegister">
        <el-button type="primary" size="large" :disabled="!availableItems.length" @click="handleRegister">立即报名</el-button>
      </div>
    </el-card>

    <!-- 运动项目列表 -->
    <section ref="projectsSection" class="mt-20">
      <el-card shadow="never" v-loading="loading" :class="{ 'management-panel': !userStore.isStudent }">
        <template #header>
          <div class="card-header">
            <h2 v-if="!userStore.isStudent" class="event-detail-section">运动项目</h2>
            <span v-else>运动项目</span>
            <el-button v-if="userStore.isEventOrganizer" link type="primary" @click="router.push({ name: 'SportItems', query: { eventId: eventData.id } })">
              赛事项目安排与指派负责人
            </el-button>
          </div>
        </template>
        <el-input v-model="projectKeyword" class="project-search" placeholder="在本场赛事中查找项目"
          aria-label="在本场赛事中查找项目" clearable />
        <el-table :data="visibleProjects" :empty-text="projectKeyword.trim() ? '未找到匹配的项目' : '暂无运动项目'"
          :class="{ 'management-table': !userStore.isStudent }">
          <el-table-column label="项目名称" min-width="145">
            <template #default="{ row }">
              <el-button type="primary" link class="project-name" @click="showProject(row)">{{ row.name }}</el-button>
              <div v-if="!userStore.isStudent" class="management-meta">{{ typeNameOf(row.type) }}</div>
            </template>
          </el-table-column>
          <el-table-column v-if="userStore.isStudent" label="报名状态" min-width="132">
            <template #default="{ row }">
              <el-tag :type="canRegisterItem(row) ? 'success' : 'info'" effect="light">{{ projectRegistrationLabel(row) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column v-if="userStore.isStudent" label="剩余名额" width="90">
            <template #default="{ row }">
              {{ remainingPlaces(row) }}
              <div v-if="row.collegeRemaining != null && eventData.collegeRegistrationEligible !== false">本院 {{ row.collegeRemaining }}</div>
            </template>
          </el-table-column>
          <el-table-column v-else label="报名名额" width="125">
            <template #default="{ row }">
              <div>已报 {{ participantCount(row, row.currentParticipants) }}</div>
              <div class="management-meta">上限 {{ row.maxParticipants ? participantCount(row, row.maxParticipants) : '不限' }}</div>
            </template>
          </el-table-column>
          <el-table-column label="参赛形式" width="150">
            <template #default="{ row }">
              {{ participationDescription(row) }}
              <div v-if="!userStore.isStudent" class="management-meta">{{ genderNameOf(row.genderLimit) }}</div>
            </template>
          </el-table-column>
          <el-table-column label="成绩方式" width="155">
            <template #default="{ row }">{{ scoreDescription(row) }}</template>
          </el-table-column>
          <el-table-column v-if="!userStore.isStudent" label="项目负责人" width="120">
            <template #default="{ row }">
              <span>{{ row.responsibleCoachName || '未指派' }}</span>
            </template>
          </el-table-column>
          <el-table-column v-if="canRegister" label="操作" width="74">
            <template #default="{ row }">
              <el-button v-if="canRegisterItem(row)" type="primary" link @click="handleRegisterItem(row)">报名</el-button>
              <span v-else>—</span>
            </template>
          </el-table-column>
          <el-table-column v-if="userStore.isCollegeResponsible && eventData.participationScope === 'COLLEGE' && [2, 3, 4].includes(eventData.status)" label="本院报名" width="150" fixed="right">
            <template #default="{ row }">
              <el-button v-if="[2, 3].includes(eventData.status)" type="primary" link
                @click="goToRegistrations(row.id, true)">审核报名</el-button>
              <el-button type="primary" link @click="goToRegistrations(row.id)">报名名单</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </section>

    <!-- 赛程安排 -->
    <el-card shadow="never" class="mt-20" :class="{ 'management-panel': !userStore.isStudent }">
      <template #header>
        <span v-if="userStore.isStudent">赛程查看</span>
        <div v-else class="management-heading">
          <h2>赛程预览</h2>
          <el-button v-if="eventData.id" type="primary" link @click="viewProjectSchedule()">查看完整赛程</el-button>
        </div>
      </template>
      <el-timeline v-if="userStore.isStudent && schedules.length > 0">
        <el-timeline-item
          v-for="item in schedules"
          :key="item.id"
          :timestamp="item.matchDate + ' ' + item.startTime + (item.endTime ? '–' + item.endTime : '')"
          placement="top"
        >
          <el-card shadow="hover">
            <h4>{{ item.sportItemName }} - {{ item.scheduleName || '赛程' }}</h4>
            <p>地点：{{ item.location || '-' }}</p>
            <p v-if="item.groupNo">分组：{{ item.groupNo }}</p>
            <p>状态：<el-tag :type="getScheduleStatusType(item.status)">{{ scheduleStatusName(item.status) }}</el-tag></p>
            <StudentScheduleAction v-if="userStore.isStudent" :schedule="item" :publication="publicationFor(item)"
              :open-project="showProjectById" />
            <PublishedMatchList v-if="item.matchesPublished && item.status !== 4" :schedule-id="item.id"
              :title="[item.sportItemName, item.scheduleName].filter(Boolean).join(' · ')" />
          </el-card>
        </el-timeline-item>
      </el-timeline>
      <ul v-else-if="schedules.length" class="event-schedule-preview">
        <li v-for="item in schedulePreview" :key="item.id">
          <div>
            <time>{{ item.matchDate }}</time>
            <div class="management-meta">{{ schedulePreviewTime(item) }}</div>
          </div>
          <div>
            <strong>{{ item.sportItemName || '运动项目' }}</strong>
            <div class="management-meta">{{ [item.scheduleName, item.groupNo, item.location].filter(Boolean).join(' · ') }}</div>
          </div>
          <el-tag class="management-status" :type="getScheduleStatusType(item.status)" round disable-transitions>
            {{ scheduleStatusName(item.status) }}
          </el-tag>
          <div v-if="item.matchesPublished && item.status !== 4" class="event-schedule-match">
            <PublishedMatchList :schedule-id="item.id" :title="[item.sportItemName, item.scheduleName].filter(Boolean).join(' · ')" />
          </div>
        </li>
      </ul>
      <el-empty v-else description="暂无赛程安排" />
    </el-card>

    <el-dialog v-model="projectDialogVisible" title="项目详情" width="min(620px, 92vw)">
      <el-descriptions v-if="activeProject" :column="1" border>
        <el-descriptions-item label="赛事">{{ eventData.name }}</el-descriptions-item>
        <el-descriptions-item label="项目">{{ activeProject.name }}</el-descriptions-item>
        <el-descriptions-item label="参赛形式">{{ participationDescription(activeProject) }}</el-descriptions-item>
        <el-descriptions-item label="性别要求">{{ genderNameOf(activeProject.genderLimit) }}</el-descriptions-item>
        <el-descriptions-item label="成绩方式">{{ scoreDescription(activeProject) }}</el-descriptions-item>
        <el-descriptions-item v-if="userStore.isStudent" label="剩余名额">{{ remainingPlaces(activeProject) }}</el-descriptions-item>
        <el-descriptions-item v-if="activeProject.collegeRemaining != null" label="本院剩余名额">
          {{ activeProject.collegeRemaining }} {{ activeProject.participationMode === 'TEAM' ? '队' : '人' }}
        </el-descriptions-item>
        <el-descriptions-item label="报名状态">{{ projectRegistrationLabel(activeProject) }}</el-descriptions-item>
        <el-descriptions-item v-if="userStore.isStudent" label="报名截止">{{ eventData.regEndDate }}</el-descriptions-item>
        <el-descriptions-item label="比赛规则"><span class="project-rules">{{ activeProject.rules || '—' }}</span></el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="projectDialogVisible = false">关闭</el-button>
        <el-button v-if="activeProject" type="primary" plain
          @click="viewProjectSchedule(activeProject.id)">
          查看该项目赛程
        </el-button>
        <el-button v-if="activeProject && userStore.isStudent && publicationFor({ eventId: eventData.id, sportItemId: activeProject.id }) === 'published'"
          type="primary" plain @click="viewPublishedResults(activeProject.id)">查看项目成绩</el-button>
        <el-tag v-else-if="activeProject && userStore.isStudent && [3, 4].includes(eventData.status) && publicationFor({ eventId: eventData.id, sportItemId: activeProject.id }) === 'unpublished'"
          type="info" effect="plain" style="margin-right: 8px">成绩未发布</el-tag>
        <el-button v-if="activeProject && canRegisterItem(activeProject)" type="primary"
          @click="registerFromProject">报名</el-button>
      </template>
    </el-dialog>

    <!-- 报名弹窗 -->
    <el-dialog v-model="registerDialogVisible" title="赛事报名" width="min(680px, calc(100vw - 24px))" top="7vh">
      <div class="registration-body">
        <section class="registration-event" aria-label="赛事信息">
          <div class="registration-heading">
            <h3>{{ eventData.name }}</h3>
            <el-tag effect="plain">{{ eventData.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}</el-tag>
          </div>
          <dl class="registration-facts">
            <div><dt>比赛日期</dt><dd>{{ registrationEventDates }}</dd></div>
            <div><dt>举办地点</dt><dd>{{ eventData.location || '待定' }}</dd></div>
            <div><dt>报名截止</dt><dd>{{ eventData.regEndDate || '待定' }}</dd></div>
          </dl>
        </section>

        <section class="registration-applicant" aria-label="报名人信息">
          <div class="registration-heading">
            <h3>报名人</h3>
            <el-tag v-if="selectedItem?.participationMode === 'TEAM'" type="info" effect="plain">队长</el-tag>
          </div>
          <dl class="registration-facts">
            <div><dt>姓名</dt><dd>{{ userStore.userInfo?.realName || '未填写' }}</dd></div>
            <div><dt>学号</dt><dd>{{ userStore.userInfo?.studentNo || '未填写' }}</dd></div>
            <div><dt>所属学院</dt><dd>{{ userStore.userInfo?.college || userStore.userInfo?.department || '未填写' }}</dd></div>
          </dl>
        </section>

        <el-form ref="registerFormRef" :model="registerForm" :rules="registerRules" label-position="top">
          <el-form-item label="运动项目" prop="sportItemId">
            <el-select v-model="registerForm.sportItemId" placeholder="选择报名项目" style="width: 100%">
              <el-option v-for="item in availableItems" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <div v-if="selectedItem" class="registration-project" aria-label="项目报名要求">
            <dl class="registration-facts">
              <div><dt>参赛方式</dt><dd>{{ participationDescription(selectedItem) }}</dd></div>
              <div><dt>性别要求</dt><dd>{{ genderNameOf(selectedItem.genderLimit) }}</dd></div>
              <div><dt>项目剩余名额</dt><dd>{{ remainingPlaces(selectedItem) }}</dd></div>
              <div v-if="selectedItem.collegeRemaining != null">
                <dt>本院剩余名额</dt>
                <dd>{{ selectedItem.collegeRemaining }} {{ selectedItem.participationMode === 'TEAM' ? '队' : '人' }}</dd>
              </div>
            </dl>
            <details v-if="selectedItem.rules?.trim()" :key="selectedItem.id" class="registration-rules">
              <summary>查看项目规则</summary>
              <p class="project-rules">{{ selectedItem.rules }}</p>
            </details>
          </div>
          <template v-if="selectedItem?.participationMode === 'TEAM'">
            <el-form-item label="队名" prop="teamName" :rules="[{ required: true, message: '请填写队名', trigger: 'blur' }]">
              <el-input v-model="registerForm.teamName" maxlength="60" />
            </el-form-item>
            <el-form-item label="队员学号">
              <el-input v-model="memberNumbers" type="textarea" :rows="3" placeholder="填写其他成员学号，每行一个或逗号分隔" />
              <span class="registration-team-hint">本人已计入队伍，当前 {{ enteredSize }} 人。</span>
            </el-form-item>
          </template>
          <el-form-item label="备注（选填）" prop="remark">
            <el-input v-model="registerForm.remark" type="textarea" maxlength="255" show-word-limit :rows="3" placeholder="请输入备注信息" />
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button @click="registerDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="registerLoading" @click="submitRegister">确定报名</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, nextTick, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { ElMessage, FormInstance, FormRules } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { get, post } from '@/utils/request'
import { ArrowLeft, Trophy } from '@element-plus/icons-vue'
import StudentScheduleAction from '@/views/schedule/StudentScheduleAction.vue'
import PublishedMatchList from '@/views/schedule/PublishedMatchList.vue'
import { useProjectPublication } from '@/views/schedule/useProjectPublication'
import { useStudentShortcuts } from '@/router/studentShortcuts'
import EventWorkspace from './EventWorkspace.vue'
import { managementStatusType, registrationStatus } from './registrationStatus'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const publicationFor = useProjectPublication()
const { shortcut, returnLabel, remember, restore } = useStudentShortcuts()
const previousPage = computed(() => {
  if (route.name !== 'EventDetail') return undefined
  const back = router.options.history.state.back
  return typeof back === 'string' ? router.resolve(back).name : undefined
})

const loading = ref(false)
const eventData = ref<any>({})
interface SportItem {
  id: number
  name: string
  type: string
  status: number
  participationMode: string
  minTeamSize: number
  maxTeamSize: number
  genderLimit: number
  maxParticipants: number
  collegeRemaining?: number | null
  currentParticipants: number
  scoreType: string
  scoreUnit?: string
  sortRule: string
  rules?: string
  responsibleCoachId?: number | null
  responsibleCoachName?: string
}
const sportItems = ref<SportItem[]>([])
const schedules = ref<any[]>([])
const schedulePreview = computed(() => schedules.value.slice(0, 5))
const projectsSection = ref<HTMLElement>()
const projectKeyword = ref('')
const visibleProjects = computed(() => {
  const keyword = projectKeyword.value.trim().toLowerCase()
  return sportItems.value.filter(item => item.name.toLowerCase().includes(keyword))
})
const activeProject = ref<SportItem>()
const projectDialogVisible = ref(false)
let detailRequest = 0

const registerDialogVisible = ref(false)
const registrationEventDates = computed(() => {
  const { startDate, endDate } = eventData.value
  if (startDate && endDate && startDate !== endDate) return `${startDate} 至 ${endDate}`
  return startDate || endDate || '待定'
})
const registerLoading = ref(false)
const registerFormRef = ref<FormInstance>()
const registerForm = reactive({
  sportItemId: null as number | null,
  remark: '',
  teamName: ''
})
const memberNumbers = ref('')
const selectedItem = computed(() => sportItems.value.find(item => item.id === registerForm.sportItemId))
const members = computed(() => memberNumbers.value.split(/[，,\s]+/).filter(Boolean))
const enteredSize = computed(() => 1 + members.value.length)

const registerRules: FormRules = {
  sportItemId: [{ required: true, message: '请选择运动项目', trigger: 'change' }]
}

const eventRegistrationStatus = computed(() => userStore.isStudent ? registrationStatus(eventData.value) : undefined)
const canRegister = computed(() => eventRegistrationStatus.value === '报名中'
  && eventData.value.collegeRegistrationEligible !== false)
const canOpenRegistrations = computed(() => !!eventData.value.id
  && (userStore.isEventOrganizer || (userStore.isCollegeResponsible && eventData.value.participationScope === 'COLLEGE')))

function scoreDescription(item: SportItem) {
  const names: Record<string, string> = { TIME: '计时', DISTANCE: '计距', SCORE: '计分/计数', WIN_LOSS: '胜负' }
  const order = item.sortRule === 'ASC' || item.scoreType === 'TIME' ? '越小越好' : '越大越好'
  return [names[item.scoreType] || '计分', item.scoreUnit, item.scoreType !== 'WIN_LOSS' && order].filter(Boolean).join(' · ')
}

function isFull(item: SportItem) {
  return item.collegeRemaining === 0 || (item.maxParticipants > 0 && item.currentParticipants >= item.maxParticipants)
}

function remainingPlaces(item: SportItem) {
  if (!item.maxParticipants) return '不限'
  const remaining = Math.max(0, item.maxParticipants - (item.currentParticipants ?? 0))
  return `${remaining} ${item.participationMode === 'TEAM' ? '队' : '人'}`
}

function participantCount(item: SportItem, count: number) {
  return (count ?? 0) + (item.participationMode === 'TEAM' ? '队' : '人')
}

const availableItems = computed(() => sportItems.value.filter(item => item.status === 1 && !isFull(item)))

watch(() => route.fullPath, async () => {
  if (userStore.isEventOrganizer || route.name !== 'EventDetail') return
  const location = route.fullPath
  const saved = restore<{ keyword: string; projectId: number | null }>('eventDetailView')
  const sportItemId = Number(saved ? saved.projectId : route.query.sportItemId)
  projectKeyword.value = saved?.keyword ?? (typeof route.query.itemName === 'string' ? route.query.itemName : '')
  eventData.value = {}
  sportItems.value = []
  schedules.value = []
  projectDialogVisible.value = false
  await loadEventDetail()
  if (route.fullPath !== location || !eventData.value.id) return
  if (projectKeyword.value || sportItemId) {
    await nextTick()
    showProjects()
  }
  if (Number.isSafeInteger(sportItemId) && sportItemId > 0) {
    showProjectById(sportItemId)
  }
}, { immediate: true })

async function loadEventDetail() {
  const eventId = route.params.id
  const request = ++detailRequest
  loading.value = true
  try {
    const res = await get(`/events/${eventId}`)
    if (request !== detailRequest) return
    eventData.value = res.data
    const [items, schedule] = await Promise.allSettled([
      get<SportItem[]>(`/sport-items/event/${eventId}`, { includeInactive: userStore.isAdmin }),
      get(`/schedules`, { eventId, size: 100 })
    ])
    if (request !== detailRequest) return
    if (items.status === 'fulfilled') sportItems.value = items.value.data
    if (schedule.status === 'fulfilled') schedules.value = schedule.value.data.records || []
  } catch {
    // 请求失败时由全局提示处理
  } finally {
    if (request === detailRequest) loading.value = false
  }
}

function goBack() {
  if (previousPage.value === 'Events' || previousPage.value === 'Schedules') {
    router.back()
  } else if (userStore.isStudent) {
    router.replace({ name: 'Events' })
  } else {
    router.push({ name: 'Events' })
  }
}

function rememberEventView() {
  remember('eventDetailView', {
    keyword: projectKeyword.value,
    projectId: projectDialogVisible.value ? activeProject.value?.id ?? null : null
  })
}

onBeforeRouteLeave(rememberEventView)
onBeforeRouteUpdate(rememberEventView)

function viewPublishedResults(sportItemId?: number) {
  void router.push(shortcut({ name: 'StudentResults', query: { tab: 'published', eventId: eventData.value.id, sportItemId } }))
}

function viewProjectSchedule(sportItemId?: number) {
  void router.push(shortcut({ name: 'Schedules', query: { eventId: eventData.value.id, sportItemId } }))
}

function schedulePreviewTime(item: { startTime?: string; endTime?: string }) {
  if (!item.startTime) return '时间待定'
  return [item.startTime, item.endTime].filter(Boolean).map(time => time?.slice(0, 5)).join('–')
}

function showProjects() {
  projectsSection.value?.scrollIntoView({ block: 'start' })
}

function showProject(item: SportItem) {
  activeProject.value = item
  projectDialogVisible.value = true
}

function showProjectById(id: number) {
  const item = sportItems.value.find(project => project.id === id)
  if (item) showProject(item)
  else ElMessage.warning('本场赛事中没有可查看的该项目')
}

function participationDescription(item: SportItem) {
  if (item.participationMode !== 'TEAM') return '个人'
  const size = item.minTeamSize === item.maxTeamSize ? item.maxTeamSize : `${item.minTeamSize}–${item.maxTeamSize}`
  return `团队 · 每队 ${size} 人`
}

function genderMismatchLabel(item: SportItem) {
  if (!userStore.isStudent || !item.genderLimit) return ''
  const userGender = userStore.userInfo?.gender === 'M' ? 1 : userStore.userInfo?.gender === 'F' ? 2 : 0
  if (!userGender || userGender === item.genderLimit) return ''
  return item.genderLimit === 1 ? '仅限男生' : '仅限女生'
}

function canRegisterItem(item: SportItem) {
  return canRegister.value && item.status === 1 && !isFull(item) && !genderMismatchLabel(item)
}

function projectRegistrationLabel(item: SportItem) {
  if (item.status !== 1) return '已停用'
  if (!userStore.isStudent) return '已启用'
  if (eventRegistrationStatus.value === '报名中' && eventData.value.collegeRegistrationEligible === false) return '本学院暂未指定负责教师'
  const genderMismatch = genderMismatchLabel(item)
  if (genderMismatch) return genderMismatch
  if (canRegister.value && item.collegeRemaining === 0) return '本学院名额已满'
  if (canRegister.value) return isFull(item) ? '名额已满' : '可报名'
  return eventRegistrationStatus.value ?? '报名已截止'
}

function registerFromProject() {
  const item = activeProject.value
  if (!item || !canRegisterItem(item)) return
  projectDialogVisible.value = false
  handleRegisterItem(item)
}

function goToRegistrations(sportItemId?: number, pending = false) {
  router.push({
    name: 'Registrations',
    query: { eventId: eventData.value.id, sportItemId, status: pending ? 'PENDING' : undefined }
  })
}

function getStatusType(status: number): any {
  const map: Record<number, string> = {
    1: 'info',
    2: 'primary',
    3: 'success',
    4: 'warning'
  }
  return map[status] || 'info'
}

function getScheduleStatusType(status: number): any {
  const map: Record<number, string> = {
    1: 'info',
    2: 'primary',
    3: 'success',
    4: 'danger'
  }
  return map[status] || 'info'
}

function scheduleStatusName(status: number): string {
  const map: Record<number, string> = { 1: '未开始', 2: '进行中', 3: '已结束', 4: '已取消' }
  return map[status] || '-'
}

const typeNameMap: Record<string, string> = {
  TRACK: '径赛', FIELD: '田赛', BALL: '球类',
  WATER: '水上', SWIMMING: '游泳', OTHER: '其他'
}

function typeNameOf(type: string): string {
  return typeNameMap[type] || type || '-'
}

const genderNameMap: Record<number, string> = { 0: '不限', 1: '男', 2: '女' }

function genderNameOf(limit: number): string {
  return genderNameMap[limit] ?? '不限'
}

function handleRegister() {
  registerForm.sportItemId = null
  registerForm.remark = ''
  registerForm.teamName = ''
  memberNumbers.value = ''
  registerDialogVisible.value = true
}

function handleRegisterItem(item: SportItem) {
  registerForm.sportItemId = item.id
  registerForm.remark = ''
  registerForm.teamName = ''
  memberNumbers.value = ''
  registerDialogVisible.value = true
}

async function submitRegister() {
  if (!registerFormRef.value || registerLoading.value) return
  await registerFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    registerLoading.value = true
    try {
      await post('/registrations', {
        eventId: eventData.value.id,
        sportItemId: registerForm.sportItemId,
        remark: registerForm.remark,
        teamName: selectedItem.value?.participationMode === 'TEAM' ? registerForm.teamName : null,
        memberStudentNos: selectedItem.value?.participationMode === 'TEAM' ? members.value : []
      })
      ElMessage.success('报名成功，请等待审核')
      registerDialogVisible.value = false
      loadEventDetail()
    } finally {
      registerLoading.value = false
    }
  })
}
</script>

<style scoped>
.event-schedule-match {
  grid-column: 1 / -1;
  justify-self: end;
}

.event-detail-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 10px;
  margin-top: 6px;
}

.event-detail-facts {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 172px), 1fr));
  gap: 10px;
  margin: 0;
}

.event-detail-facts > div {
  padding: 11px 13px;
  border: 1px solid var(--management-border);
  border-radius: 9px;
  background: var(--management-soft);
}

.event-detail-facts dt {
  margin-bottom: 5px;
  color: var(--management-muted);
  font-size: 13px;
}

.event-detail-facts dd {
  margin: 0;
  color: var(--management-ink);
  font-size: 14px;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.event-detail-description:not(:empty) {
  margin-top: 14px;
}

.event-detail-description p {
  margin: 6px 0 0;
  color: var(--management-ink);
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.6;
}

.event-detail-section {
  margin: 0;
  color: var(--management-ink);
  font-size: 17px;
}

.event-schedule-preview {
  display: grid;
  gap: 8px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.event-schedule-preview li {
  display: grid;
  grid-template-columns: 110px minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px 14px;
  padding: 10px 12px;
  border: 1px solid var(--management-border);
  border-radius: 9px;
  color: var(--management-ink);
  overflow-wrap: anywhere;
}

@media (max-width: 680px) {
  .event-schedule-preview li {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .event-schedule-preview li > div:nth-child(2) {
    grid-area: 2 / 1 / 3 / -1;
  }
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 14px;
}

.event-heading {
  font-weight: 600;
  overflow-wrap: anywhere;
}

.event-header-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.event-header-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

.project-search {
  width: min(300px, 100%);
  margin-bottom: 14px;
}

.project-name {
  max-width: 100%;
  white-space: normal;
  text-align: left;
}

.project-rules {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.registration-body {
  max-height: 70vh;
  overflow-y: auto;
  overscroll-behavior: contain;
}

.registration-event,
.registration-applicant,
.registration-project {
  margin-bottom: 16px;
  padding: 12px 14px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
}

.registration-event {
  background: var(--el-color-primary-light-9);
}

.registration-project {
  background: var(--el-fill-color-lighter);
}

.registration-heading {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 6px 12px;
  margin-bottom: 10px;
}

.registration-heading h3 {
  margin: 0;
  font-size: 15px;
  color: var(--el-text-color-primary);
  overflow-wrap: anywhere;
}

.registration-facts {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px 14px;
  margin: 0;
}

.registration-facts dt,
.registration-team-hint {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.registration-facts dd {
  margin: 3px 0 0;
  color: var(--el-text-color-primary);
  overflow-wrap: anywhere;
}

.registration-rules {
  margin-top: 10px;
}

.registration-rules summary {
  cursor: pointer;
  color: var(--el-color-primary);
}

.registration-rules p {
  margin: 6px 0 0;
}

@media (max-width: 520px) {
  .registration-facts {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
