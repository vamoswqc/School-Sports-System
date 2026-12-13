<template>
  <div class="match-planning">
    <div v-if="!roundNo" class="management-results-bar">
      <div class="management-actions" role="group" aria-label="对阵编排进度">
        <el-button v-for="entry in filters" :key="entry.label" size="small"
          :type="state === entry.value ? 'primary' : 'default'" :plain="state === entry.value"
          :aria-pressed="state === entry.value" @click="changeFilter(entry.value)">{{ entry.label }}</el-button>
      </div>
      <span v-if="!failed" class="management-meta">共 {{ total }} 项</span>
    </div>
    <div v-loading="loading">
      <div v-if="rows.length" class="planning-card-grid">
        <article v-for="row in rows" :key="`${row.sportItemId}-${row.roundNo}`" class="planning-card">
          <header class="planning-card-header">
            <div>
              <strong class="management-row-title">{{ row.sportItemName }}</strong>
              <div v-if="!hideEventName" class="management-meta">{{ row.eventName }}</div>
            </div>
            <el-tag :type="row.state === 'PUBLISHED' ? 'success' : row.state === 'READY' ? 'primary' : 'warning'" round>
              {{ stateNames[row.state as RoundState] }}
            </el-tag>
          </header>
          <div class="planning-card-facts">
            <div>
              <span>轮次场次</span>
              <strong>{{ row.slots ? `第 ${row.roundNo} 轮 · ${row.matchCount} 组对阵（已编 ${row.pairedSlots}/${row.slots}）` : '尚无场次' }}</strong>
            </div>
            <div>
              <span>编排条件</span>
              <span>{{ planningNote(row) }}</span>
            </div>
          </div>
          <footer class="planning-card-footer">
            <RouterLink v-if="row.canManage && row.state === 'NO_SCHEDULE'" class="planning-link"
              :to="{ name: 'EventDetail', params: { id: row.eventId }, query: { tab: 'schedules', sportItemId: row.sportItemId } }">
              去排赛程
            </RouterLink>
            <span v-else-if="row.state === 'NO_SCHEDULE'" class="management-meta">待赛事组织者排程</span>
            <el-button v-else-if="!roundNo" type="primary" link @click="$emit('openRound', row)">
              {{ row.canManage && row.state === 'NEEDS_MATCHES' ? '编排对阵' : '查看对阵' }}
            </el-button>
            <MatchRosterImporter v-if="row.canManage && row.state === 'NEEDS_MATCHES' && !row.matchCount && !row.started"
              :event-id="row.eventId" :sport-item-id="row.sportItemId" :round-no="row.roundNo" @imported="importCompleted" />
            <el-button v-if="row.canManage && row.state === 'READY'" type="primary" link :loading="saving"
              @click="changePublication(row, true)">发布本轮</el-button>
            <el-button v-if="row.canManage && row.state === 'PUBLISHED' && !row.started" link :loading="saving"
              @click="changePublication(row, false)">撤回本轮</el-button>
          </footer>
        </article>
      </div>
      <el-empty v-else-if="!loading" :image-size="70" :description="failed ? '对阵编排进度加载失败' : '暂无符合条件的对阵项目'">
        <el-button v-if="failed" @click="load">重试</el-button>
      </el-empty>
    </div>
    <el-pagination v-if="total > pageSize" class="mt-20" layout="prev, pager, next"
      :current-page="page" :page-size="pageSize" :total="total" @current-change="changePage" />
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import MatchRosterImporter from './MatchRosterImporter.vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { get, put } from '@/utils/request'


type RoundState = 'NO_SCHEDULE' | 'NEEDS_MATCHES' | 'READY' | 'PUBLISHED'
type RoundRow = {
  eventId: number
  eventName: string
  sportItemId: number
  sportItemName: string
  roundNo: number
  state: RoundState
  slots: number
  pairedSlots: number
  matchCount: number
  canManage: boolean
  started: boolean
  registrationClosed: boolean
  pending: number
  approved: number
}
const props = defineProps<{
  eventId?: number | null
  sportItemId?: number | null
  roundNo?: number | null
  hideEventName?: boolean
  revision: number
}>()
const emit = defineEmits<{ openRound: [row: RoundRow]; changed: [] }>()

