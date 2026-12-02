<template>
  <div class="page-container">
    <el-card shadow="never" v-loading="loading">
      <template #header>
        <div class="card-header">
          <span>赛事详情</span>
          <div>
            <el-button v-if="eventData.id" type="primary" plain @click="showProjects">查看项目</el-button>
            <el-button v-if="userStore.isStudent && [3, 4].includes(eventData.status)" type="primary" plain
              @click="router.push({ name: 'StudentResults', query: { tab: 'published', eventId: eventData.id } })">查看公示</el-button>
            <el-button @click="goBack">{{ previousPage === 'Schedules' ? '返回赛程' : '返回列表' }}</el-button>
          </div>
        </div>
      </template>

      <el-descriptions :column="2" border>
        <el-descriptions-item label="赛事名称">{{ eventData.name }}</el-descriptions-item>
        <el-descriptions-item label="赛事类型">{{ eventData.typeName }}</el-descriptions-item>
        <el-descriptions-item label="开始日期">{{ eventData.startDate }}</el-descriptions-item>
        <el-descriptions-item label="结束日期">{{ eventData.endDate }}</el-descriptions-item>
        <el-descriptions-item label="报名开始">{{ eventData.regStartDate }}</el-descriptions-item>
        <el-descriptions-item label="报名截止">{{ eventData.regEndDate }}</el-descriptions-item>
        <el-descriptions-item label="举办地点">{{ eventData.location }}</el-descriptions-item>
        <el-descriptions-item label="主办单位">{{ eventData.organizer }}</el-descriptions-item>
        <el-descriptions-item label="联系电话">{{ eventData.contactPhone }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="getStatusType(eventData.status)">{{ eventData.statusName }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="赛事描述" :span="2">{{ eventData.description }}</el-descriptions-item>
      </el-descriptions>

      <!-- 报名按钮 -->
      <div class="mt-20" v-if="canRegister">
        <el-button type="primary" size="large" :disabled="!availableItems.length" @click="handleRegister">立即报名</el-button>
      </div>
    </el-card>

    <!-- 运动项目列表 -->
    <section ref="projectsSection" class="mt-20">
      <el-card shadow="never" v-loading="loading">
        <template #header>
          <div class="card-header">
            <span>运动项目</span>
            <el-button v-if="userStore.isAdmin" link type="primary" @click="router.push({ name: 'SportItems' })">
              项目维护
            </el-button>
          </div>
        </template>
        <el-input v-model="projectKeyword" class="project-search" placeholder="在本场赛事中查找项目"
          aria-label="在本场赛事中查找项目" clearable />
        <el-table :data="visibleProjects" :empty-text="projectKeyword.trim() ? '未找到匹配的项目' : '暂无运动项目'" border stripe>
          <el-table-column label="项目名称" min-width="145">
            <template #default="{ row }">
              <el-button type="primary" link class="project-name" @click="showProject(row)">{{ row.name }}</el-button>
            </template>
          </el-table-column>
          <el-table-column label="类别" width="100">
            <template #default="{ row }">{{ typeNameOf(row.type) }}</template>
          </el-table-column>
          <el-table-column label="参赛形式" width="150">
            <template #default="{ row }">
              {{ participationDescription(row) }}
            </template>
          </el-table-column>
          <el-table-column label="成绩方式" width="155">
            <template #default="{ row }">{{ scoreDescription(row) }}</template>
          </el-table-column>
          <el-table-column label="性别要求" width="100">
            <template #default="{ row }">{{ genderNameOf(row.genderLimit) }}</template>
          </el-table-column>
          <el-table-column prop="maxParticipants" label="人数上限" width="100">
            <template #default="{ row }">{{ row.maxParticipants ? row.maxParticipants + (row.participationMode === 'TEAM' ? '队' : '人') : '不限' }}</template>
          </el-table-column>
          <el-table-column prop="currentParticipants" label="已报名" width="100">
            <template #default="{ row }">{{ row.currentParticipants }}{{ row.participationMode === 'TEAM' ? '队' : '人' }}</template>
          </el-table-column>
          <el-table-column prop="rules" label="比赛规则" min-width="130" show-overflow-tooltip />
          <el-table-column label="操作" width="120" v-if="canRegister">
            <template #default="{ row }">
              <el-button
                type="primary"
                link
                @click="handleRegisterItem(row)"
                :disabled="row.status !== 1 || isFull(row)"
              >
                {{ row.status !== 1 ? '已停用' : isFull(row) ? '已满' : '报名' }}
              </el-button>
            </template>
          </el-table-column>
          <el-table-column v-if="userStore.isTeacher" label="报名操作" width="170">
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
    <el-card shadow="never" class="mt-20">
      <template #header>
        <span>赛程安排</span>
      </template>
      <el-timeline v-if="schedules.length > 0">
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
            <StudentScheduleAction v-if="userStore.isStudent" :schedule="item" :publication="publicationFor(item)" />
          </el-card>
        </el-timeline-item>
      </el-timeline>
      <el-empty v-else description="暂无赛程安排" />
    </el-card>

    <el-dialog v-model="projectDialogVisible" title="项目详情" width="min(620px, 92vw)">
      <el-descriptions v-if="activeProject" :column="1" border>
        <el-descriptions-item label="赛事">{{ eventData.name }}</el-descriptions-item>
        <el-descriptions-item label="项目">{{ activeProject.name }}</el-descriptions-item>
        <el-descriptions-item label="参赛形式">{{ participationDescription(activeProject) }}</el-descriptions-item>
        <el-descriptions-item label="性别要求">{{ genderNameOf(activeProject.genderLimit) }}</el-descriptions-item>
        <el-descriptions-item label="成绩方式">{{ scoreDescription(activeProject) }}</el-descriptions-item>
        <el-descriptions-item label="报名状态">{{ projectRegistrationLabel(activeProject) }}</el-descriptions-item>
        <el-descriptions-item v-if="userStore.isStudent" label="报名截止">{{ eventData.regEndDate }}</el-descriptions-item>
        <el-descriptions-item label="比赛规则"><span class="project-rules">{{ activeProject.rules || '—' }}</span></el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="projectDialogVisible = false">关闭</el-button>
        <el-button v-if="activeProject" type="primary" plain
          @click="router.push({ name: 'Schedules', query: { eventId: eventData.id, sportItemId: activeProject.id } })">
          查看该项目赛程
        </el-button>
        <el-button v-if="activeProject && canRegisterItem(activeProject)" type="primary"
          @click="registerFromProject">报名</el-button>
      </template>
    </el-dialog>

    <!-- 报名弹窗 -->
    <el-dialog v-model="registerDialogVisible" title="赛事报名" width="500px">
      <el-form ref="registerFormRef" :model="registerForm" :rules="registerRules" label-width="100px">
        <el-form-item label="运动项目" prop="sportItemId">
          <el-select v-model="registerForm.sportItemId" placeholder="请选择">
            <el-option 
              v-for="item in availableItems" 
              :key="item.id" 
              :label="item.name" 
              :value="item.id"
              :disabled="isFull(item)"
            />
          </el-select>
        </el-form-item>
        <template v-if="selectedItem?.participationMode === 'TEAM'">
          <el-form-item label="队名" prop="teamName" :rules="[{ required: true, message: '请填写队名', trigger: 'blur' }]">
            <el-input v-model="registerForm.teamName" maxlength="60" />
          </el-form-item>
          <el-form-item label="队员学号">
            <el-input v-model="memberNumbers" type="textarea" :rows="3" placeholder="填写其他成员学号，每行一个或逗号分隔" />
            <span>本人作为队长自动计入，每队 {{ selectedItem.minTeamSize }}–{{ selectedItem.maxTeamSize }} 人，当前 {{ enteredSize }} 人。</span>
          </el-form-item>
        </template>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="registerForm.remark" type="textarea" maxlength="255" show-word-limit :rows="3" placeholder="请输入备注信息" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="registerDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="registerLoading" @click="submitRegister">确定报名</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, nextTick, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, FormInstance, FormRules } from 'element-plus'
import dayjs from 'dayjs'
import { useUserStore } from '@/stores/user'
import { get, post } from '@/utils/request'
import StudentScheduleAction from '@/views/schedule/StudentScheduleAction.vue'
import { useProjectPublication } from '@/views/schedule/useProjectPublication'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const publicationFor = useProjectPublication()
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
  currentParticipants: number
  scoreType: string
  scoreUnit?: string
  sortRule: string
  rules?: string
}
const sportItems = ref<SportItem[]>([])
const schedules = ref<any[]>([])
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

const canRegister = computed(() => {
  const today = dayjs().format('YYYY-MM-DD')
  return userStore.isStudent && eventData.value.status === 2 &&
         eventData.value.regStartDate <= today && today <= eventData.value.regEndDate
})

function scoreDescription(item: SportItem) {
  const names: Record<string, string> = { TIME: '计时', DISTANCE: '计距', SCORE: '计分/计数', WIN_LOSS: '胜负' }
  return (names[item.scoreType] || '计分') + ' · ' + (item.scoreUnit || '') +
    (item.sortRule === 'ASC' || item.scoreType === 'TIME' ? '越小越好' : '越大越好')
}

function isFull(item: SportItem) {
  return item.maxParticipants > 0 && item.currentParticipants >= item.maxParticipants
}

const availableItems = computed(() => sportItems.value.filter(item => item.status === 1 && !isFull(item)))

watch(() => route.fullPath, async () => {
  if (route.name !== 'EventDetail') return
  const location = route.fullPath
  const sportItemId = Number(route.query.sportItemId)
  projectKeyword.value = typeof route.query.itemName === 'string' ? route.query.itemName : ''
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
    const item = sportItems.value.find(project => project.id === sportItemId)
    if (item) showProject(item)
    else ElMessage.warning('本场赛事中没有可查看的该项目')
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
      get<SportItem[]>(`/sport-items/event/${eventId}`, { includeInactive: !userStore.isStudent }),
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
  } else {
    router.push({ name: 'Events' })
  }
}

function showProjects() {
  projectsSection.value?.scrollIntoView({ block: 'start' })
}

function showProject(item: SportItem) {
  activeProject.value = item
  projectDialogVisible.value = true
}

function participationDescription(item: SportItem) {
  return item.participationMode === 'TEAM' ? '团队 · 每队' + item.minTeamSize + '–' + item.maxTeamSize + '人' : '个人'
}

function canRegisterItem(item: SportItem) {
  return canRegister.value && item.status === 1 && !isFull(item)
}

function projectRegistrationLabel(item: SportItem) {
  if (item.status !== 1) return '已停用'
  if (!userStore.isStudent) return '已启用'
  if (canRegister.value) return isFull(item) ? '名额已满' : '可报名'
  const today = dayjs().format('YYYY-MM-DD')
  if (eventData.value.status === 2 && today < eventData.value.regStartDate) return '报名未开始'
  return '报名已截止'
}

function registerFromProject() {
  const item = activeProject.value
  if (!item || !canRegisterItem(item)) return
  projectDialogVisible.value = false
  handleRegisterItem(item)
}

function goToRegistrations(sportItemId: number, pending = false) {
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
    3: 'success'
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
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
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
</style>
