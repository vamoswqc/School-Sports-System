<template>
  <div class="page-container">
    <el-card shadow="never">
      <!-- 顶部筛选栏与操作 -->
      <div class="news-toolbar">
        <div class="news-type-pills" role="group" aria-label="按资讯分类筛选">
          <button v-for="opt in typeFilters" :key="opt.value" type="button"
            class="news-type-pill" :aria-pressed="queryParams.type === opt.value"
            @click="selectNewsType(opt.value)">
            {{ opt.label }}
          </button>
        </div>
        <div class="news-toolbar-right">
          <el-input v-model="queryParams.title" placeholder="搜索资讯标题" clearable style="width: 210px"
            @keyup.enter="searchNews" @clear="searchNews" />
          <el-select v-if="userStore.isStaff" v-model="queryParams.status" placeholder="全部状态" clearable style="width: 120px"
            @change="searchNews">
            <el-option label="草稿" :value="0" />
            <el-option label="已发布" :value="1" />
            <el-option label="已下架" :value="2" />
          </el-select>
          <el-button type="primary" @click="searchNews">查询</el-button>
          <el-radio-group v-model="viewMode" size="small" aria-label="视图切换">
            <el-radio-button value="cards">资讯卡片</el-radio-button>
            <el-radio-button value="table">列表</el-radio-button>
          </el-radio-group>
          <el-button v-if="isAdmin" type="primary" @click="handleAdd">
            <el-icon><Plus /></el-icon>{{ userStore.isSystemAdmin ? '新增系统公告' : '新增赛事资讯' }}
          </el-button>
        </div>
      </div>

      <!-- 资讯卡片流 -->
      <div v-if="viewMode === 'cards'" v-loading="loading" class="news-card-stage">
        <div v-if="tableData.length" class="news-card-grid">
          <article v-for="row in tableData" :key="row.id" class="news-card"
            :class="[`is-${(row.type || 'NEWS').toLowerCase()}`, { 'is-pinned': row.isTop === 1 }]"
            @click="handleView(row)">
            <header class="news-card-head">
              <div class="news-card-tags">
                <el-tag size="small" :type="getTypeTagType(row.type)" effect="light">{{ row.typeName }}</el-tag>
                <el-tag v-if="row.isTop === 1" size="small" type="danger" effect="plain">置顶</el-tag>
                <el-tag v-if="userStore.isStaff && row.status !== 1" size="small" :type="getStatusType(row.status)" effect="plain">
                  {{ row.statusName }}
                </el-tag>
              </div>
              <span class="news-card-date">{{ (row.publishTime || row.createTime || '').slice(0, 10) || '未发布' }}</span>
            </header>

            <h3 class="news-card-title">{{ row.title }}</h3>
            <p class="news-card-excerpt">{{ excerptOf(row.content) }}</p>

            <footer class="news-card-foot" @click.stop>
              <div class="news-card-meta">
                <span>{{ row.authorName || '体育部' }}</span>
                <span>· 浏览 {{ row.viewCount ?? 0 }}</span>
              </div>
              <div class="news-card-ops">
                <template v-if="isAdmin && canManageNews(row)">
                  <el-button type="primary" link size="small" @click="handleEdit(row)">编辑</el-button>
                  <el-button v-if="row.status !== 1" type="success" link size="small" @click="handlePublish(row)">发布</el-button>
                  <el-button v-if="row.status === 1" type="warning" link size="small" @click="handleOffline(row)">下架</el-button>
                  <el-button type="danger" link size="small" @click="handleDelete(row)">删除</el-button>
                </template>
                <el-button type="primary" link size="small" @click="handleView(row)">阅读全文 →</el-button>
              </div>
            </footer>
          </article>
        </div>
        <el-empty v-else-if="!loading" description="暂无资讯公告" />
      </div>

      <!-- 数据表格 -->
      <el-table v-else :data="tableData" v-loading="loading" class="management-table">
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
            <span v-else style="font-size: 12px; color: #909399">—</span>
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

    <!-- 资讯阅读抽屉 -->
    <el-drawer v-model="detailDialogVisible" :title="currentNews.typeName || '资讯详情'" size="min(620px, 95vw)" destroy-on-close>
      <article class="news-detail">
        <div class="news-detail-tags">
          <el-tag size="small" :type="getTypeTagType(currentNews.type)" effect="light">{{ currentNews.typeName }}</el-tag>
          <el-tag v-if="currentNews.isTop === 1" size="small" type="danger" effect="plain">置顶</el-tag>
        </div>
        <h2 class="news-detail-title">{{ currentNews.title }}</h2>
        <div class="news-meta">
          <span v-if="currentNews.authorName">发布者：{{ currentNews.authorName }}</span>
          <span v-if="currentNews.publishTime">发布时间：{{ currentNews.publishTime }}</span>
          <span>浏览量：{{ currentNews.viewCount ?? 0 }}</span>
        </div>
        <el-divider />
        <NewsBody :content="currentNews.content" />
      </article>
    </el-drawer>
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
const viewMode = ref<'cards' | 'table'>('cards')
const typeFilters = [
  { label: '全部资讯', value: '' },
  { label: '公告', value: 'ANNOUNCEMENT' },
  { label: '新闻', value: 'NEWS' },
  { label: '通知', value: 'NOTICE' }
]

