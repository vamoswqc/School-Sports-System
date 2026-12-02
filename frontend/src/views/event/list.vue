<template>
  <div class="page-container">
    <el-card shadow="never">
      <!-- 搜索表单 -->
      <el-form :inline="true" class="search-form" @submit.prevent="search">
        <el-form-item label="项目名称">
          <el-input v-model="queryParams.itemName" maxlength="100" placeholder="请输入项目关键词" clearable />
        </el-form-item>
        <el-form-item label="赛事名称">
          <el-input v-model="queryParams.name" placeholder="请输入赛事名称" clearable />
        </el-form-item>
        <el-form-item label="赛事类型">
          <el-select v-model="queryParams.type" placeholder="请选择" clearable>
            <el-option label="田径" value="TRACK_FIELD" />
            <el-option label="球类" value="BALL" />
            <el-option label="游泳" value="SWIMMING" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="queryParams.status" placeholder="请选择" clearable>
            <el-option v-if="!userStore.isStudent" label="草稿" :value="1" />
            <el-option label="报名中" :value="2" />
            <el-option label="进行中" :value="3" />
            <el-option label="已结束" :value="4" />
            <el-option v-if="!userStore.isStudent" label="已取消" :value="5" />
          </el-select>
        </el-form-item>
        <el-form-item label="开赛日期">
          <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD"
            start-placeholder="起始日期" end-placeholder="截止日期" />
        </el-form-item>
        <el-form-item v-if="userStore.isStudent">
          <el-checkbox v-model="queryParams.openForRegistration">仅显示有可报名项目的赛事</el-checkbox>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- 操作按钮 -->
      <div v-if="userStore.isAdmin" class="mb-10">
        <el-button type="primary" @click="handleAdd">
          <el-icon><Plus /></el-icon>新增赛事
        </el-button>
        <el-button :disabled="!canBatchPublish" :loading="batchLoading" @click="batchStatus('publish')">批量发布</el-button>
        <el-button :disabled="!canBatchCancel" :loading="batchLoading" @click="batchStatus('cancel')">批量取消</el-button>
      </div>

      <!-- 数据表格 -->
      <el-table :data="tableData" v-loading="loading" border stripe row-key="id" @selection-change="selectRows">
        <el-table-column v-if="userStore.isAdmin" type="selection" width="48" />
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="name" label="赛事名称" min-width="150" show-overflow-tooltip />
        <el-table-column v-if="searchedProject" label="匹配项目" min-width="180">
          <template #default="{ row }">
            <div class="project-links">
              <RouterLink v-for="item in row.matchingProjects" :key="item.id" class="project-link"
                :to="eventDetailLink(row.id, item.id)">{{ item.name }}</RouterLink>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="typeName" label="类型" width="100" />
        <el-table-column prop="startDate" label="开始日期" width="120" />
        <el-table-column prop="endDate" label="结束日期" width="120" />
        <el-table-column prop="regEndDate" label="报名截止" width="120" />
        <el-table-column prop="location" label="地点" width="150" />
        <el-table-column prop="statusName" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)">{{ row.statusName }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" :width="userStore.isAdmin ? 250 : 92" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="handleView(row)">查看</el-button>
            <el-button v-if="userStore.isAdmin && [1, 2].includes(row.status)" type="primary" link @click="handleEdit(row)">编辑</el-button>
            <el-button v-if="userStore.isAdmin && row.status === 1" type="success" link @click="handlePublish(row)">发布</el-button>
            <el-button v-if="userStore.isAdmin && row.status === 2"
              type="success" link :disabled="dayjs().format('YYYY-MM-DD') <= row.regEndDate"
              @click="handleProgress(row, 'start')">开始</el-button>
            <el-button v-if="userStore.isAdmin && row.status === 3" type="success" link @click="handleProgress(row, 'finish')">结束</el-button>
            <el-button v-if="userStore.isAdmin && [2, 3].includes(row.status)" type="danger" link @click="handleCancel(row)">取消</el-button>
            <el-button v-if="userStore.isAdmin && row.status === 1" type="danger" link @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 分页 -->
      <el-pagination
        v-if="total > 0"
        class="mt-20"
        v-model:current-page="queryParams.current"
        v-model:page-size="queryParams.size"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="search"
        @current-change="updateQuery"
      />
    </el-card>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="100px">
        <el-form-item label="赛事名称" prop="name">
          <el-input v-model="formData.name" maxlength="100" show-word-limit placeholder="请输入赛事名称" />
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
        <el-form-item label="赛事描述" prop="description">
          <el-input v-model="formData.description" type="textarea" maxlength="2000" show-word-limit :rows="3" placeholder="请输入赛事描述" />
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
import { ref, reactive, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { useUserStore } from '@/stores/user'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import { get, post, put, del } from '@/utils/request'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const loading = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
const dateRange = ref<[string, string] | null>(null)
const selection = ref<{ id: number; status: number }[]>([])
const batchLoading = ref(false)
const canBatchPublish = computed(() => selection.value.length && selection.value.every(row => row.status === 1))
const canBatchCancel = computed(() => selection.value.length && selection.value.every(row => [2, 3].includes(row.status)))

function selectRows(rows: { id: number; status: number }[]) {
  selection.value = rows
}

async function batchStatus(action: 'publish' | 'cancel') {
  const ids = selection.value.map(row => row.id)
  if (!ids.length || batchLoading.value) return
  const label = action === 'publish' ? '发布' : '取消'
  const notice = action === 'cancel' ? '，相关报名与未完成场次将一并失效' : ''
  const confirmed = await ElMessageBox.confirm(
    '确定' + label + '所选 ' + ids.length + ' 场赛事' + notice + '？', '提示', { type: 'warning' }
  ).then(() => true, () => false)
  if (!confirmed) return
  batchLoading.value = true
  try {
    await post('/events/batch-status', { ids, action })
    ElMessage.success('已批量' + label)
    await loadData()
  } finally {
    batchLoading.value = false
  }
}

const queryParams = reactive({
  current: 1,
  size: 10,
  name: '',
  type: '',
  status: undefined as number | undefined,
  itemName: '',
  openForRegistration: false
})
const searchedProject = computed(() => queryText('itemName'))
let listRequest = 0

const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)

