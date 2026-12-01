<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>
        <span>我的报名</span>
      </template>

      <!-- 搜索表单 -->
      <el-form :inline="true" class="search-form" @submit.prevent="search">
        <el-form-item label="赛事">
          <el-select v-model="filters.eventId" class="event-filter" placeholder="全部赛事" clearable filterable>
            <el-option v-for="event in eventOptions" :key="event.id" :label="event.name" :value="event.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="filters.status" class="status-filter" placeholder="全部状态" clearable>
            <el-option label="待审核" value="PENDING" />
            <el-option label="已通过" value="APPROVED" />
            <el-option label="已拒绝" value="REJECTED" />
            <el-option label="已取消" value="CANCELLED" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
          <el-button :disabled="loading" @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- 数据表格 -->
      <el-table :data="tableData" v-loading="loading" :empty-text="emptyText" border stripe>
        <el-table-column prop="eventName" label="赛事名称" min-width="150" />
        <el-table-column prop="sportItemName" label="运动项目" width="140" />
        <el-table-column label="个人 / 团队" min-width="180">
          <template #default="{ row }">
            <span>{{ row.teamName ? row.teamName + ' · ' + row.teamSize + '人' : '个人' }}</span>
            <div v-if="row.teamName" style="font-size: 12px">{{ row.memberNames?.join('、') }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="statusName" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)">{{ row.statusName }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="报名时间" width="160" />
        <el-table-column label="操作" min-width="170">
          <template #default="{ row }">
            <el-button type="primary" link @click="details = row">报名详情</el-button>
            <el-button v-if="[2, 3, 4].includes(row.eventStatus)" type="primary" link @click="handleViewEvent(row)">查看赛事</el-button>
            <el-button 
              v-if="row.status === 'PENDING' && [2, 3].includes(row.eventStatus) && row.userId === userStore.userInfo?.userId"
              type="danger" 
              link 
              @click="handleCancel(row)"
            >取消报名</el-button>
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
      />
    </el-card>

    <el-dialog :model-value="!!details" title="报名详情" width="min(560px, 92vw)" @close="details = null">
      <el-descriptions v-if="details" :column="1" border>
        <el-descriptions-item label="赛事">{{ details.eventName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="项目">{{ details.sportItemName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ details.statusName }}</el-descriptions-item>
        <el-descriptions-item label="报名时间">{{ details.createTime || '—' }}</el-descriptions-item>
        <el-descriptions-item label="审核时间">{{ details.auditTime || '—' }}</el-descriptions-item>
        <el-descriptions-item label="审核意见">{{ details.auditRemark || '—' }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { get, post } from '@/utils/request'

const router = useRouter()
const userStore = useUserStore()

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
const filters = reactive({ eventId: undefined as number | undefined, status: '' })
const appliedFilters = ref({ ...filters })
const queryParams = reactive({ current: 1, size: 10 })
const eventOptions = computed(() => Array.from(
  new Map(records.value.map(row => [row.eventId, row.eventName || '赛事 #' + row.eventId])),
  ([id, name]) => ({ id, name })
))
const filtered = computed(() => records.value.filter(row =>
  (!appliedFilters.value.eventId || row.eventId === appliedFilters.value.eventId) &&
  (!appliedFilters.value.status || row.status === appliedFilters.value.status)
))
const total = computed(() => filtered.value.length)
const emptyText = computed(() => {
  if (loadFailed.value) return '报名记录加载失败，请重新查询'
  return appliedFilters.value.eventId || appliedFilters.value.status ? '没有符合条件的报名记录' : '暂无报名记录'
})
const tableData = computed(() => {
  const offset = (queryParams.current - 1) * queryParams.size
  return filtered.value.slice(offset, offset + queryParams.size)
})

onMounted(() => {
  loadData()
})

async function loadData() {
  loading.value = true
  try {
    const res = await get<Registration[]>('/registrations/my')
    records.value = res.data || []
    loadFailed.value = false
    queryParams.current = Math.min(queryParams.current, Math.max(1, Math.ceil(total.value / queryParams.size)))
  } catch {
    loadFailed.value = true
  } finally {
    loading.value = false
  }
}

function search() {
  if (loading.value) return
  appliedFilters.value = { ...filters }
  queryParams.current = 1
  void loadData()
}

function resetQuery() {
  filters.eventId = undefined
  filters.status = ''
  search()
}

function getStatusType(status: string): any {
  const map: Record<string, string> = {
    PENDING: 'warning',
    APPROVED: 'success',
    REJECTED: 'danger',
    CANCELLED: 'info'
  }
  return map[status] || 'info'
}

function handleViewEvent(row: Registration) {
  router.push(`/events/${row.eventId}`)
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
.event-filter {
  width: min(260px, 45vw);
}

.status-filter {
  width: 132px;
}
</style>
