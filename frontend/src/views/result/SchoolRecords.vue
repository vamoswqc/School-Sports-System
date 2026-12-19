<template>
  <div :class="{ 'page-container management-page': manage }">
    <component :is="manage ? ElCard : 'section'" shadow="never" :class="{ 'management-panel': manage }">
      <template v-if="manage" #header>
        <div class="record-heading">
          <span>{{ userStore.isEventOrganizer ? '校纪录核定列表' : userStore.isCoach ? '校纪录提报记录' : '校纪录' }}</span>
          <el-button @click="goBackFromRecords">
            {{ userStore.isSystemAdmin ? '返回校纪录' : userStore.isCoach ? '返回负责项目成绩' : '返回成绩总览' }}
          </el-button>
        </div>
      </template>
      <el-form :inline="true" class="search-form" @submit.prevent>
        <el-form-item label="项目">
          <el-select v-model="kind" class="record-filter" placeholder="全部项目" clearable>
            <el-option v-for="(label, key) in kinds" :key="key" :label="label" :value="key" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="manage" label="状态">
          <el-select v-model="status" class="record-filter" placeholder="全部状态" clearable>
            <el-option v-for="(label, key) in states" :key="key" :label="label" :value="key" />
          </el-select>
        </el-form-item>
        <el-form-item v-else label="组别">
          <el-select v-model="gender" class="record-filter" placeholder="全部组别" clearable>
            <el-option label="男子" :value="1" />
            <el-option label="女子" :value="2" />
            <el-option label="不限组" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button :icon="Refresh" :loading="loading" @click="loadRecords">刷新</el-button>
        </el-form-item>
        <el-form-item style="margin-left: auto">
          <el-radio-group v-model="viewMode" size="small" aria-label="校纪录展示方式">
            <el-radio-button value="cards">荣耀墙</el-radio-button>
            <el-radio-button value="table">表格</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>

      <!-- 校纪录荣耀卡片墙 -->
      <div v-if="viewMode === 'cards'" v-loading="loading" class="record-wall-stage">
        <div v-if="visibleRows.length" class="record-wall-grid">
          <article v-for="row in visibleRows" :key="`${row.resultId}-${row.recordKind}`" class="record-honor-card"
            :class="{ 'is-pending': manage && ['PENDING', 'NEEDS_REVIEW'].includes(row.status) }">
            <header class="honor-head">
              <div class="honor-title-row">
                <span class="honor-trophy" aria-hidden="true">🏆</span>
                <strong>{{ kinds[row.recordKind] }}</strong>
                <el-tag size="small" effect="plain" type="info">{{ groups[row.genderLimit] }}</el-tag>
              </div>
              <el-tag v-if="manage" size="small" :type="row.status === 'APPROVED' ? 'success' : 'warning'" round>
                {{ states[row.status] }}
              </el-tag>
              <el-tag v-else-if="row.demo" size="small" type="warning" effect="plain">参考成绩</el-tag>
            </header>

            <div class="honor-score-box">
              <strong v-if="row.score != null">{{ row.score }}</strong>
              <strong v-else>—</strong>
              <span v-if="row.unit">{{ row.unit }}</span>
            </div>

            <div class="honor-meta">
              <div class="honor-holder">
                <span class="honor-meta-label">纪录保持者</span>
                <strong>{{ row.holder || '—' }}</strong>
              </div>
              <div class="honor-sub-row">
                <span>📅 {{ row.achievedOn || '—' }}</span>
                <span class="honor-event">{{ row.eventName }}</span>
              </div>
            </div>

            <footer class="honor-foot">
              <template v-if="manage">
                <div class="honor-review-actions">
                  <template v-if="userStore.isEventOrganizer && ['PENDING', 'NEEDS_REVIEW'].includes(row.status)">
                    <el-button type="primary" size="small" :disabled="!row.eligible || reviewing" @click="review(row, true)">核定纪录</el-button>
                    <el-button type="danger" size="small" plain :disabled="reviewing" @click="review(row, false)">退回</el-button>
                  </template>
                </div>
                <el-button type="primary" link @click="router.push({ name: 'EventDetail', params: { id: row.eventId } })">
                  查看赛事 →
                </el-button>
              </template>
              <el-button v-else type="primary" link @click="openBoard(row)">查看原项目榜单 →</el-button>
            </footer>
          </article>
        </div>
        <el-empty v-else-if="!loading" :description="emptyText" />
      </div>

      <el-table v-else :data="visibleRows" v-loading="loading" :empty-text="emptyText" :class="{ 'management-table': manage }">
        <el-table-column label="项目 / 组别" min-width="170">
          <template #default="{ row }">
            <div class="record-item-cell">
              <strong class="record-kind">{{ kinds[row.recordKind] }}</strong>
              <el-tag size="small" effect="plain" type="info">{{ groups[row.genderLimit] }}</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="纪录成绩" min-width="125">
          <template #default="{ row }">
            <div v-if="row.score != null" class="record-score">
              <strong>{{ row.score }}</strong>
              <span v-if="row.unit">{{ row.unit }}</span>
            </div>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column prop="holder" label="保持者 / 队伍" min-width="140" />
        <el-table-column prop="achievedOn" label="创纪录日期" width="125" />
        <el-table-column label="来源赛事" min-width="200">
          <template #default="{ row }">
            <div class="record-event-cell">
              <span>{{ row.eventName }}</span>
              <el-tag v-if="row.demo" size="small" type="warning" effect="plain">参考成绩</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column v-if="manage" label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="row.status === 'APPROVED' ? 'success' : 'info'">{{ states[row.status] }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" :min-width="manage && userStore.isEventOrganizer ? 180 : 100">
          <template #default="{ row }">
            <template v-if="manage">
              <el-button type="primary" link @click="router.push({ name: 'EventDetail', params: { id: row.eventId } })">
                查看赛事
              </el-button>
              <template v-if="userStore.isEventOrganizer && ['PENDING', 'NEEDS_REVIEW'].includes(row.status)">
                <el-button type="primary" link :disabled="!row.eligible || reviewing" @click="review(row, true)">核定</el-button>
                <el-button type="danger" link :disabled="reviewing" @click="review(row, false)">退回</el-button>
              </template>
            </template>
            <el-button v-else type="primary" link @click="openBoard(row)">查看原榜单</el-button>
          </template>
        </el-table-column>
      </el-table>
    </component>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElCard, ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRouter } from 'vue-router'
