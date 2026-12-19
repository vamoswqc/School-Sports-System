<template>
  <div class="page-container catalog-page">
    <header class="catalog-heading">
      <div class="catalog-heading-main">
        <span class="catalog-heading-icon" aria-hidden="true"><el-icon><Bell /></el-icon></span>
        <h1>资讯公告</h1>
      </div>
      <el-button v-if="isAdmin" type="primary" :icon="Plus" @click="handleAdd">
        {{ userStore.isSystemAdmin ? '新增系统公告' : '新增赛事资讯' }}
      </el-button>
    </header>

    <section class="news-directory" aria-label="资讯列表">
      <div class="catalog-toolbar news-toolbar">
        <form class="news-search" aria-label="搜索资讯" @submit.prevent="searchNews">
          <el-input v-model="queryParams.title" class="news-title-input" aria-label="资讯标题"
            :prefix-icon="Search" placeholder="搜索资讯标题" clearable @clear="searchNews" />
          <el-select v-if="userStore.isStaff" v-model="queryParams.status" class="news-status-select"
            aria-label="发布状态" placeholder="全部发布状态" clearable @change="searchNews">
            <el-option label="草稿" :value="0" />
            <el-option label="已发布" :value="1" />
            <el-option label="已下架" :value="2" />
          </el-select>
          <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
        </form>
        <el-radio-group v-model="viewMode" class="news-view-toggle" aria-label="资讯视图">
          <el-radio-button value="cards"><el-icon aria-hidden="true"><Grid /></el-icon>卡片</el-radio-button>
          <el-radio-button value="table"><el-icon aria-hidden="true"><List /></el-icon>列表</el-radio-button>
        </el-radio-group>
      </div>
      <div class="catalog-results">
        <div class="catalog-tabs" role="group" aria-label="按资讯分类筛选">
          <button v-for="opt in typeFilters" :key="opt.value" type="button"
            class="catalog-tab" :aria-pressed="queryParams.type === opt.value"
            @click="selectNewsType(opt.value)">
            {{ opt.label }}
          </button>
        </div>
        <span class="catalog-count" aria-live="polite">{{ loading ? '加载中' : '共 ' + total + ' 条资讯' }}</span>
      </div>

      <!-- 资讯卡片流 -->
      <div v-if="viewMode === 'cards'" v-loading="loading" class="news-card-stage">
        <div v-if="tableData.length" class="catalog-grid">
          <article v-for="row in tableData" :key="row.id" class="catalog-card news-card"
            :class="[`news-card--${(row.type || 'NEWS').toLowerCase()}`, { 'is-pinned-feature': row.isTop === 1 }]"
            :data-mark="row.type === 'NOTICE' ? '通' : row.type === 'NEWS' ? '闻' : '告'"
            @click="handleView(row)">
            <header class="news-card-head">
              <div class="news-card-tags">
                <span class="news-category"><el-icon aria-hidden="true"><component :is="newsTypeIcons[row.type] || Document" /></el-icon>{{ row.typeName }}</span>
                <span v-if="row.isTop === 1" class="news-pinned"><el-icon aria-hidden="true"><Top /></el-icon>置顶</span>
                <el-tag v-if="userStore.isStaff && row.status !== 1" size="small" :type="getStatusType(row.status)" effect="plain">
                  {{ row.statusName }}
                </el-tag>
              </div>
              <time class="news-card-date" :datetime="(row.publishTime || row.createTime || '').slice(0, 10) || undefined">
                {{ (row.publishTime || row.createTime || '').slice(0, 10) || '未发布' }}
              </time>
            </header>

            <h2 class="news-card-title"><button type="button" @click.stop="handleView(row)">{{ row.title }}</button></h2>
            <p class="news-card-excerpt">{{ excerptOf(row.content) }}</p>

            <footer class="catalog-footer news-card-foot" @click.stop>
              <div class="news-card-meta">
                <span>{{ row.authorName || '体育部' }}</span>
                <span class="news-card-views"><el-icon aria-hidden="true"><View /></el-icon>浏览 {{ row.viewCount ?? 0 }}</span>
              </div>
              <div class="news-card-ops">
                <template v-if="isAdmin && canManageNews(row)">
                  <el-button type="primary" link size="small" @click="handleEdit(row)">编辑</el-button>
                  <el-button v-if="row.status !== 1" type="success" link size="small" @click="handlePublish(row)">发布</el-button>
                  <el-button v-if="row.status === 1" type="warning" link size="small" @click="handleOffline(row)">下架</el-button>
                  <el-button type="danger" link size="small" @click="handleDelete(row)">删除</el-button>
                </template>
                <button type="button" class="news-read-link" @click="handleView(row)">
                  阅读全文 <el-icon aria-hidden="true"><ArrowRight /></el-icon>
                </button>
              </div>
            </footer>
          </article>
        </div>
        <el-empty v-else-if="!loading" :image-size="80" description="暂无符合条件的资讯">
          <el-button v-if="queryParams.title || queryParams.type || queryParams.status != null" @click="resetQuery">清除筛选</el-button>
        </el-empty>
      </div>

      <!-- 数据表格 -->
      <el-table v-else :data="tableData" v-loading="loading" class="management-table">
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="title" label="标题" min-width="200">
          <template #default="{ row }">
            <button class="news-table-title" type="button" @click="handleView(row)">{{ row.title }}</button>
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
        v-if="total > 0"
        class="catalog-pagination"
        v-model:current-page="queryParams.current"
        v-model:page-size="queryParams.size"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        :pager-count="5"
        layout="sizes, prev, pager, next, jumper"
        @size-change="loadData"
        @current-change="loadData"
      />
    </section>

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
        <NewsBody :content="currentNews.content" />
      </article>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, nextTick } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import NewsBody from './NewsBody.vue'
