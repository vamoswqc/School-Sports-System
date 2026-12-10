<template>
  <div class="page-container">
    <el-alert v-if="userStore.isCoach" type="info" :closable="false" class="mb-10" show-icon
      :title="entryProjects.length ? '仅显示你负责项目的成绩，可录入、编辑、导入并提报校纪录；由赛事组织者复核并统一公示。' : '尚未指派竞赛项目，请联系赛事组织者在「赛事项目安排」中指派项目裁判。'" />
    <el-alert v-else-if="userStore.isEventOrganizer" type="info" :closable="false" class="mb-10" show-icon
      title="赛事组织者负责复核各项目裁判提交的成绩并正式公示，成绩录入由各项目裁判执行。" />
    <el-card shadow="never">
      <!-- 搜索表单 -->
      <el-form :inline="true" class="search-form" @submit.prevent="search">
        <el-form-item label="赛事">
          <el-select v-model="queryParams.eventId" class="result-event-filter" placeholder="全部赛事"
            clearable filterable @change="changeQueryEvent">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目">
          <el-select v-model="queryParams.sportItemId" class="result-item-filter"
            :placeholder="queryParams.eventId ? '全部项目' : '请先选择赛事'"
            :disabled="!queryParams.eventId" :loading="loadingProjects" clearable filterable>
            <el-option v-for="item in sportItemOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="userStore.isEventOrganizer" label="公示状态">
          <el-select v-model="queryParams.published" class="result-status-filter" placeholder="全部状态" clearable>
            <el-option label="已公示" :value="true" />
            <el-option label="未公示" :value="false" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- 操作按钮 -->
      <div class="mb-10">
        <el-button v-if="userStore.isCoach" type="primary" :disabled="!entryProjects.length" @click="handleAdd">
          <el-icon><Plus /></el-icon>录入成绩
        </el-button>
        <el-button type="success" @click="handleExport">
          <el-icon><Download /></el-icon>导出成绩
        </el-button>
        <el-button v-if="userStore.isCoach" type="warning" :disabled="!entryProjects.length" @click="handleImport">
          <el-icon><Upload /></el-icon>导入成绩
        </el-button>
        <el-button v-if="userStore.isEventOrganizer" type="primary" :disabled="!queryParams.eventId || !queryParams.sportItemId"
          @click="openPublication">项目公示</el-button>
        <el-button @click="router.push({ name: 'SchoolRecordManagement' })">校纪录管理</el-button>
      </div>

      <!-- 数据表格 -->
      <el-table :data="tableData" v-loading="loading" border stripe>
        <el-table-column label="参赛者 / 队伍" min-width="150">
          <template #default="{ row }">
            <strong>{{ row.teamName || row.userName || '—' }}</strong>
            <div v-if="row.teamName && row.userName && row.teamName !== row.userName" class="result-row-name">
              {{ row.userName }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="成绩" width="130">
          <template #default="{ row }">
            <span v-if="row.resultStatus && row.resultStatus !== 'NORMAL'">{{ statusNames[row.resultStatus] }}</span>
            <strong v-else-if="row.score != null">{{ row.score }}{{ row.unit ? ' ' + row.unit : '' }}</strong>
            <span v-else>{{ row.scoreText || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="ranking" label="名次" width="80">
          <template #default="{ row }">
            <el-tag v-if="row.ranking === 1" type="warning">🥇 第1名</el-tag>
            <el-tag v-else-if="row.ranking === 2" type="info">🥈 第2名</el-tag>
            <el-tag v-else-if="row.ranking === 3" type="danger">🥉 第3名</el-tag>
            <span v-else>{{ row.ranking == null ? '—' : '第' + row.ranking + '名' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="公示状态" width="105">
          <template #default="{ row }">
            <el-tag :type="row.published ? 'success' : 'info'">{{ row.published ? '已公示' : '未公示' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sportItemName" label="运动项目" min-width="132" />
        <el-table-column prop="isWin" label="胜负" width="80">
          <template #default="{ row }">
            <el-tag v-if="row.isWin === 1" type="success">胜</el-tag>
            <el-tag v-else-if="row.isWin === 0" type="danger">负</el-tag>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column prop="eventName" label="赛事名称" min-width="150" show-overflow-tooltip />
        <el-table-column prop="scoreText" label="成绩说明 / 比分" min-width="150" show-overflow-tooltip />
        <el-table-column prop="points" label="积分" width="80" />
        <el-table-column prop="studentNo" label="学号" width="120" />
        <el-table-column prop="recorderName" label="记录人" width="100" />
        <el-table-column prop="recordTime" label="记录时间" width="160" />
        <el-table-column prop="id" label="编号" width="72" />
        <el-table-column label="操作" :width="userStore.isCoach ? 155 : 96" fixed="right">
          <template #default="{ row }">
            <el-button v-if="userStore.isCoach" type="primary" link @click="handleEdit(row)">编辑</el-button>
            <el-button v-if="userStore.isCoach && canSubmitRecord(row)" type="primary" link @click="submitRecord(row)">提报校纪录</el-button>
            <el-button v-if="userStore.isEventOrganizer" type="danger" link @click="handleDelete(row)">删除</el-button>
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
        <el-form-item label="赛事" prop="eventId">
          <el-select v-model="formData.eventId" :disabled="!!editingId" placeholder="请选择" filterable @change="onEventChange">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目" prop="sportItemId">
          <el-select v-model="formData.sportItemId" :disabled="!!editingId" placeholder="请选择" filterable @change="onSportItemChange">
            <el-option v-for="item in formSportItemOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="参赛者" prop="userId">
          <el-select v-model="formData.userId" :disabled="!!editingId" placeholder="请选择" filterable>
            <el-option v-for="item in participantOptions" :key="item.userId" :label="(item.teamName || item.realName || item.username)" :value="item.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="成绩类型">
          <el-tag type="info">{{ resultTypeName }}</el-tag>
          <span class="form-tip">由所属项目决定</span>
        </el-form-item>
        <el-form-item label="成绩状态">
          <el-select v-model="formData.resultStatus">
            <el-option v-for="(label, value) in statusNames" :key="value" :label="label" :value="value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="formData.resultType === 'WIN_LOSS' && formData.resultStatus === 'NORMAL'" label="胜负" prop="isWin">
          <el-radio-group :model-value="formData.isWin ?? undefined" @update:model-value="value => formData.isWin = Number(value)">
            <el-radio :value="1">胜</el-radio>
            <el-radio :value="0">负</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="formData.resultStatus === 'NORMAL'" :label="scoreLabel" prop="score">
          <el-input-number v-model="formData.score" :precision="2" :step="0.1" />
        </el-form-item>
        <el-form-item label="成绩说明" prop="scoreText">
          <el-input v-model="formData.scoreText" placeholder="如 3:1、11:9,11:7" style="width: 220px" />
        </el-form-item>
        <el-form-item label="单位" prop="unit">
          <el-input v-model="formData.unit" placeholder="如：秒、米、分" style="width: 150px" />
        </el-form-item>
        <el-form-item label="名次" prop="ranking">
          <el-input-number v-model="formData.ranking" :min="1" :max="100" disabled />
          <span class="form-tip">保存后按项目规则自动计算</span>
        </el-form-item>
        <el-form-item label="积分" prop="points">
          <el-input-number v-model="formData.points" :min="0" :max="100" />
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

    <el-dialog v-model="publicationVisible" title="项目公示预览" width="min(780px, 94vw)"
      :close-on-click-modal="false" :show-close="!savingPublication">
      <div v-if="publicationScope" class="publication-heading">
        <strong>{{ publicationScope.eventName }} · {{ publicationScope.sportItemName }}</strong>
        <el-tag v-if="publication?.leaderboard.total" :type="allPublished ? 'success' : 'info'">
          {{ allPublished ? '已公示' : publishedCount ? '部分公示' : '未公示' }}
        </el-tag>
      </div>
      <LeaderboardTable :rows="publication?.leaderboard.records ?? []" :loading="loadingPublication"
        :empty-text="publicationFailed ? '预览加载失败' : '该项目暂无成绩'" />
      <el-pagination v-if="publication && publication.leaderboard.total > publicationPageSize" class="mt-20"
        :current-page="publication.leaderboard.current" :page-size="publicationPageSize"
        :total="publication.leaderboard.total" layout="total, prev, pager, next" @current-change="loadPublication" />
      <template #footer>
        <el-button :disabled="savingPublication" @click="publicationVisible = false">关闭</el-button>
        <el-button v-if="publicationFailed" @click="loadPublication()">重试</el-button>
        <el-button v-if="publishedCount > 0" :disabled="loadingPublication" :loading="savingPublication"
          @click="changePublication(false)">撤回公示</el-button>
        <el-button v-if="publication?.leaderboard.total && !allPublished" type="primary" :disabled="loadingPublication"
          :loading="savingPublication" @click="changePublication(true)">公示项目成绩</el-button>
      </template>
    </el-dialog>

    <!-- 导入弹窗 -->
    <el-dialog v-model="importDialogVisible" title="导入成绩" width="500px">
      <el-form label-width="100px">
        <el-form-item label="赛事">
          <el-select v-model="importEventId" placeholder="请选择" filterable>
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="选择文件">
          <el-upload
            ref="uploadRef"
            :auto-upload="false"
            :limit="1"
            accept=".xlsx,.xls"
            :on-change="handleFileChange"
          >
            <el-button type="primary">选择Excel文件</el-button>
            <template #tip>
              <div class="el-upload__tip">只能上传 xlsx/xls 文件</div>
            </template>
          </el-upload>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" link @click="downloadTemplate">下载导入模板</el-button>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="importDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="importLoading" @click="submitImport">确定导入</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, FormInstance, FormRules, UploadInstance } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { get, post, put, del } from '@/utils/request'
import service from '@/utils/request'
import LeaderboardTable, { type LeaderboardRow } from './LeaderboardTable.vue'

const userStore = useUserStore()
const router = useRouter()
const statusNames: Record<string, string> = { NORMAL: '正常', DNS: '未出赛', DNF: '未完成', DSQ: '取消资格' }
const loading = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
const eventOptions = ref<any[]>([])
const entryProjects = ref<any[]>([])
const sportItemOptions = ref<any[]>([])
const loadingProjects = ref(false)

const queryParams = reactive({
  current: 1,
  size: 10,
  eventId: null as number | null,
  sportItemId: null as number | null,
  published: undefined as boolean | undefined
})
let listRequest = 0

interface PublicationScope {
  eventId: number
  sportItemId: number
  eventName: string
  sportItemName: string
}

interface PublicationPreview {
  publishedCount: number
  leaderboard: { records: LeaderboardRow[]; total: number; current: number }
}

const publicationVisible = ref(false)
const publicationScope = ref<PublicationScope>()
const publication = ref<PublicationPreview>()
const loadingPublication = ref(false)
const savingPublication = ref(false)
const publicationFailed = ref(false)
const publicationPageSize = 20
const publishedCount = computed(() => publication.value?.publishedCount ?? 0)
const allPublished = computed(() => publishedCount.value > 0 && publishedCount.value === publication.value?.leaderboard.total)
let previewRequest = 0

const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)

const formSportItemOptions = ref<any[]>([])
const participantOptions = ref<any[]>([])

const formData = reactive({
  eventId: null as number | null,
  sportItemId: null as number | null,
  userId: null as number | null,
  score: 0,
  resultStatus: 'NORMAL',
  unit: '',
  resultType: 'SCORE',
  scoreText: '',
  isWin: null as number | null,
  ranking: 1,
  points: 0,
  remark: ''
})

const resultTypeName = computed(() => {
  const map: Record<string, string> = {
    TIME: '计时（按项目单位）',
    DISTANCE: '计距（越大越好）',
    SCORE: '计分 / 计数（按项目排序）',
    WIN_LOSS: '胜负（对抗项目）'
  }
  return map[formData.resultType] || formData.resultType || '未设置'
})

const scoreLabel = computed(() => {
  const map: Record<string, string> = {
    TIME: '用时',
    DISTANCE: '距离',
    SCORE: '得分 / 次数',
    WIN_LOSS: '胜局/得分'
  }
  return map[formData.resultType] || '成绩'
})

const rules: FormRules = {
  eventId: [{ required: true, message: '请选择赛事', trigger: 'change' }],
  sportItemId: [{ required: true, message: '请选择运动项目', trigger: 'change' }],
  userId: [{ required: true, message: '请选择参赛者', trigger: 'change' }],
  score: [{ required: true, message: '请输入成绩', trigger: 'blur' }]
}

const importDialogVisible = ref(false)
const importLoading = ref(false)
const importEventId = ref<number | null>(null)
const uploadRef = ref<UploadInstance>()
const importFile = ref<File | null>(null)

onMounted(() => {
  loadEventOptions()
  loadData()
})

async function loadEventOptions() {
  const res = await get('/results/entry-projects')
  if (res.code === 200) {
    entryProjects.value = res.data || []
    eventOptions.value = Array.from(new Map(entryProjects.value.map(project => [project.eventId, {
      id: project.eventId, name: project.eventName, status: project.eventStatus, endDate: project.endDate
    }])).values())
  }
}

async function loadData() {
  const request = ++listRequest
  loading.value = true
  try {
    const res = await get('/results', { ...queryParams })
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

async function changeQueryEvent() {
  queryParams.sportItemId = null
  await loadEventOptions()
  sportItemOptions.value = entryProjects.value.filter(project => project.eventId === queryParams.eventId)
}

function search() {
  queryParams.current = 1
  void loadData()
}

function resetQuery() {
  queryParams.eventId = null
  queryParams.published = undefined
  void changeQueryEvent()
  search()
}

async function handleAdd() {
  await loadEventOptions()
  if (!entryProjects.value.length) return
  editingId.value = null
  dialogTitle.value = '录入成绩'
  Object.assign(formData, {
    eventId: null, sportItemId: null, userId: null,
    score: 0, resultStatus: 'NORMAL', unit: '', resultType: 'SCORE', scoreText: '', isWin: null,
    ranking: 1, points: 0, remark: ''
  })
  formSportItemOptions.value = []
  participantOptions.value = []
  dialogVisible.value = true
}

async function handleEdit(row: any) {
  editingId.value = row.id
  dialogTitle.value = '编辑成绩'
  await onEventChange(row.eventId)
  await onSportItemChange(row.sportItemId)
  Object.assign(formData, row)
  formData.resultStatus = row.resultStatus || 'NORMAL'
  if (!formData.resultType) {
    const item = formSportItemOptions.value.find((x: any) => x.id === row.sportItemId)
    formData.resultType = item?.scoreType || 'SCORE'
  }
  dialogVisible.value = true
}

async function onEventChange(eventId: number) {
  formData.sportItemId = null
  formData.userId = null
  participantOptions.value = []
  await loadEventOptions()
  formSportItemOptions.value = entryProjects.value.filter(project => project.eventId === eventId)
}

async function onSportItemChange(sportItemId: number) {
  formData.userId = null
  const item = formSportItemOptions.value.find((x: any) => x.id === sportItemId)
  if (item) {
    formData.resultType = item.scoreType || 'SCORE'
    formData.unit = item.scoreUnit || ''
    formData.isWin = null
    formData.scoreText = ''
  }
  if (sportItemId) {
    // 获取该项目已通过审核的报名人员
    const res = await get('/results/entry-participants', { sportItemId })
    if (res.code === 200) {
      participantOptions.value = res.data || []
    }
  } else {
    participantOptions.value = []
  }
}

async function handleSubmit() {
  if (!formRef.value || submitLoading.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (editingId.value) {
        await put(`/results/${editingId.value}`, formData)
        ElMessage.success('更新成功')
      } else {
        await post('/results', formData)
        ElMessage.success('录入成功')
      }
      dialogVisible.value = false
      loadData()
    } finally {
      submitLoading.value = false
    }
  })
}

function openPublication() {
  const { eventId, sportItemId } = queryParams
  if (!eventId || !sportItemId) return
  publicationScope.value = {
    eventId, sportItemId,
    eventName: eventOptions.value.find(event => event.id === eventId)?.name || '赛事',
    sportItemName: sportItemOptions.value.find(item => item.id === sportItemId)?.name || '项目'
  }
  publication.value = undefined
  publicationVisible.value = true
  void loadPublication()
}

async function loadPublication(current = 1) {
  const scope = publicationScope.value
  if (!scope) return
  const request = ++previewRequest
  loadingPublication.value = true
  publicationFailed.value = false
  try {
    const { eventId, sportItemId } = scope
    const res = await get<PublicationPreview>('/results/publication', {
      eventId, sportItemId, current, size: publicationPageSize
    })
    if (request === previewRequest) publication.value = res.data
  } catch {
    if (request === previewRequest) {
      publicationFailed.value = true
      publication.value = undefined
    }
  } finally {
    if (request === previewRequest) loadingPublication.value = false
  }
}

async function changePublication(published: boolean) {
  const scope = publicationScope.value
  if (!scope || savingPublication.value || loadingPublication.value) return
  const label = published ? '公示' : '撤回公示'
  const message = published
    ? `确定公示「${scope.sportItemName}」的全部成绩？`
    : `确定撤回「${scope.sportItemName}」的公示？学生两处成绩查询中的相关记录会移除。`
  savingPublication.value = true
  try {
    const confirmed = await ElMessageBox.confirm(message, label + '项目成绩', { type: 'warning' })
      .then(() => true, () => false)
    if (!confirmed) return
    const { eventId, sportItemId } = scope
    await put('/results/publication', null, { params: { eventId, sportItemId, published } })
    ElMessage.success(label + '成功')
    queryParams.current = 1
    await Promise.all([loadPublication(), loadData()])
  } catch {
    // 错误由全局请求提示处理
  } finally {
    savingPublication.value = false
  }
}

async function handleDelete(row: any) {
  await ElMessageBox.confirm('确定要删除该成绩记录吗？', '提示', { type: 'warning' })
  await del(`/results/${row.id}`)
  ElMessage.success('删除成功')
  loadData()
}

function canSubmitRecord(row: { published: boolean; resultStatus: string; score: number; sportItemName: string; eventId: number }) {
  const event = eventOptions.value.find(event => event.id === row.eventId)
  return row.published && row.resultStatus === 'NORMAL' && row.score > 0 && (!event || event.status === 4)
    && /^(男子|女子|混合)?(100米|跳远|铅球|4[×xX]100米接力|50米自由泳)$/.test(row.sportItemName.replace(/\s/g, ''))
}

async function submitRecord(row: { id: number; eventId: number; sportItemName: string }) {
  const date = eventOptions.value.find(event => event.id === row.eventId)?.endDate || ''
  try {
    const result = await ElMessageBox.prompt('请输入创纪录日期（YYYY-MM-DD），并核对原始成绩和项目组别。',
      '提报校纪录 · ' + row.sportItemName, {
        inputValue: date,
        inputPattern: /^\d{4}-\d{2}-\d{2}$/,
        inputErrorMessage: '请按 YYYY-MM-DD 格式输入日期',
        confirmButtonText: '提交'
      })
    await post('/school-records', { resultId: row.id, achievedOn: result.value })
    ElMessage.success('已提报，待赛事组织者核定')
  } catch {
    // 取消或请求错误无需额外提示
  }
}

async function downloadFile(url: string, params: any, fileName: string) {
  const resp: any = await service.get(url, { params, responseType: 'blob' })
  const blob = new Blob([resp.data], {
    type: resp.headers['content-type'] || 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
  })
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = fileName
  link.click()
  URL.revokeObjectURL(link.href)
}

async function handleExport() {
  if (!queryParams.eventId) {
    ElMessage.warning('请先选择赛事')
    return
  }
  await downloadFile('/results/export', { eventId: queryParams.eventId }, '成绩导出.xlsx')
}

function handleImport() {
  importEventId.value = null
  importFile.value = null
  importDialogVisible.value = true
}

function handleFileChange(file: any) {
  importFile.value = file.raw
}

async function downloadTemplate() {
  await downloadFile('/results/template', undefined, '成绩导入模板.xlsx')
}

async function submitImport() {
  if (!importEventId.value) {
    ElMessage.warning('请选择赛事')
    return
  }
  if (!importFile.value) {
    ElMessage.warning('请选择文件')
    return
  }
  
  importLoading.value = true
  try {
    const formData = new FormData()
    formData.append('file', importFile.value)
    formData.append('eventId', String(importEventId.value))
    
    const res = await post('/results/import', formData)
    const summary: any = res.data || {}
    ElMessage.success(`导入完成：成功 ${summary.success ?? 0} 条，失败 ${summary.fail ?? 0} 条`)
    if (summary.errors && summary.errors.length > 0) {
      console.warn('导入失败明细', summary.errors)
    }
    importDialogVisible.value = false
    loadData()
  } finally {
    importLoading.value = false
  }
}
</script>

<style scoped>
.result-row-name {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.result-event-filter {
  width: min(245px, 45vw);
}

.result-item-filter {
  width: min(200px, 45vw);
}

.result-status-filter {
  width: 125px;
}

.publication-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  margin-bottom: 14px;
}
</style>

<style scoped>
.form-tip {
  margin-left: 10px;
  color: #94a3b8;
  font-size: 12px;
}
</style>