import { useStudentShortcuts } from '@/router/studentShortcuts'
import { useUserStore } from '@/stores/user'
import { get, put } from '@/utils/request'

const props = defineProps<{ manage?: boolean }>()
const router = useRouter()
const userStore = useUserStore()
const { shortcut, remember, restore } = useStudentShortcuts()
const viewMode = ref<'cards' | 'table'>('cards')

interface RecordRow {
  resultId: number
  recordKind: string
  achievedOn: string
  status: string
  demo: boolean
  eventId: number
  eventName: string
  sportItemId: number
  genderLimit: number
  holder: string
  score: number | null
  unit?: string
  eligible: boolean
}

const kinds: Record<string, string> = {
  RUN_100: '100 米', LONG_JUMP: '跳远', SHOT_PUT: '铅球', RELAY_4X100: '4×100 米接力', SWIM_50: '50 米自由泳'
}
const states: Record<string, string> = {
  PENDING: '待核定', NEEDS_REVIEW: '待复核', APPROVED: '已核定', REJECTED: '已退回'
}
const groups: Record<number, string> = { 0: '不限组', 1: '男子', 2: '女子' }
const saved = restore<{ kind: string; gender: number | null }>('schoolRecordView')
const kind = ref(saved?.kind ?? '')
const status = ref('')
const gender = ref<number | undefined>(saved?.gender ?? undefined)
const rows = ref<RecordRow[]>([])
const loading = ref(false)
const failed = ref(false)
const reviewing = ref(false)

const visibleRows = computed(() => rows.value.filter(row => (!kind.value || row.recordKind === kind.value)
  && (!status.value || row.status === status.value)
  && (typeof gender.value !== 'number' || row.genderLimit === gender.value)))
const emptyText = computed(() => failed.value ? '校纪录加载失败，请刷新'
  : props.manage ? '暂无匹配的提报纪录' : '暂无符合条件的已核定校纪录')

onMounted(loadRecords)

