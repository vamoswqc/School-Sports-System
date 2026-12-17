<template>
  <div class="page-container">
    <el-card shadow="never">
      <!-- 搜索表单 -->
      <el-form :inline="true" class="search-form">
        <el-form-item label="标题">
          <el-input v-model="queryParams.title" placeholder="请输入标题" clearable />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="queryParams.type" placeholder="请选择" clearable>
            <el-option label="公告" value="ANNOUNCEMENT" />
            <el-option label="新闻" value="NEWS" />
            <el-option label="通知" value="NOTICE" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="userStore.isStaff" label="状态">
          <el-select v-model="queryParams.status" placeholder="请选择" clearable>
            <el-option label="草稿" :value="0" />
            <el-option label="已发布" :value="1" />
            <el-option label="已下架" :value="2" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="loadData">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- 操作按钮 -->
      <div class="mb-10" v-if="isAdmin">
        <el-button type="primary" @click="handleAdd">
          <el-icon><Plus /></el-icon>{{ userStore.isSystemAdmin ? '新增系统公告' : '新增赛事资讯' }}
        </el-button>
      </div>

      <!-- 数据表格 -->
      <el-table :data="tableData" v-loading="loading" border stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="title" label="标题" min-width="200">
          <template #default="{ row }">
            <el-link type="primary" @click="handleView(row)">{{ row.title }}</el-link>
          </template>
        </el-table-column>
        <el-table-column prop="typeName" label="类型" width="100">
          <template #default="{ row }">
            <el-tag :type="getTypeTagType(row.type)">{{ row.typeName }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="authorName" label="作者" width="100" />
        <el-table-column prop="viewCount" label="浏览量" width="100" />
        <el-table-column prop="statusName" label="状态" width="100" v-if="userStore.isStaff">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)">{{ row.statusName }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="publishTime" label="发布时间" width="160" />
        <el-table-column label="操作" width="200" fixed="right" v-if="isAdmin">
          <template #default="{ row }">
            <template v-if="canManageNews(row)">
              <el-button type="primary" link @click="handleEdit(row)">编辑</el-button>
              <el-button v-if="row.status !== 1" type="success" link @click="handlePublish(row)">发布</el-button>
              <el-button v-if="row.status === 1" type="warning" link @click="handleOffline(row)">下架</el-button>
              <el-button type="danger" link @click="handleDelete(row)">删除</el-button>
            </template>
            <span v-else style="font-size: 12px; color: #909399">
              {{ userStore.isSystemAdmin ? '赛事资讯（只读）' : '系统公告（只读）' }}
            </span>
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
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="min(800px, calc(100vw - 24px))" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="80px">
        <el-form-item label="标题" prop="title">
          <el-input v-model="formData.title" maxlength="200" show-word-limit placeholder="请输入新闻或公告标题" />
        </el-form-item>
        <el-form-item label="类型" prop="type">
          <el-select v-model="formData.type" placeholder="请选择">
            <el-option label="公告" value="ANNOUNCEMENT" />
            <el-option label="新闻" value="NEWS" />
            <el-option label="通知" value="NOTICE" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="userStore.isEventOrganizer" label="关联赛事" prop="eventId">
          <el-select v-model="formData.eventId" placeholder="请选择关联赛事" clearable filterable>
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="内容" prop="content">
          <div style="width: 100%">
            <el-button-group class="mb-10">
              <el-button size="small" @click="formatContent('heading')">小标题</el-button>
              <el-button size="small" @click="formatContent('bold')">加粗</el-button>
              <el-button size="small" @click="formatContent('list')">项目列表</el-button>
              <el-button size="small" @click="showPreview = !showPreview">{{ showPreview ? '收起预览' : '预览' }}</el-button>
            </el-button-group>
            <el-input ref="contentEditor" v-model="formData.content" type="textarea" :rows="10"
              maxlength="10000" show-word-limit placeholder="请输入内容，可选中文字后设置格式" />
            <NewsBody v-if="showPreview" :content="formData.content" class="mt-10" />
          </div>
        </el-form-item>
        <el-form-item label="发布时间" prop="publishTime">
          <el-date-picker v-model="formData.publishTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="留空则立即发布，可选择未来时间" />
        </el-form-item>
        <el-form-item label="置顶" prop="isTop">
          <el-switch v-model="formData.isTop" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button :loading="submitLoading" @click="handleSubmit(false)">{{ editingStatus === 1 ? '保存修改' : '保存草稿' }}</el-button>
        <el-button v-if="editingStatus !== 1" type="primary" :loading="submitLoading" @click="handleSubmit(true)">保存并发布</el-button>
      </template>
    </el-dialog>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailDialogVisible" :title="currentNews.title" width="min(800px, calc(100vw - 24px))">
      <div class="news-detail">
        <div class="news-meta">
          <span v-if="currentNews.authorName">作者：{{ currentNews.authorName }}</span>
          <span>发布时间：{{ currentNews.publishTime }}</span>
          <span>浏览量：{{ currentNews.viewCount }}</span>
        </div>
        <el-divider />
        <NewsBody :content="currentNews.content" />
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, nextTick } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import NewsBody from './NewsBody.vue'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { get, post, put, del } from '@/utils/request'
import { useStudentShortcuts } from '@/router/studentShortcuts'

const userStore = useUserStore()
const { remember, restore } = useStudentShortcuts()

const isAdmin = computed(() => userStore.isAdmin)

function canManageNews(row: any) {
  if (userStore.isEventOrganizer) return !!row.eventId
  if (userStore.isSystemAdmin) return !row.eventId
  return false
}