const formData = reactive({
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

function queryText(key: string) {
  const value = route.query[key]
  return typeof value === 'string' ? value : ''
}

function queryPage(key: string, fallback: number) {
  const value = Number(queryText(key))
  return Number.isSafeInteger(value) && value > 0 ? value : fallback
}

const appliedQuery = computed(() => ({
    current: queryPage('current', 1),
    size: queryPage('size', 10),
    name: queryText('name'),
    type: queryText('type'),
    status: queryPage('status', 0) || undefined,
    itemName: searchedProject.value,
    openForRegistration: userStore.isStudent && queryText('openForRegistration') === 'true',
    startFrom: queryText('startFrom') || undefined,
    startTo: queryText('startTo') || undefined
}))

watch(() => route.query, () => {
  if (route.name !== 'Events') return
  const { startFrom, startTo, ...filters } = appliedQuery.value
  Object.assign(queryParams, filters)
  dateRange.value = startFrom && startTo ? [startFrom, startTo] : null
  void loadData()
}, { immediate: true })

async function loadData() {
  const request = ++listRequest
  loading.value = true
  try {
    const res = await get('/events', appliedQuery.value)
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

function resetQuery() {
  queryParams.name = ''
  queryParams.type = ''
  queryParams.status = undefined
  queryParams.itemName = ''
  dateRange.value = null
  queryParams.openForRegistration = false
  search()
}

function search() {
  queryParams.current = 1
  updateQuery()
}

function updateQuery() {
  const to = {
    name: 'Events',
    query: {
      current: queryParams.current > 1 ? queryParams.current : undefined,
      size: queryParams.size !== 10 ? queryParams.size : undefined,
      itemName: queryParams.itemName.trim() || undefined,
      name: queryParams.name.trim() || undefined,
      type: queryParams.type || undefined,
      status: queryParams.status || undefined,
      openForRegistration: queryParams.openForRegistration ? 'true' : undefined,
      startFrom: dateRange.value?.[0],
      startTo: dateRange.value?.[1]
    }
  }
  if (router.resolve(to).fullPath === route.fullPath) {
    void loadData()
  } else {
    void router.replace(to)
  }
}

function getStatusType(status: number): any {
  const map: Record<number, string> = {
    1: 'info',
    2: 'primary',
    3: 'success',
    4: 'warning',
    5: 'danger'
  }
  return map[status] || 'info'
}

function handleAdd() {
  editingId.value = null
  dialogTitle.value = '新增赛事'
  Object.assign(formData, {
    name: '', type: '', startDate: '', endDate: '',
    regStartDate: '', regEndDate: '', location: '',
    organizer: '', contactPhone: '', description: ''
  })
  dialogVisible.value = true
}

function handleEdit(row: any) {
  editingId.value = row.id
  dialogTitle.value = '编辑赛事'
  Object.assign(formData, row)
  dialogVisible.value = true
}

function eventDetailLink(id: number, sportItemId?: number) {
  return { name: 'EventDetail', params: { id }, query: { itemName: searchedProject.value || undefined, sportItemId } }
}

function handleView(row: { id: number }) {
  router.push(eventDetailLink(row.id))
}

async function handleSubmit() {
  if (!formRef.value || submitLoading.value) return
  await formRef.value.validate(async (valid) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (editingId.value) {
        await put(`/events/${editingId.value}`, formData)
        ElMessage.success('更新成功')
      } else {
        await post('/events', formData)
        ElMessage.success('创建成功')
      }
      dialogVisible.value = false
      loadData()
    } finally {
      submitLoading.value = false
    }
  })
}

async function handlePublish(row: any) {
  await ElMessageBox.confirm('确定要发布该赛事吗？', '提示', { type: 'warning' })
  await post(`/events/${row.id}/publish`)
  ElMessage.success('发布成功')
  loadData()
}

async function handleProgress(row: any, action: 'start' | 'finish') {
  const label = action === 'start' ? '开始' : '结束'
  await ElMessageBox.confirm('确定要' + label + '该赛事吗？', '提示', { type: 'warning' })
  await post('/events/' + row.id + '/' + action)
  ElMessage.success(label + '赛事成功')
  await loadData()
}

async function handleCancel(row: any) {
  await ElMessageBox.confirm('取消后关联的待审核或已通过报名、未结束赛程与对阵将一并取消。确定继续吗？', '提示', { type: 'warning' })
  await post(`/events/${row.id}/cancel`)
  ElMessage.success('取消成功')
  loadData()
}

async function handleDelete(row: any) {
  await ElMessageBox.confirm('确定要删除该赛事吗？', '提示', { type: 'warning' })
  await del(`/events/${row.id}`)
  ElMessage.success('删除成功')
  loadData()
}
</script>

<style scoped>
.project-links {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
}

.project-link {
  color: var(--el-color-primary);
}

.project-link:hover {
  text-decoration: underline;
}
</style>