async function loadRecords() {
  if (loading.value) return
  loading.value = true
  failed.value = false
  try {
    const response = await get<RecordRow[]>(props.manage ? '/school-records/manage' : '/school-records')
    rows.value = response.data
  } catch {
    rows.value = []
    failed.value = true
  } finally {
    loading.value = false
  }
}

function goBackFromRecords() {
  if (userStore.isSystemAdmin) {
    void router.push({ name: 'StudentResults', query: { tab: 'records' } })
    return
  }
  if (userStore.isCoach) {
    void router.push({ name: 'Results', query: { tab: userStore.canAccessResultManagement ? 'manage' : 'records' } })
    return
  }
  void router.push({ name: 'Results' })
}

function openBoard(row: RecordRow) {
  const targetName = userStore.isCoach ? 'Results' : 'StudentResults'
  void router.push(shortcut({ name: targetName, query: { tab: 'published', eventId: row.eventId, sportItemId: row.sportItemId } }))
}

function rememberFilters() {
  remember('schoolRecordView', { kind: kind.value, gender: gender.value ?? null })
}

onBeforeRouteLeave(rememberFilters)
onBeforeRouteUpdate(rememberFilters)

async function review(row: RecordRow, approved: boolean) {
  if (reviewing.value) return
  reviewing.value = true
  try {
    const confirmed = await ElMessageBox.confirm(
      approved ? '请核对项目规格、组别、原始成绩和日期。确认后，此成绩纳入校纪录榜。' : '确认退回这条校纪录提报？',
      approved ? '核定校纪录' : '退回校纪录',
      { type: 'warning' }
    ).then(() => true, () => false)
    if (!confirmed) return
    await put('/school-records/' + row.resultId + '/review', null, { params: { approved } })
    ElMessage.success(approved ? '校纪录已核定' : '提报已退回')
    await loadRecords()
  } catch {
    // 请求错误由全局提示处理
  } finally {
    reviewing.value = false
  }
}
</script>

<style scoped>
.record-filter {
  width: 180px;
}

.record-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.record-item-cell,
.record-event-cell {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px 8px;
}

.record-kind {
  color: #1f2a30;
  font-weight: 600;
}

.record-score {
  display: inline-flex;
  align-items: baseline;
  gap: 4px;
  font-variant-numeric: tabular-nums;
}

.record-score strong {
  font-size: 16px;
  font-weight: 700;
  color: #926622;
}

.record-score span {
  font-size: 12px;
  color: #5f7078;
}

.record-wall-stage {
  min-height: 120px;
}

.record-wall-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(290px, 1fr));
  gap: 16px;
}

.record-honor-card {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 14px;
  padding: 18px;
  border-radius: 14px;
  border: 1px solid #e6e3d5;
  background: linear-gradient(160deg, #fffdf7 0%, #ffffff 55%, #f5faf8 100%);
  transition: transform .16s, box-shadow .16s, border-color .16s;
}

.record-honor-card:hover {
  transform: translateY(-2px);
  border-color: #d6b67c;
  box-shadow: 0 10px 24px rgb(146 102 34 / 10%);
}

.record-honor-card.is-pending {
  border-left: 4px solid #d49a3a;
}

.honor-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.honor-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 15px;
  color: #1f2a30;
}

.honor-trophy {
  font-size: 16px;
}

.honor-score-box {
  display: flex;
  align-items: baseline;
  gap: 6px;
  padding: 12px 14px;
  border-radius: 10px;
  background: linear-gradient(135deg, #fbf4e4, #f7efe0);
  border: 1px solid #efe0c1;
  font-variant-numeric: tabular-nums;
}

.honor-score-box strong {
  font-size: 30px;
  line-height: 1.1;
  font-weight: 800;
  color: #926622;
}

.honor-score-box span {
  font-size: 13px;
  font-weight: 600;
  color: #8a724a;
}

.honor-meta {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.honor-holder {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  font-size: 14px;
  color: #1f2a30;
}

.honor-meta-label {
  font-size: 12px;
  color: #5f7078;
}

.honor-sub-row {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 4px 10px;
  font-size: 12px;
  color: #788e96;
}

.honor-event {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 170px;
}

.honor-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 10px;
  border-top: 1px solid #edeae0;
}

.honor-review-actions {
  display: flex;
  gap: 8px;
}
</style>