const loading = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
const eventOptions = ref<any[]>([])

const defaultQuery = {
  current: 1,
  size: 10,
  title: '',
  type: '',
  status: null as number | null
}
const queryParams = reactive({ ...defaultQuery, ...restore<typeof defaultQuery>('newsView') })
onBeforeRouteLeave(() => remember('newsView', { ...queryParams }))

const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)
const editingStatus = ref(0)

const formData = reactive({
  title: '',
  type: '',
  eventId: null as number | null,
  content: '',
  isTop: 0,
  publishTime: ''
})

const rules = computed<FormRules>(() => ({
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  type: [{ required: true, message: '请选择类型', trigger: 'change' }],
  eventId: userStore.isEventOrganizer ? [{ required: true, message: '请选择关联赛事', trigger: 'change' }] : [],
  content: [{ required: true, message: '请输入内容', trigger: 'blur' }]
}))

const showPreview = ref(false)
const contentEditor = ref<{ textarea?: HTMLTextAreaElement }>()
const detailDialogVisible = ref(false)

function formatContent(format: 'heading' | 'bold' | 'list') {
  const input = contentEditor.value?.textarea
  if (!input) return
  const start = input.selectionStart
  const end = input.selectionEnd
  const selected = formData.content.slice(start, end)
  const marker = format === 'heading' ? '## ' : '- '
  const prefix = start > 0 && formData.content[start - 1] !== '\n' ? '\n' : ''
  const formatted = format === 'bold'
    ? '**' + (selected || '加粗文字') + '**'
    : prefix + (selected || (format === 'heading' ? '小标题' : '条目')).split('\n').map(line => marker + line).join('\n')
  formData.content = formData.content.slice(0, start) + formatted + formData.content.slice(end)
  nextTick(() => {
    input.focus()
    input.setSelectionRange(start, start + formatted.length)
  })
}
const currentNews = ref<any>({})

onMounted(() => {
  loadEventOptions()
  loadData()
})

async function loadEventOptions() {
  const res = await get('/events', { size: 100 })
  if (res.code === 200) {
    eventOptions.value = res.data.records || []
  }
}

async function loadData() {
  loading.value = true
  try {
    const res = await get('/news', queryParams)
    if (res.code === 200) {
      tableData.value = res.data.records
      total.value = res.data.total
    }
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  queryParams.title = ''
  queryParams.type = ''
  queryParams.status = null
  queryParams.current = 1
  loadData()
}

function getTypeTagType(type: string): any {
  const map: Record<string, string> = {
    ANNOUNCEMENT: 'danger',
    NEWS: 'primary',
    NOTICE: 'warning'
  }
  return map[type] || 'info'
}

function getStatusType(status: number): any {
  const map: Record<number, string> = {
    0: 'info',      // 草稿
    1: 'success',   // 已发布
    2: 'warning'    // 已下架
  }
  return map[status] || 'info'
}

function handleAdd() {
  editingId.value = null
  dialogTitle.value = '新增新闻公告'
  editingStatus.value = 0
  showPreview.value = false
  Object.assign(formData, {
    title: '', type: '', eventId: null, content: '', isTop: 0, publishTime: ''
  })
  dialogVisible.value = true
}

async function handleEdit(row: any) {
  const res = await get(`/news/${row.id}`)
  editingStatus.value = res.data.status
  editingId.value = row.id
  dialogTitle.value = '编辑新闻公告'
  showPreview.value = false
  const news = res.data
  Object.assign(formData, { title: news.title, type: news.type, eventId: news.eventId ?? null,
    content: news.content, isTop: news.isTop ?? 0, publishTime: news.publishTime ?? '' })
  dialogVisible.value = true
}

async function handleView(row: any) {
  const res = await get(`/news/${row.id}`)
  if (res.code === 200) {
    currentNews.value = { ...row, ...res.data }
    detailDialogVisible.value = true
  }
}

async function handleSubmit(publish: boolean) {
  if (!formRef.value || submitLoading.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (editingId.value) {
        await put('/news/' + editingId.value + '?publish=' + publish, { ...formData, publishTime: formData.publishTime || null })
        ElMessage.success(publish ? '已保存并发布' : '修改已保存')
      } else {
        await post('/news?publish=' + publish, { ...formData, publishTime: formData.publishTime || null })
        ElMessage.success(publish ? '已保存并发布' : '草稿已保存')
      }
      dialogVisible.value = false
      loadData()
    } finally {
      submitLoading.value = false
    }
  })
}

async function handlePublish(row: any) {
  await ElMessageBox.confirm('确定要发布该资讯吗？', '提示', { type: 'warning' })
  await post(`/news/${row.id}/publish`)
  ElMessage.success('发布成功')
  loadData()
}

async function handleOffline(row: any) {
  await ElMessageBox.confirm('确定要下架该资讯吗？', '提示', { type: 'warning' })
  await post(`/news/${row.id}/offline`)
  ElMessage.success('下架成功')
  loadData()
}

async function handleDelete(row: any) {
  await ElMessageBox.confirm('确定要删除该资讯吗？', '提示', { type: 'warning' })
  await del(`/news/${row.id}`)
  ElMessage.success('删除成功')
  loadData()
}
</script>

<style scoped>
.news-detail {
  padding: 20px;
}

.news-meta {
  color: #909399;
  font-size: 14px;
}

.news-meta span {
  margin-right: 20px;
}

.news-content {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.8;
  font-size: 15px;
}
</style>