import { ArrowRight, Bell, Document, Grid, List, Microphone, Plus, Search, Top, View } from '@element-plus/icons-vue'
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
const newsTypeIcons: Record<string, typeof Document> = {
  ANNOUNCEMENT: Microphone,
  NEWS: Document,
  NOTICE: Bell
}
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

function resetQuery() {
  Object.assign(queryParams, { ...defaultQuery, current: 1 })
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
.news-directory {
  display: grid;
  gap: 12px;
  min-width: 0;
}

.news-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px 16px;
}

.news-search {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  flex: 1 1 440px;
  min-width: 0;
  gap: 10px;
}

.news-title-input { flex: 1 1 200px; min-width: 140px; max-width: 380px; }
.news-status-select { flex: 0 1 142px; min-width: 122px; }
.news-view-toggle { flex: none; }
.news-view-toggle :deep(.el-radio-button__inner) {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 36px;
  gap: 6px;
}

.news-card-stage {
  min-height: 80px;
}

.news-card {
  --news-category-ink: #8a5a14;
  --news-category-surface: #fbf1dd;
  position: relative;
  isolation: isolate;
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 18px 18px 16px 20px;
  overflow: hidden;
  overflow-wrap: anywhere;
  cursor: pointer;
  background: linear-gradient(180deg, #fff 0%, #fcfdfd 100%);
  transform: translateY(0);
  transition: border-color .18s ease, box-shadow .18s ease, transform .18s ease;
}

.news-card::before {
  position: absolute;
  z-index: 2;
  inset: 0 auto 0 0;
  width: 4px;
  content: '';
  background: var(--news-category-ink);
}

.news-card::after {
  position: absolute;
  right: 12px;
  bottom: 58px;
  z-index: 0;
  content: attr(data-mark);
  color: var(--news-category-ink);
  font-size: 96px;
  font-weight: 700;
  line-height: 1;
  opacity: .045;
  pointer-events: none;
  transform: rotate(-7deg);
}

.news-card > * { position: relative; z-index: 1; }
.news-card:hover, .news-card:focus-within { border-color: var(--news-category-ink); box-shadow: 0 10px 24px rgb(24 45 56 / 9%); transform: translateY(-2px); }

.news-card.is-pinned-feature:first-child { grid-column: 1 / -1; padding: 22px 24px 18px 26px; }
.news-card.is-pinned-feature:first-child .news-card-title { max-width: 860px; font-size: 22px; line-height: 1.45; }
.news-card.is-pinned-feature:first-child .news-card-excerpt { max-width: 820px; font-size: 14px; -webkit-line-clamp: 3; }
.news-card.is-pinned-feature:first-child::after { right: 24px; bottom: 44px; font-size: 132px; opacity: .055; }

.news-card--announcement { --news-category-ink: #8a5a14; --news-category-surface: #fbf1dd; }
.news-card--news { --news-category-ink: #255f84; --news-category-surface: #e8f1f8; }
.news-card--notice { --news-category-ink: #5b4a87; --news-category-surface: #f0edf8; }

.news-card-head, .news-card-tags, .news-card-meta, .news-card-ops {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 9px;
}

.news-card-head { justify-content: space-between; }
.news-card-meta, .news-card-date { color: var(--catalog-muted); font-size: 12px; }
.news-card-date { padding: 4px 8px; border: 1px solid #e7eceb; border-radius: 7px; background: #f4f6f5; white-space: nowrap; font-variant-numeric: tabular-nums; }
.news-card-ops .el-button + .el-button { margin-left: 0; }

.news-category, .news-pinned, .news-card-views {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.news-category {
  border-radius: 999px;
  padding: 4px 9px;
  color: var(--news-category-ink);
  background: var(--news-category-surface);
  font-size: 12px;
  font-weight: 600;
}
.news-pinned { display: inline-flex; align-items: center; gap: 4px; padding: 3px 8px; border: 1px solid #ead6ad; border-radius: 999px; color: #7c4d19; background: #f9eed6; font-size: 12px; font-weight: 600; }

.news-card-title {
  margin: 0;
  font-size: 17px;
  line-height: 1.5;
}

.news-card-title button, .news-table-title {
  display: inline;
  max-width: 100%;
  padding: 0;
  border: 0;
  background: none;
  color: var(--catalog-ink);
  font: inherit;
  font-weight: 600;
  text-align: left;
  cursor: pointer;
  overflow-wrap: anywhere;
}

.news-card-title button:hover, .news-table-title:hover {
  color: var(--news-category-ink, var(--catalog-accent));
  text-decoration: underline;
}

.news-card-excerpt {
  margin: 0;
  font-size: 13px;
  line-height: 1.75;
  color: var(--catalog-muted);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.news-read-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 9px;
  border: 0;
  border-radius: 7px;
  background: #edf3f6;
  color: #1e5678;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: background .18s ease;
}

.news-read-link:hover { background: #dfeef7; }
.news-read-link .el-icon { transition: transform .18s ease; }
.news-read-link:hover .el-icon { transform: translateX(3px); }

.news-detail {
  padding: 4px 4px 20px;
  overflow-wrap: anywhere;
}

.news-detail-tags {
  display: flex;
  gap: 6px;
  margin-bottom: 10px;
}

.news-detail-title {
  margin: 0 0 10px;
  font-size: 23px;
  line-height: 1.4;
  color: #1f2a30;
}

.news-meta {
  color: #546a73;
  font-size: 13px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  padding: 11px 0;
  margin: 0 0 16px;
  border-bottom: 1px solid var(--app-border);
}

@container (max-width: 470px) {
  .news-card, .news-card.is-pinned-feature:first-child { padding: 16px 14px 14px 18px; }
  .news-card-title, .news-card.is-pinned-feature:first-child .news-card-title { font-size: 17px; }
  .news-card.is-pinned-feature:first-child .news-card-excerpt { font-size: 13px; -webkit-line-clamp: 2; }
  .news-card.is-pinned-feature:first-child::after { right: 6px; bottom: 64px; font-size: 82px; }
}

@media (max-width: 540px) {
  .news-title-input { flex-basis: 100%; max-width: none; }
  .news-view-toggle { margin-left: auto; }
}
</style>
