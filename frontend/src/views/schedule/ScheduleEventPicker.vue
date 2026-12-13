<template>
  <el-card shadow="never" class="management-panel event-picker">
    <template #header>
      <div class="management-heading">
        <div class="management-title">
          <span class="management-title-icon"><el-icon :size="21"><Calendar /></el-icon></span>
          <div>
            <h1>{{ userStore.isEventOrganizer ? '赛程安排' : '赛程查看' }}</h1>
          </div>
        </div>
      </div>
    </template>

    <el-form class="management-filters picker-filters" label-position="top" @submit.prevent="applyFilters">
      <el-form-item label="赛事名称">
        <el-input v-model="keyword" placeholder="输入赛事名称" maxlength="100" clearable />
      </el-form-item>
      <el-form-item label="赛事阶段">
        <el-select v-model="status" placeholder="全部阶段" clearable>
          <el-option v-for="entry in statuses" :key="entry.value" :label="entry.label" :value="entry.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <div class="management-actions">
          <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>
      </el-form-item>
    </el-form>

    <div class="management-results-bar">
      <h2>选择赛事</h2>
      <span v-if="!failed" class="management-meta" aria-live="polite">{{ loading ? '加载中' : '共 ' + total + ' 场赛事' }}</span>
    </div>
    <div v-loading="loading" class="picker-results">
      <div v-if="events.length" class="picker-grid">
        <article v-for="event in events" :key="event.id" class="picker-event">
          <header class="picker-event-header">
            <h3>
              <RouterLink class="management-row-title" :to="planningLink(event.id)">{{ event.name }}</RouterLink>
            </h3>
            <div class="picker-event-tags">
              <el-tag v-if="hasOwnProject(event.id)" size="small" type="primary" effect="plain" round>含我负责项目</el-tag>
              <el-tag class="management-status" :type="managementStatusType(event.status)" round disable-transitions>
                {{ registrationStatus(event) ?? event.statusName }}
              </el-tag>
            </div>
          </header>
          <div class="management-meta">{{ event.typeName }} · {{ event.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}</div>
          <div class="picker-event-facts">
            <div><el-icon><Calendar /></el-icon><span>{{ eventDateText(event) }}</span></div>
            <div><el-icon><Location /></el-icon><span>{{ event.location || '场地待定' }}</span></div>
          </div>
          <footer class="picker-event-footer">
            <RouterLink class="picker-entry" :to="planningLink(event.id)">
              {{ userStore.isEventOrganizer && (event.status === 2 || event.status === 3) ? '进入编排' : '查看项目与赛程' }}
              <el-icon><ArrowRight /></el-icon>
            </RouterLink>
          </footer>
        </article>
      </div>
      <el-empty v-else-if="!loading" :image-size="78" :description="failed ? '赛事加载失败' : '暂无符合条件的赛事'">
        <el-button v-if="failed" @click="loadEvents">重试</el-button>
        <el-button v-else-if="query.name || query.status" @click="resetFilters">清除筛选</el-button>
      </el-empty>
    </div>
    <el-pagination v-if="total > pageSize" class="mt-20 management-pagination" layout="prev, pager, next"
      :current-page="query.current" :page-size="pageSize" :total="total" @current-change="changePage" />
  </el-card>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, Calendar, Location } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { get } from '@/utils/request'
import { managementStatusType, registrationStatus } from '../event/registrationStatus'
import { eventDateText, type PlanningEvent } from './planningEvent'

const userStore = useUserStore()
function hasOwnProject(eventId: number) {
  return userStore.isProjectResponsible && userStore.assignedProjects.some(p => p.eventId === eventId)
}
const route = useRoute()
const router = useRouter()
const pageSize = 9
const statuses = [
  { value: 1, label: '草稿' },
  { value: 2, label: '报名阶段' },
  { value: 3, label: '进行中' },
  { value: 4, label: '已结束' },
  { value: 5, label: '已取消' }
]
const keyword = ref('')
const status = ref<number>()
const events = ref<PlanningEvent[]>([])
const total = ref(0)
const loading = ref(false)
const failed = ref(false)
let revision = 0

