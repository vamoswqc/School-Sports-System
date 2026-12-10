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
    <el-table :data="rows" v-loading="loading" class="management-table">
      <el-table-column label="赛事与项目" min-width="192">
        <template #default="{ row }">
          <strong class="management-row-title">{{ row.sportItemName }}</strong>
          <div class="management-meta">{{ row.eventName }}</div>
        </template>
      </el-table-column>
      <el-table-column label="编排进度" width="122">
        <template #default="{ row }">
          <el-tag :type="row.state === 'PUBLISHED' ? 'success' : row.state === 'READY' ? 'primary' : 'warning'" round>
            {{ stateNames[row.state as RoundState] }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="轮次与场次" min-width="166">
        <template #default="{ row }">
          <span v-if="row.slots">第 {{ row.roundNo }} 轮 · {{ row.matchCount }} 组对阵</span>
          <span v-else>尚无场次</span>
          <div v-if="row.slots" class="management-meta">已编场次 {{ row.pairedSlots }} / {{ row.slots }}</div>
        </template>
      </el-table-column>
      <el-table-column label="编排条件" min-width="142">
        <template #default="{ row }">{{ planningNote(row) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="186">
        <template #default="{ row }">
          <div class="management-actions">
            <RouterLink v-if="userStore.isCoach && row.state === 'NO_SCHEDULE'" class="planning-link"
              :to="{ name: 'Schedules', query: { eventId: row.eventId, sportItemId: row.sportItemId } }">去排赛程</RouterLink>
            <span v-else-if="row.state === 'NO_SCHEDULE'" class="management-meta">待项目裁判排程</span>
            <el-button v-else-if="!roundNo" type="primary" link @click="$emit('openRound', row)">
              {{ userStore.isCoach && row.state === 'NEEDS_MATCHES' ? '编排对阵' : '查看对阵' }}
            </el-button>
            <el-button v-if="userStore.isCoach && row.state === 'READY'" type="primary" link :loading="saving"
              @click="changePublication(row, true)">发布本轮</el-button>
            <el-button v-if="userStore.isCoach && row.state === 'PUBLISHED' && !row.started" link :loading="saving"
              @click="changePublication(row, false)">撤回本轮</el-button>
          </div>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="70" :description="failed ? '对阵编排进度加载失败' : '暂无符合条件的对阵项目'">
          <el-button v-if="failed" @click="load">重试</el-button>
        </el-empty>
      </template>
    </el-table>
    <el-pagination v-if="total > pageSize" class="mt-20" layout="prev, pager, next"
      :current-page="page" :page-size="pageSize" :total="total" @current-change="changePage" />
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { get, put } from '@/utils/request'

const userStore = useUserStore()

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
  started: boolean
  registrationClosed: boolean
  pending: number
  approved: number
}
const props = defineProps<{
  eventId?: number | null
  sportItemId?: number | null
  roundNo?: number | null
  revision: number
}>()
defineEmits<{ openRound: [row: RoundRow] }>()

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

function changePage(value: number) {
  page.value = value
  void load()
}

function planningNote(row: RoundRow) {
  if (row.state === 'PUBLISHED') return '教练和学生可查看'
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
}
</style>