const stateNames: Record<RoundState, string> = {
  NO_SCHEDULE: '待排赛程', NEEDS_MATCHES: '待编对阵', READY: '待发布', PUBLISHED: '已发布'
}
const filters = [
  { label: '全部', value: undefined },
  ...Object.entries(stateNames).map(([value, label]) => ({ label, value: value as RoundState }))
]
const rows = ref<RoundRow[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const state = ref<RoundState>()
const loading = ref(false)
const failed = ref(false)
const saving = ref(false)
let requestId = 0

watch(() => [props.eventId, props.sportItemId, props.roundNo, props.revision], () => {
  page.value = 1
  void load()
}, { immediate: true })

async function load() {
  const request = ++requestId
  loading.value = true
  failed.value = false
  try {
    const { data } = await get<{ records: RoundRow[]; total: number }>('/matches/planning', {
      eventId: props.eventId, sportItemId: props.sportItemId, roundNo: props.roundNo,
      current: page.value, size: pageSize, state: state.value
    })
    if (request !== requestId) return
    total.value = data.total
    const lastPage = Math.max(1, Math.ceil(total.value / pageSize))
    if (page.value > lastPage) {
      changePage(lastPage)
      return
    }
    rows.value = data.records
  } catch {
    if (request === requestId) {
      rows.value = []
      total.value = 0
      failed.value = true
    }
  } finally {
    if (request === requestId) loading.value = false
  }
}

function changeFilter(value?: RoundState) {
  state.value = value
  changePage(1)
}

async function importCompleted() {
  await load()
  emit('changed')
}

function changePage(value: number) {
  page.value = value
  void load()
}

function planningNote(row: RoundRow) {
  if (row.state === 'PUBLISHED') return '对阵已发布，可查看'
  if (row.roundNo > 1) return '使用上一轮的晋级名单'
  if (!row.registrationClosed) return '报名尚未截止'
  if (row.pending) return '还有 ' + row.pending + ' 条报名待审核'
  return '已通过 ' + row.approved + ' 条报名'
}

async function changePublication(row: RoundRow, published: boolean) {
  if (saving.value) return
  const action = published ? '发布' : '撤回'
  const confirmed = await ElMessageBox.confirm(
    action + row.sportItemName + '第 ' + row.roundNo + ' 轮的全部对阵？',
    action + '本轮对阵', { type: 'warning' }
  ).then(() => true, () => false)
  if (!confirmed) return
  saving.value = true
  try {
    await put('/matches/publication', null, { params: {
      eventId: row.eventId, sportItemId: row.sportItemId, roundNo: row.roundNo, published
    } })
    ElMessage.success('已' + action + '本轮对阵')
    await load()
  } catch {
    // 接口错误由全局处理。
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.match-planning {
  margin: 14px 0;
}

.planning-link {
  color: var(--management-accent);
  text-decoration: none;
  font-size: 13px;
  font-weight: 500;
}

.planning-link:hover {
  text-decoration: underline;
}

.planning-card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 310px), 1fr));
  gap: 12px;
}

.planning-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 15px 17px;
  border: 1px solid var(--management-border, #e1ebea);
  border-radius: 12px;
  background: #fff;
}

.planning-card-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 10px;
}

.planning-card-facts {
  display: grid;
  gap: 6px;
  font-size: 13px;
}

.planning-card-facts > div {
  display: grid;
  grid-template-columns: 64px 1fr;
  gap: 8px;
  color: var(--management-ink, #243b48);
}

.planning-card-facts > div > span:first-child {
  color: var(--management-muted, #6c8088);
}

.planning-card-footer {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-top: auto;
  padding-top: 8px;
  border-top: 1px solid var(--management-border, #e1ebea);
}
</style>