const query = computed(() => {
  const name = typeof route.query.name === 'string' ? route.query.name : ''
  const status = statuses.find(entry => String(entry.value) === route.query.status)?.value
  const page = Number(route.query.eventPage)
  const current = Number.isSafeInteger(page) && page > 0 ? page : 1
  return { name, status, current }
})

watch(query, state => {
  const eventId = Number(route.query.eventId)
  if (route.name !== 'Schedules' || (Number.isSafeInteger(eventId) && eventId > 0)) return
  keyword.value = state.name
  status.value = state.status
  void loadEvents()
}, { immediate: true })

async function loadEvents() {
  const request = ++revision
  const { name, status, current } = query.value
  loading.value = true
  failed.value = false
  try {
    const { data } = await get<{ records: PlanningEvent[]; total: number }>('/events', { name, status, current, size: pageSize })
    if (request !== revision) return
    const lastPage = Math.max(1, Math.ceil(data.total / pageSize))
    if (current > lastPage) {
      changePage(lastPage)
      return
    }
    events.value = data.records
    total.value = data.total
  } catch {
    if (request !== revision) return
    events.value = []
    total.value = 0
    failed.value = true
  } finally {
    if (request === revision) loading.value = false
  }
}

function navigate(name: string, status: number | undefined, page = 1) {
  const to = { name: 'Schedules', query: { name: name || undefined, status, eventPage: page > 1 ? page : undefined } }
  if (router.resolve(to).fullPath === route.fullPath) void loadEvents()
  else void router.replace(to)
}

function applyFilters() {
  navigate(keyword.value.trim(), status.value || undefined)
}

function resetFilters() {
  keyword.value = ''
  status.value = undefined
  navigate('', undefined)
}

function changePage(page: number) {
  navigate(query.value.name, query.value.status, page)
}

function planningLink(eventId: number) {
  return { name: 'Schedules', query: { eventId } }
}
</script>

<style scoped>
.picker-filters.management-filters {
  grid-template-columns: minmax(160px, 290px) minmax(140px, 1fr) auto;
}

.management-results-bar h2 {
  margin: 0;
  font-size: 16px;
}

.picker-results {
  min-height: 120px;
}

.picker-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 275px), 1fr));
  gap: 12px;
}

.picker-event {
  display: flex;
  flex-direction: column;
  gap: 5px;
  min-width: 0;
  padding: 14px;
  border: 1px solid var(--management-border);
  border-radius: 10px;
  background: #fff;
}

.picker-event:hover,
.picker-event:focus-within {
  border-color: #a3c4ee;
}

.picker-event-header {
  display: flex;
  align-items: start;
  justify-content: space-between;
  gap: 8px;
}

.picker-event-tags {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.picker-event-header h3 {
  margin: 0;
  font-size: 15px;
}

.picker-event-facts {
  display: grid;
  gap: 5px;
  margin: 8px 0;
  color: var(--management-muted);
  font-size: 13px;
}

.picker-event-facts > div,
.picker-entry {
  display: flex;
  align-items: center;
  gap: 6px;
  overflow-wrap: anywhere;
}

.picker-event-facts .el-icon {
  flex: none;
}

.picker-event-footer {
  margin-top: auto;
  padding-top: 8px;
  border-top: 1px solid var(--management-border);
}

.picker-entry {
  width: fit-content;
  color: var(--management-accent);
  font-size: 14px;
  text-decoration: none;
}

.picker-entry:hover,
.picker-entry:focus-visible {
  text-decoration: underline;
}

@media (max-width: 740px) {
  .picker-filters.management-filters {
    grid-template-columns: repeat(auto-fit, minmax(min(100%, 140px), 1fr));
  }
}
</style>