function searchNews() {
  queryParams.current = 1
  loadData()
}

function selectNewsType(type: string) {
  if (queryParams.type === type) return
  queryParams.type = type
  searchNews()
}

function excerptOf(content?: string) {
  if (!content) return '点击查看详细内容。'
  const plain = content.replace(/[#*`>\-_[\]]/g, '').replace(/\s+/g, ' ').trim()
  return plain.length > 96 ? `${plain.slice(0, 96)}…` : plain
}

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
.news-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
  padding: 14px 16px;
  border-radius: 12px;
  background: #f7fafa;
  border: 1px solid #e4eeee;
}

.news-type-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.news-type-pill {
  padding: 6px 14px;
  border-radius: 99px;
  border: 1px solid #dbe7e7;
  background: #fff;
  color: #5b727a;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
  transition: border-color .15s, background-color .15s, color .15s;
}

.news-type-pill:hover {
  border-color: #96cbc0;
  color: #168578;
}

.news-type-pill[aria-pressed='true'] {
  border-color: #168578;
  background: #e9f5f2;
  color: #168578;
  font-weight: 600;
}

.news-toolbar-right {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.news-card-stage {
  min-height: 120px;
}

.news-card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(310px, 1fr));
  gap: 14px;
}

.news-card {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 10px;
  padding: 18px;
  border: 1px solid #e3eded;
  border-left: 4px solid #168578;
  border-radius: 12px;
  background: #fff;
  cursor: pointer;
  transition: transform .16s, border-color .16s, box-shadow .16s;
}

.news-card.is-news {
  border-left-color: #4f88b8;
}

.news-card.is-notice {
  border-left-color: #c98f32;
}

.news-card:hover {
  transform: translateY(-2px);
  border-color: #9ecfc2;
  box-shadow: 0 8px 22px rgb(20 68 62 / 7%);
}

.news-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.news-card-tags {
  display: flex;
  align-items: center;
  gap: 6px;
}

.news-card-date {
  font-size: 12px;
  color: #889ca4;
}

.news-card-title {
  margin: 0;
  font-size: 16px;
  line-height: 1.45;
  color: #243b48;
  font-weight: 650;
}

.news-card-excerpt {
  margin: 0;
  font-size: 13px;
  line-height: 1.65;
  color: #6b818a;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.news-card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 10px;
  border-top: 1px solid #edf3f3;
}

.news-card-meta {
  font-size: 12px;
  color: #7c929a;
  display: flex;
  gap: 4px;
}

.news-card-ops {
  display: flex;
  align-items: center;
  gap: 6px;
}

.news-detail {
  padding: 4px 6px 20px;
}

.news-detail-tags {
  display: flex;
  gap: 6px;
  margin-bottom: 10px;
}

.news-detail-title {
  margin: 0 0 10px;
  font-size: 21px;
  line-height: 1.4;
  color: #243b48;
}

.news-meta {
  color: #7d929b;
  font-size: 13px;
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
}

.news-content {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.8;
  font-size: 15px;
}
</style>
