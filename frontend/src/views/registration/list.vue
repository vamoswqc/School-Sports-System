<template>
  <div class="page-container">
    <el-card shadow="never">
      <template v-if="userStore.isCoach" #header>
        <span>{{ userStore.userInfo?.college ? `${userStore.userInfo.college} · 学院代表赛报名审核` : '本学院报名审核' }}</span>
        <el-tag class="ml-10" size="small" effect="plain">学院负责人</el-tag>
      </template>
      <template v-else-if="userStore.isEventOrganizer" #header>
        <span>报名管理（双轨审核）</span>
        <el-tag class="ml-10" size="small" effect="plain">校园公开赛由赛事组织者审核 · 学院代表赛由各学院负责人审核</el-tag>
      </template>
      <!-- 搜索表单 -->
      <el-form :inline="true" class="search-form" @submit.prevent="search">
        <el-form-item label="赛事">
          <el-select v-model="queryParams.eventId" placeholder="全部赛事" style="width: 220px"
            clearable filterable @change="changeEvent">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目">
          <el-select v-model="queryParams.sportItemId" style="width: 180px"
            :placeholder="queryParams.eventId ? '全部项目' : '请先选择赛事'"
            :disabled="!queryParams.eventId" clearable filterable>
            <el-option v-for="item in projectOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="全部状态" style="width: 130px" clearable>
            <el-option label="待审核" value="PENDING" />
            <el-option label="已通过" value="APPROVED" />
            <el-option label="已拒绝" value="REJECTED" />
            <el-option label="已取消" value="CANCELLED" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <div class="mb-10">
        <el-button type="success" :disabled="!selectedIds.length" :loading="batchLoading"
          @click="approveSelected">批量通过</el-button>
        <el-button type="danger" :disabled="!selectedIds.length" @click="handleReject()">批量拒绝</el-button>
        <el-button :disabled="!queryParams.eventId" :loading="exporting" @click="exportList">导出报名名单</el-button>
        <el-button v-if="userStore.isEventOrganizer && selectedMatchProject" type="primary" plain
          @click="router.push({ name: 'Matches', query: { eventId: queryParams.eventId, sportItemId: queryParams.sportItemId } })">
          查看对阵进度
        </el-button>
      </div>
      <div v-if="projectSummary" class="mb-10">
        <strong>待审核 {{ projectSummary.pending }}{{ summaryUnit }}，已通过 {{ projectSummary.approved }}{{ summaryUnit }}</strong>
        <span v-if="projectSummary.maxPerCollege" class="ml-10">
          {{ userStore.isCoach ? '本院剩余 ' + Math.max(0, projectSummary.maxPerCollege - projectSummary.pending - projectSummary.approved) : '每学院上限 ' + projectSummary.maxPerCollege }}{{ summaryUnit }}
        </span>
        <div v-if="userStore.isEventOrganizer && projectSummary.colleges.length" class="mt-10">
          <el-tag v-for="college in projectSummary.colleges" :key="college.college" class="mr-10 mb-10" effect="plain">
            {{ college.college }} · 已通过 {{ college.approved }}{{ summaryUnit }} · 待审核 {{ college.pending }}{{ summaryUnit }}
          </el-tag>
        </div>
      </div>
      <!-- 数据表格 -->
      <el-table :data="tableData" v-loading="loading" border stripe row-key="id" @selection-change="selectRows">
        <el-table-column type="selection" width="48" :selectable="canReview" />
        <el-table-column prop="realName" label="报名人" width="100" />
        <el-table-column prop="statusName" label="审核状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)">{{ row.statusName }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sportItemName" label="运动项目" width="140" />
        <el-table-column label="个人 / 团队" min-width="180">
          <template #default="{ row }">
            <span>{{ row.teamName ? row.teamName + ' · ' + row.teamSize + '人' : '个人' }}</span>
            <div v-if="row.teamName" style="font-size: 12px">{{ row.memberNames?.join('、') }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="college" label="学院" min-width="115" />
        <el-table-column prop="eventName" label="赛事名称" min-width="165" show-overflow-tooltip>
          <template #default="{ row }">
            <div>{{ row.eventName }}</div>
            <el-tag size="small" :type="row.participationScope === 'COLLEGE' ? 'success' : 'info'" effect="plain">
              {{ row.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="studentNo" label="学号" width="120" />
        <el-table-column prop="createTime" label="报名时间" width="160" />
        <el-table-column prop="phone" label="联系电话" width="120" />
        <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
        <el-table-column prop="id" label="编号" width="72" />
        <el-table-column label="操作" width="168" fixed="right">
          <template #default="{ row }">
            <template v-if="canReview(row)">
              <el-button type="success" link @click="handleApprove(row)">通过</el-button>
              <el-button type="danger" link @click="handleReject(row)">拒绝</el-button>
            </template>
            <span v-else-if="row.status === 'PENDING' && userStore.isEventOrganizer && row.participationScope === 'COLLEGE'"
              style="font-size: 12px; color: #909399; margin-right: 8px">由学院审核</span>
            <el-button type="primary" link @click="handleView(row)">详情</el-button>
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

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailDialogVisible" title="报名详情" width="600px">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="赛事名称">{{ currentRow.eventName }}</el-descriptions-item>
        <el-descriptions-item label="运动项目">{{ currentRow.sportItemName }}</el-descriptions-item>
        <el-descriptions-item v-if="currentRow.teamName" label="队名">{{ currentRow.teamName }}</el-descriptions-item>
        <el-descriptions-item v-if="currentRow.teamName" label="队员">{{ currentRow.memberNames?.join('、') }}</el-descriptions-item>
        <el-descriptions-item label="报名人">{{ currentRow.realName || currentRow.username || '—' }}</el-descriptions-item>
        <el-descriptions-item label="学号">{{ currentRow.studentNo }}</el-descriptions-item>
        <el-descriptions-item label="联系电话">{{ currentRow.phone }}</el-descriptions-item>
        <el-descriptions-item label="状态">
          <el-tag :type="getStatusType(currentRow.status)">{{ currentRow.statusName }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="报名时间">{{ currentRow.createTime }}</el-descriptions-item>
        <el-descriptions-item label="审核时间">{{ currentRow.auditTime }}</el-descriptions-item>
        <el-descriptions-item label="审核人">{{ currentRow.reviewerName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="审核意见">{{ currentRow.auditRemark || '—' }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ currentRow.remark }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>

    <!-- 拒绝原因弹窗 -->
    <el-dialog v-model="rejectDialogVisible" title="拒绝报名" width="400px">
      <el-form ref="rejectFormRef" :model="rejectForm" :rules="rejectRules" label-width="80px">
        <el-form-item label="拒绝原因" prop="reason">
          <el-input v-model="rejectForm.reason" type="textarea" maxlength="255" show-word-limit :rows="3" placeholder="请输入拒绝原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="rejectLoading" @click="submitReject">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import type { ProjectRegistrationSummary } from '@/types/registration'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import service, { get, post } from '@/utils/request'

const loading = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
const selectedIds = ref<number[]>([])
const batchLoading = ref(false)
const exporting = ref(false)
type FilterOption = { id: number; name: string; type?: string; scoreType?: string }
const eventOptions = ref<FilterOption[]>([])
const projectOptions = ref<FilterOption[]>([])
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const projectSummary = ref<ProjectRegistrationSummary>()
const summaryUnit = computed(() => projectSummary.value?.team ? '队' : '人')

function parseId(value: unknown) {
  if (typeof value !== 'string' || !/^\d+$/.test(value)) return null
  const id = Number(value)
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

const queryParams = reactive({
  current: 1,
  size: 10,
  eventId: null as number | null,
  sportItemId: null as number | null,
  status: ''
})
let listRequest = 0
const selectedMatchProject = computed(() => projectOptions.value.some(item => item.id === queryParams.sportItemId
  && (item.type === 'BALL' || item.scoreType === 'WIN_LOSS')))

const detailDialogVisible = ref(false)
const currentRow = ref<any>({})

const rejectDialogVisible = ref(false)
const rejectLoading = ref(false)
const rejectFormRef = ref<FormInstance>()
const rejectForm = reactive({
  reason: ''
})
const rejectRules: FormRules = {
  reason: [{ required: true, message: '请输入拒绝原因', trigger: 'blur' }]
}
const rejectingId = ref<number | null>(null)

watch(() => route.query, query => {
  if (route.name !== 'Registrations') return
  queryParams.eventId = parseId(query.eventId)
  queryParams.sportItemId = queryParams.eventId ? parseId(query.sportItemId) : null
  queryParams.status = query.status === 'PENDING' ? 'PENDING' : ''
  void loadEventOptions(queryParams.eventId)
  void loadProjectOptions()
  search()
}, { immediate: true })

async function loadEventOptions(eventId: number | null) {
  try {
    const res = await get<{ records: FilterOption[] }>('/events', { size: 100 })
    const options = res.data.records || []
    if (eventId && queryParams.eventId === eventId && !options.some(event => event.id === eventId)) {
      const detail = await get<FilterOption>(`/events/${eventId}`)
      options.push(detail.data)
    }
    if (queryParams.eventId === eventId || !eventOptions.value.length) eventOptions.value = options
  } catch {
    // 请求错误由全局提示处理
  }
}

async function loadProjectOptions() {
  const eventId = queryParams.eventId
  projectOptions.value = []
  if (!eventId) return
  try {
    const res = await get<{ records: FilterOption[] }>('/sport-items', { eventId, size: 100 })
    if (queryParams.eventId !== eventId) return
    const options = res.data.records || []
    projectOptions.value = options
    const projectId = queryParams.sportItemId
    if (projectId && !options.some(project => project.id === projectId)) {
      const detail = await get<FilterOption & { eventId: number }>(`/sport-items/${projectId}`)
      if (queryParams.eventId === eventId && detail.data.eventId === eventId) {
        projectOptions.value.push(detail.data)
      }
    }
  } catch {
    // 请求错误由全局提示处理
  }
}

function changeEvent() {
  queryParams.sportItemId = null
  projectSummary.value = undefined
  loadProjectOptions()
}

async function loadData() {
  const request = ++listRequest
  loading.value = true
  void loadProjectSummary(request)
  try {
    const res = await get('/registrations', { ...queryParams })
    if (request === listRequest && res.code === 200) {
      tableData.value = res.data.records
      total.value = res.data.total
    }
  } catch {
    if (request === listRequest) {
      tableData.value = []
      total.value = 0
    }
  } finally {
    if (request === listRequest) loading.value = false
  }
}

async function loadProjectSummary(request: number) {
  const { eventId, sportItemId } = queryParams
  projectSummary.value = undefined
  if (!eventId || !sportItemId) return
  try {
    const res = await get<ProjectRegistrationSummary>('/registrations/project-summary', { eventId, sportItemId })
    if (request === listRequest && eventId === queryParams.eventId && sportItemId === queryParams.sportItemId) {
      projectSummary.value = res.data
    }
  } catch {
    // 请求错误由全局提示处理
  }
}

function search() {
  queryParams.current = 1
  loadData()
}

function canReview(row: any) {
  if (row.status !== 'PENDING' || ![2, 3].includes(row.eventStatus)) return false
  if (userStore.isCoach) return row.participationScope === 'COLLEGE'
  if (userStore.isEventOrganizer) return row.participationScope !== 'COLLEGE'
  return false
}

function selectRows(rows: any[]) {
  selectedIds.value = rows.map(row => row.id)
}

async function approveSelected() {
  const ids = [...selectedIds.value]
  if (!ids.length || batchLoading.value) return
  const confirmed = await ElMessageBox.confirm('通过所选 ' + ids.length + ' 条报名？', '提示', { type: 'warning' })
    .then(() => true, () => false)
  if (!confirmed) return
  batchLoading.value = true
  try {
    await post('/registrations/batch-review', { ids, status: 'APPROVED' })
    ElMessage.success('已批量通过')
    await loadData()
  } finally {
    batchLoading.value = false
  }
}

async function exportList() {
  if (!queryParams.eventId || exporting.value) return
  exporting.value = true
  try {
    const response = await service.get('/registrations/export', { params: queryParams, responseType: 'blob' })
    const url = URL.createObjectURL(response.data)
    const link = document.createElement('a')
    link.href = url
    link.download = '报名名单.xlsx'
    link.click()
    window.setTimeout(() => URL.revokeObjectURL(url), 1000)
  } finally {
    exporting.value = false
  }
}

function resetQuery() {
  queryParams.eventId = null
  queryParams.sportItemId = null
  projectOptions.value = []
  queryParams.status = ''
  queryParams.current = 1
  loadData()
}

function getStatusType(status: string): any {
  const map: Record<string, string> = {
    PENDING: 'warning',
    APPROVED: 'success',
    REJECTED: 'danger',
    CANCELLED: 'info'
  }
  return map[status] || 'info'
}

function handleView(row: any) {
  currentRow.value = row
  detailDialogVisible.value = true
}

async function handleApprove(row: any) {
  await ElMessageBox.confirm('确定要通过该报名申请吗？', '提示', { type: 'warning' })
  await post(`/registrations/${row.id}/approve`)
  ElMessage.success('审核通过')
  loadData()
}

function handleReject(row?: any) {
  rejectingId.value = row?.id ?? null
  rejectForm.reason = ''
  rejectDialogVisible.value = true
}

async function submitReject() {
  if (!rejectFormRef.value || rejectLoading.value) return
  await rejectFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    rejectLoading.value = true
    try {
      if (rejectingId.value === null) {
        await post('/registrations/batch-review', { ids: selectedIds.value, status: 'REJECTED', reason: rejectForm.reason })
      } else {
        await post('/registrations/' + rejectingId.value + '/reject', null, { params: { reason: rejectForm.reason } })
      }
      ElMessage.success('已拒绝')
      rejectDialogVisible.value = false
      loadData()
    } finally {
      rejectLoading.value = false
    }
  })
}
</script>
