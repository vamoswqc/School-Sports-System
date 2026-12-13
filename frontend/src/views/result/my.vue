<template>
  <section aria-label="我的成绩">
      <!-- 搜索表单 -->
      <el-form :inline="true" class="search-form" @submit.prevent="search">
        <el-form-item label="赛事">
          <el-select v-model="filters.eventId" class="event-filter" placeholder="全部赛事" clearable filterable
            @change="filters.sportItemId = undefined">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="项目">
          <el-select v-model="filters.sportItemId" class="project-filter" placeholder="全部项目" clearable filterable>
            <el-option v-for="item in projectOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- 成绩统计卡片 -->
      <el-row :gutter="20" class="mb-20">
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card">
            <div class="stat-value">{{ statistics.totalEvents }}</div>
            <div class="stat-label">参赛次数</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card gold">
            <div class="stat-value">{{ statistics.goldMedals }}</div>
            <div class="stat-label">🥇 金牌</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card silver">
            <div class="stat-value">{{ statistics.silverMedals }}</div>
            <div class="stat-label">🥈 银牌</div>
          </el-card>
        </el-col>
        <el-col :span="6">
          <el-card shadow="hover" class="stat-card bronze">
            <div class="stat-value">{{ statistics.bronzeMedals }}</div>
            <div class="stat-label">🥉 铜牌</div>
          </el-card>
        </el-col>
      </el-row>

      <!-- 数据表格 -->
      <el-table :data="tableData" v-loading="loading" :empty-text="emptyText" border stripe>
        <el-table-column prop="eventName" label="赛事名称" min-width="150" />
        <el-table-column prop="sportItemName" label="运动项目" width="120" />
        <el-table-column label="成绩" width="130">
          <template #default="{ row }">
            <el-tag v-if="row.unpublished" type="info" effect="plain">成绩未发布</el-tag>
            <span v-else>{{ scoreLabel(row) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="ranking" label="名次" width="100">
          <template #default="{ row }">
            <span v-if="row.unpublished">—</span>
            <el-tag v-else-if="row.ranking === 1" type="warning" effect="dark">🥇 第1名</el-tag>
            <el-tag v-else-if="row.ranking === 2" effect="dark">🥈 第2名</el-tag>
            <el-tag v-else-if="row.ranking === 3" type="danger" effect="dark">🥉 第3名</el-tag>
            <span v-else>{{ row.ranking == null ? '—' : '第' + row.ranking + '名' }}</span>
          </template>
        </el-table-column>
        <el-table-column v-if="tableData.some(row => row.teamName)" prop="teamName" label="队伍" min-width="140" />
        <el-table-column prop="createTime" label="记录时间" width="160" />
        <el-table-column label="操作" min-width="185">
          <template #default="{ row }">
            <template v-if="row.unpublished">
              <el-button type="primary" link @click="handleViewEvent(row)">查看赛事</el-button>
            </template>
            <template v-else>
              <el-button type="primary" link @click="details = row">查看成绩</el-button>
              <el-button type="primary" link @click="viewLeaderboard(row)">查看项目榜单</el-button>
            </template>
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
      />
    <el-dialog :model-value="!!details" title="成绩详情" width="560px" @close="details = null">
      <el-descriptions v-if="details" :column="2" border>
        <el-descriptions-item label="赛事">{{ details.eventName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="项目">{{ details.sportItemName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="成绩">{{ scoreLabel(details) }}</el-descriptions-item>
        <el-descriptions-item label="名次">{{ details.ranking ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="积分">{{ details.points ?? '—' }}</el-descriptions-item>
        <el-descriptions-item label="记录时间">{{ details.createTime || '—' }}</el-descriptions-item>
        <el-descriptions-item v-if="details.teamName" label="队伍" :span="2">{{ details.teamName }} · {{ details.memberNames?.join('、') }}</el-descriptions-item>
        <el-descriptions-item v-if="details.scoreText" label="成绩说明" :span="2">{{ details.scoreText }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ details.remark || '—' }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button v-if="details" type="primary" @click="handleViewEvent(details)">查看赛事</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRouter } from 'vue-router'
import { get } from '@/utils/request'
import { useStudentShortcuts } from '@/router/studentShortcuts'

const router = useRouter()
const { shortcut, remember, restore } = useStudentShortcuts()
const statusNames: Record<string, string> = { NORMAL: '正常', DNS: '未出赛', DNF: '未完成', DSQ: '取消资格' }

interface PersonalResult {
  id: number
  eventId: number
  eventName: string
  sportItemId: number
  sportItemName: string
  resultStatus: string
  score: number | null
  unit?: string
  ranking: number | null
  points?: number
  createTime?: string
  teamName?: string
  memberNames?: string[]
  scoreText?: string
  remark?: string
  unpublished?: boolean
}

const loading = ref(false)
const records = ref<PersonalResult[]>([])
const details = ref<PersonalResult | null>(null)
const failed = ref(false)
type ResultFilters = { eventId?: number; sportItemId?: number }
const saved = restore<{ filters: ResultFilters; appliedFilters: ResultFilters; current: number; size: number; detailsId: number | null }>('personalResultView')
let detailsToRestore = saved?.detailsId
const filters = reactive<ResultFilters>({ ...saved?.filters })
const appliedFilters = ref<ResultFilters>({ ...saved?.appliedFilters })
const eventOptions = computed(() => Array.from(
  new Map(records.value.map(row => [row.eventId, row.eventName])),
  ([id, name]) => ({ id, name })
))
const projectOptions = computed(() => Array.from(
  new Map(records.value.filter(row => !filters.eventId || row.eventId === filters.eventId)
    .map(row => [row.sportItemId, row.sportItemName])),
  ([id, name]) => ({ id, name })
))

const queryParams = reactive({
  current: saved?.current ?? 1,
  size: saved?.size ?? 10
})
const filtered = computed(() => records.value.filter(row =>
  (!appliedFilters.value.eventId || row.eventId === appliedFilters.value.eventId) &&
  (!appliedFilters.value.sportItemId || row.sportItemId === appliedFilters.value.sportItemId)
))
const total = computed(() => filtered.value.length)
const emptyText = computed(() => {
  if (failed.value) return '成绩加载失败，请重新查询'
  return appliedFilters.value.eventId || appliedFilters.value.sportItemId ? '没有匹配的成绩' : '暂无参赛成绩记录'
})
const tableData = computed(() => {
  const offset = (queryParams.current - 1) * queryParams.size
  return filtered.value.slice(offset, offset + queryParams.size)
})

const statistics = reactive({
  totalEvents: 0,
  goldMedals: 0,
  silverMedals: 0,
  bronzeMedals: 0
})

onMounted(() => {
  void loadData()
  void loadStatistics()
})

async function loadData() {
  if (loading.value) return
  loading.value = true
  try {
    const [resultRes, regRes] = await Promise.allSettled([
      get<PersonalResult[]>('/results/my'),
      get<any[]>('/registrations/my')
    ])
    if (resultRes.status !== 'fulfilled') {
      failed.value = true
      records.value = []
      return
    }
    const publishedList = resultRes.value.data || []
    const publishedKeys = new Set(publishedList.map(r => `${r.eventId}:${r.sportItemId}`))
    const unpublishedPlaceholders: PersonalResult[] = []
    if (regRes.status === 'fulfilled') {
      for (const reg of (regRes.value.data || [])) {
        if (reg.status === 'APPROVED' && [3, 4].includes(reg.eventStatus)
          && !publishedKeys.has(`${reg.eventId}:${reg.sportItemId}`)) {
          unpublishedPlaceholders.push({
            id: -Number(reg.id),
            eventId: reg.eventId,
            eventName: reg.eventName,
            sportItemId: reg.sportItemId,
            sportItemName: reg.sportItemName,
            resultStatus: 'NORMAL',
            score: null,
            ranking: null,
            teamName: reg.teamName,
            createTime: undefined,
            unpublished: true
          })
        }
      }
    }
    records.value = [...publishedList, ...unpublishedPlaceholders]
    if (detailsToRestore != null) {
      const found = records.value.find(row => row.id === detailsToRestore)
      details.value = found && !found.unpublished ? found : null
      detailsToRestore = null
    }
    failed.value = false
    queryParams.current = Math.min(queryParams.current, Math.max(1, Math.ceil(total.value / queryParams.size)))
  } catch {
    failed.value = true
    records.value = []
  } finally {
    loading.value = false
  }
}

async function loadStatistics() {
  try {
    const res = await get('/results/my/statistics')
    Object.assign(statistics, res.data)
  } catch {
    // 错误由全局请求提示处理
  }
}

function search() {
  appliedFilters.value = { ...filters }
  queryParams.current = 1
  loadData()
}

function resetQuery() {
  filters.eventId = undefined
  filters.sportItemId = undefined
  search()
}

function scoreLabel(row: PersonalResult) {
  if (row.resultStatus && row.resultStatus !== 'NORMAL') return statusNames[row.resultStatus] || '—'
  return row.score == null ? '—' : [row.score, row.unit].filter(value => value != null && value !== '').join(' ')
}

function viewLeaderboard(row: PersonalResult) {
  void router.push(shortcut({ name: 'StudentResults', query: { tab: 'published', eventId: row.eventId, sportItemId: row.sportItemId } }))
}

function handleViewEvent(row: PersonalResult) {
  void router.push(shortcut({ name: 'EventDetail', params: { id: row.eventId } }))
}

onBeforeRouteLeave(rememberResultView)
onBeforeRouteUpdate(rememberResultView)

function rememberResultView() {
  remember('personalResultView', {
    filters: { ...filters },
    appliedFilters: { ...appliedFilters.value },
    current: queryParams.current,
    size: queryParams.size,
    detailsId: details.value?.id ?? null
  })
}
</script>

<style scoped>
.event-filter {
  width: min(250px, 45vw);
}

.project-filter {
  width: min(200px, 45vw);
}

.stat-card {
  text-align: center;
  padding: 20px;
}

.stat-value {
  font-size: 32px;
  font-weight: bold;
  color: #409eff;
}

.stat-label {
  font-size: 14px;
  color: #909399;
  margin-top: 8px;
}

.stat-card.gold .stat-value {
  color: #e6a23c;
}

.stat-card.silver .stat-value {
  color: #909399;
}

.stat-card.bronze .stat-value {
  color: #cd7f32;
}
</style>
