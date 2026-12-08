<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <span>我的报名</span>
      </template>

      <div class="registration-filters">
        <el-select v-model="eventId" class="event-filter" aria-label="赛事" placeholder="全部赛事" clearable filterable>
          <el-option v-for="event in eventOptions" :key="event.id" :label="event.name" :value="event.id" />
        </el-select>
        <el-button :loading="loading" @click="loadData">刷新</el-button>
      </div>

      <div class="status-filters" role="group" aria-label="报名状态">
        <el-button v-for="option in statusOptions" :key="option.value"
          :type="status === option.value ? 'primary' : 'default'" :aria-pressed="status === option.value"
          @click="status = option.value">{{ option.label }} {{ statusCounts[option.value] }}</el-button>
      </div>

      <div class="registration-results" v-loading="loading">
        <el-empty v-if="!loading && (loadFailed || !total)" :description="emptyText" />
        <ul v-if="!loadFailed && total" class="registration-list" aria-label="报名记录">
          <li v-for="row in pageRecords" :key="row.id" class="registration-entry">
            <div class="registration-heading">
              <h3>{{ row.sportItemName || '运动项目' }}</h3>
              <el-tag :type="getStatusType(row.status)">{{ row.statusName }}</el-tag>
            </div>
            <p class="registration-event">{{ row.eventName || '—' }}</p>
            <p class="registration-participant">
              {{ row.teamName ? row.teamName + ' · ' + row.teamSize + ' 人 · ' + teamRole(row) : '个人报名' }}
            </p>
            <div class="registration-footer">
              <span class="registration-time">报名时间 {{ row.createTime?.slice(0, 16) || '—' }}</span>
              <div class="registration-actions">
                <el-button type="primary" link @click="details = row">报名详情</el-button>
                <el-button v-if="[2, 3, 4].includes(row.eventStatus)" type="primary" link
                  @click="handleViewEvent(row)">查看赛事</el-button>
                <el-button
                  v-if="row.status === 'PENDING' && [2, 3].includes(row.eventStatus) && row.userId === userStore.userInfo?.userId"
                  type="danger" link @click="handleCancel(row)">取消报名</el-button>
              </div>
            </div>
          </li>
        </ul>
      </div>

      <!-- 分页 -->
      <el-pagination
        v-if="!loadFailed && total > 0"
        class="mt-20 registration-pagination"
        v-model:current-page="queryParams.current"
        v-model:page-size="queryParams.size"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        :pager-count="5"
        layout="total, sizes, prev, pager, next"
      />
    </el-card>

    <el-dialog :model-value="!!details" title="报名详情" width="min(560px, 92vw)" @close="details = null">
      <el-descriptions v-if="details" :column="1" border>
        <el-descriptions-item label="赛事">{{ details.eventName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="项目">{{ details.sportItemName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="参赛形式">
          {{ details.teamName ? '团队 · ' + teamRole(details) : '个人' }}
        </el-descriptions-item>
        <template v-if="details.teamName">
          <el-descriptions-item label="队伍">{{ details.teamName }} · {{ details.teamSize }} 人</el-descriptions-item>
          <el-descriptions-item label="队员名单">{{ details.memberNames?.join('、') || '—' }}</el-descriptions-item>
        </template>
        <el-descriptions-item label="状态">{{ details.statusName }}</el-descriptions-item>
        <el-descriptions-item label="报名时间">{{ details.createTime || '—' }}</el-descriptions-item>
        <el-descriptions-item label="审核时间">{{ details.auditTime || '—' }}</el-descriptions-item>
        <el-descriptions-item label="审核意见">{{ details.auditRemark || '—' }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { onBeforeRouteLeave, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { get, post } from '@/utils/request'
import { useStudentShortcuts } from '@/router/studentShortcuts'

const router = useRouter()
const userStore = useUserStore()
const { shortcut, remember, restore } = useStudentShortcuts()

const loading = ref(false)
interface Registration {
  id: number
  eventId: number
  eventName: string
  eventStatus: number
  sportItemName: string
  userId: number
  teamName?: string
  teamSize: number
  memberNames: string[]
  status: string
  statusName: string
  createTime: string
  auditTime?: string
  auditRemark?: string
}

const records = ref<Registration[]>([])
const details = ref<Registration | null>(null)
const loadFailed = ref(false)
const statusOptions = [
  { value: '', label: '全部' },
  { value: 'PENDING', label: '待审核' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已拒绝' },
  { value: 'CANCELLED', label: '已取消' }
] as const
type RegistrationStatus = typeof statusOptions[number]['value']
const saved = restore<{ eventId: number | null; status: RegistrationStatus; current: number; size: number }>('registrationView')
const eventId = ref<number | undefined>(saved?.eventId ?? undefined)
const status = ref<RegistrationStatus>(saved?.status ?? '')
const queryParams = reactive({ current: saved?.current ?? 1, size: saved?.size ?? 10 })
const eventOptions = computed(() => Array.from(
  new Map(records.value.map(row => [row.eventId, row.eventName || '赛事 #' + row.eventId])),
  ([id, name]) => ({ id, name })
))
const eventRecords = computed(() => eventId.value
  ? records.value.filter(row => row.eventId === eventId.value)
  : records.value)
const statusCounts = computed(() => {
  const counts: Record<string, number> = { PENDING: 0, APPROVED: 0, REJECTED: 0, CANCELLED: 0 }
  for (const row of eventRecords.value) counts[row.status] = (counts[row.status] || 0) + 1
  counts[''] = eventRecords.value.length
  return counts
})
const filtered = computed(() => status.value
  ? eventRecords.value.filter(row => row.status === status.value)
  : eventRecords.value)
const total = computed(() => filtered.value.length)
const emptyText = computed(() => {
  if (loadFailed.value) return '报名记录加载失败，请刷新重试'
  return eventId.value || status.value ? '没有符合条件的报名记录' : '暂无报名记录'
})
const pageRecords = computed(() => {
  const offset = (queryParams.current - 1) * queryParams.size
  return filtered.value.slice(offset, offset + queryParams.size)
})

watch([eventId, status, () => queryParams.size], () => {
  queryParams.current = 1
})

onMounted(() => {
  loadData()
})

async function loadData() {
  if (loading.value) return
  loading.value = true
  try {
    const res = await get<Registration[]>('/registrations/my')
    records.value = res.data || []
    loadFailed.value = false
    queryParams.current = Math.min(queryParams.current, Math.max(1, Math.ceil(total.value / queryParams.size)))
  } catch {
    records.value = []
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}

function teamRole(row: Registration) {
  return row.userId === userStore.userInfo?.userId ? '我是队长' : '我是队员'
}

function getStatusType(status: string) {
  const map = {
    PENDING: 'warning',
    APPROVED: 'success',
    REJECTED: 'danger',
    CANCELLED: 'info'
  } as const
  return map[status as keyof typeof map] || 'info'
}

onBeforeRouteLeave(() => {
  remember('registrationView', {
    eventId: eventId.value ?? null,
    status: status.value,
    current: queryParams.current,
    size: queryParams.size
  })
})

function handleViewEvent(row: Registration) {
  void router.push(shortcut({ name: 'EventDetail', params: { id: row.eventId } }))
}

async function handleCancel(row: Registration) {
  try {
    await ElMessageBox.confirm('确定要取消该报名吗？', '提示', { type: 'warning' })
    await post('/registrations/' + row.id + '/cancel')
    ElMessage.success('取消成功')
    await loadData()
  } catch {
    // 请求错误已提示，取消确认时无需额外提示
  }
}
</script>

<style scoped>
.registration-filters,
.status-filters,
.registration-heading,
.registration-footer,
.registration-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
}

.registration-filters,
.status-filters {
  margin-bottom: 14px;
}

.status-filters .el-button + .el-button,
.registration-actions .el-button + .el-button {
  margin-left: 0;
}

.event-filter {
  width: min(300px, 100%);
}

.registration-results {
  min-height: 100px;
}

.registration-list {
  display: grid;
  gap: 10px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.registration-entry {
  min-width: 0;
  padding: 14px 16px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 6px;
  overflow-wrap: anywhere;
}

.registration-heading,
.registration-footer {
  justify-content: space-between;
}

.registration-heading h3 {
  flex: 1 1 160px;
  min-width: 0;
  margin: 0;
  font-size: 16px;
}

.registration-event,
.registration-participant {
  margin: 6px 0 0;
  font-size: 14px;
}

.registration-event,
.registration-time {
  color: var(--el-text-color-secondary);
}

.registration-footer {
  margin-top: 10px;
  font-size: 13px;
}

.registration-pagination {
  flex-wrap: wrap;
  row-gap: 8px;
}
</style>
