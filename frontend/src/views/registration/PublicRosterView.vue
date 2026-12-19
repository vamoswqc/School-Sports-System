<template>
  <div class="public-roster-wrap">
    <EventProjectSplitLayout
      :events="events"
      :loading-events="loadingEvents"
      :selected-event-id="selectedEventId"
      :projects="splitProjects"
      :loading-projects="loadingItems"
      :selected-project-ids="selectedItemIds"
      empty-projects-text="该赛事暂无已启用的运动项目"
      @select-event="handleSelectEvent"
      @update:selected-project-ids="handleProjectIdsChange"
    >
      <template #default="{ selectedSummary }">
        <div class="roster-board">
          <div class="roster-toolbar">
            <div class="roster-toolbar-info">
              <strong>{{ ownedOnly ? '已通过报名名单' : '参赛名单' }}</strong>
              <span class="roster-count-pill">共 {{ total }} {{ summaryUnit }}</span>
              <span v-if="selectedEventId && currentEventItems.length" class="roster-scope-hint">
                {{ selectedSummary }}
              </span>
            </div>
            <div class="roster-toolbar-actions">
              <el-input v-model="keyword" class="roster-search" size="small" clearable
                placeholder="搜姓名、学号、队名、学院..."
                @input="onKeywordInput" @clear="onKeywordClear" />
              <el-radio-group v-model="viewMode" size="small" aria-label="名单视图切换">
                <el-radio-button value="cards">卡片</el-radio-button>
                <el-radio-button value="table">表格</el-radio-button>
              </el-radio-group>
            </div>
          </div>

          <div v-if="collegeChips.length > 1" class="roster-college-bar">
            <button type="button" class="college-chip" :class="{ 'is-active': !selectedCollege }"
              @click="pickCollege('')">
              全部学院
            </button>
            <button v-for="col in collegeChips" :key="col.name" type="button" class="college-chip"
              :class="{ 'is-active': selectedCollege === col.name }"
              @click="pickCollege(col.name)">
              <span>{{ col.name }}</span>
              <span class="college-chip-count">{{ col.count }}</span>
            </button>
          </div>

          <!-- 卡片视图 -->
          <div v-if="viewMode === 'cards'" v-loading="loadingRows" class="roster-stage">
            <template v-if="displayedRows.length">
              <div v-if="shouldGroupByProject" class="roster-groups">
                <section v-for="group in groupedRows" :key="group.key" class="roster-group">
                  <header class="roster-group-head">
                    <div class="roster-group-title">
                      <strong>{{ group.sportItemName }}</strong>
                      <span v-if="!selectedEventId" class="roster-group-event">{{ group.eventName }}</span>
                      <span class="roster-group-count">{{ group.rows.length }} 条</span>
                    </div>
                    <button v-if="group.eventId && group.sportItemId" type="button" class="roster-drill-btn"
                      @click="focusSingleProject(group.eventId, group.sportItemId)">
                      只看此项 →
                    </button>
                  </header>
                  <div class="roster-card-grid">
                    <article v-for="row in group.rows" :key="row.id" class="roster-card" @click="openDetail(row)">
                      <div class="roster-card-top">
                        <span class="roster-avatar" :class="row.teamName ? ['is-team', teamGenderClass(row.memberGenders)] : genderClass(row.gender)">
                          {{ (row.teamName || row.realName || row.username || '?').charAt(0) }}
                        </span>
                        <div class="roster-person">
                          <div class="roster-person-name">
                          <strong>{{ row.teamName || row.realName || row.username || '—' }}</strong>
                          <span v-if="!row.teamName && genderLabel(row.gender)" class="roster-gender-tag" :class="genderClass(row.gender)">{{ genderLabel(row.gender) }}</span>
                        </div>
                          <span>
                            <template v-if="row.teamName">{{ row.realName || row.username }} · {{ row.teamSize }}人 · </template>
                            <template v-else>{{ row.studentNo || '—' }} · </template>
                            {{ row.college || '未填学院' }}
                          </span>
                        </div>
                      </div>
                      <div v-if="row.teamName && row.memberNames?.length" class="roster-members">
                        <span v-for="(m, index) in row.memberNames" :key="`${m}-${index}`" class="roster-member-pill" :class="genderClass(row.memberGenders?.[index])">{{ m }}<i v-if="genderLabel(row.memberGenders?.[index])" class="roster-member-sex">{{ genderLabel(row.memberGenders?.[index]) }}</i></span>
                      </div>
                    </article>
                  </div>
                </section>
              </div>

              <div v-else class="roster-card-grid">
                <article v-for="row in displayedRows" :key="row.id" class="roster-card" @click="openDetail(row)">
                  <div class="roster-card-top">
                    <span class="roster-avatar" :class="row.teamName ? ['is-team', teamGenderClass(row.memberGenders)] : genderClass(row.gender)">
                      {{ (row.teamName || row.realName || row.username || '?').charAt(0) }}
                    </span>
                    <div class="roster-person">
                      <div class="roster-person-name">
                          <strong>{{ row.teamName || row.realName || row.username || '—' }}</strong>
                          <span v-if="!row.teamName && genderLabel(row.gender)" class="roster-gender-tag" :class="genderClass(row.gender)">{{ genderLabel(row.gender) }}</span>
                        </div>
                      <span>
                        <template v-if="row.teamName">{{ row.realName || row.username }} · {{ row.teamSize }}人 · </template>
                        <template v-else>{{ row.studentNo || '—' }} · </template>
                        {{ row.college || '未填学院' }}
                      </span>
                    </div>
                  </div>
                  <div v-if="row.teamName && row.memberNames?.length" class="roster-members">
                    <span v-for="(m, index) in row.memberNames" :key="`${m}-${index}`" class="roster-member-pill" :class="genderClass(row.memberGenders?.[index])">{{ m }}<i v-if="genderLabel(row.memberGenders?.[index])" class="roster-member-sex">{{ genderLabel(row.memberGenders?.[index]) }}</i></span>
                  </div>
                </article>
              </div>
            </template>
            <el-empty v-else-if="!loadingRows" :image-size="68"
              :description="keyword || selectedCollege ? '暂无符合筛选条件的参赛者' : '所选项目暂无已确认参赛名单'" />
          </div>

          <!-- 表格视图 -->
          <el-table v-else :data="displayedRows" v-loading="loadingRows" class="management-table" row-key="id">
            <el-table-column label="参赛者 / 队伍" min-width="155">
              <template #default="{ row }">
                <div class="roster-person-name">
                          <strong>{{ row.teamName || row.realName || row.username || '—' }}</strong>
                          <span v-if="!row.teamName && genderLabel(row.gender)" class="roster-gender-tag" :class="genderClass(row.gender)">{{ genderLabel(row.gender) }}</span>
                        </div>
                <div class="roster-table-sub">
                  <template v-if="row.teamName">{{ row.realName }} · {{ row.teamSize }}人</template>
                  <template v-else>{{ row.studentNo || '—' }}</template>
                </div>
              </template>
            </el-table-column>
            <el-table-column prop="college" label="所属学院" min-width="115">
              <template #default="{ row }">{{ row.college || '—' }}</template>
            </el-table-column>
            <el-table-column v-if="shouldGroupByProject" prop="sportItemName" label="运动项目" min-width="115" />
            <el-table-column v-if="!selectedEventId" prop="eventName" label="所属赛事" min-width="145" show-overflow-tooltip />
            <el-table-column label="队员" min-width="140">
              <template #default="{ row }">
                <div v-if="row.memberNames?.length" class="roster-table-members">
                  <span v-for="(m, index) in row.memberNames" :key="`${m}-${index}`" class="roster-member-pill" :class="genderClass(row.memberGenders?.[index])">{{ m }}<i v-if="genderLabel(row.memberGenders?.[index])" class="roster-member-sex">{{ genderLabel(row.memberGenders?.[index]) }}</i></span>
                </div>
                <span v-else>个人</span>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="76" fixed="right">
              <template #default="{ row }">
                <el-button type="primary" link @click="openDetail(row)">详情</el-button>
              </template>
            </el-table-column>
          </el-table>

          <el-pagination
            v-if="total > pageSize"
            class="mt-20"
            v-model:current-page="currentPage"
            v-model:page-size="pageSize"
            :page-sizes="[20, 40, 80]"
            :total="total"
            layout="total, sizes, prev, pager, next"
            @size-change="loadRows"
            @current-change="loadRows"
          />
        </div>
      </template>
    </EventProjectSplitLayout>

    <!-- 参赛者详情抽屉 -->
    <el-drawer v-model="detailVisible" title="参赛信息" size="min(440px, 94vw)" destroy-on-close>
      <div class="detail-box">
        <div class="detail-hero">
          <span class="roster-avatar is-lg" :class="detailRow.teamName ? ['is-team', teamGenderClass(detailRow.memberGenders)] : genderClass(detailRow.gender)">
            {{ (detailRow.teamName || detailRow.realName || detailRow.username || '?').charAt(0) }}
          </span>
          <div class="detail-hero-info">
            <div class="roster-detail-name"><h3>{{ detailRow.teamName || detailRow.realName || detailRow.username || '—' }}</h3><span v-if="!detailRow.teamName && genderLabel(detailRow.gender)" class="roster-gender-tag" :class="genderClass(detailRow.gender)">{{ genderLabel(detailRow.gender) }}</span></div>
            <p>{{ detailRow.college || '未填学院' }}<template v-if="detailRow.studentNo"> · {{ detailRow.studentNo }}</template></p>
          </div>
          <el-tag type="success" round>已确认</el-tag>
        </div>

        <el-descriptions :column="1" border>
          <el-descriptions-item label="所属赛事">{{ detailRow.eventName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="运动项目">{{ detailRow.sportItemName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="赛事类型">
            {{ detailRow.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}
          </el-descriptions-item>
          <el-descriptions-item v-if="detailRow.teamName" label="队长 / 联系人">{{ detailRow.realName || '—' }}</el-descriptions-item>
          <el-descriptions-item v-if="detailRow.teamName && detailRow.memberNames?.length" label="队员名单">
            <div class="roster-members">
              <span v-for="(m, index) in detailRow.memberNames" :key="`${m}-${index}`" class="roster-member-pill" :class="genderClass(detailRow.memberGenders?.[index])">{{ m }}<i v-if="genderLabel(detailRow.memberGenders?.[index])" class="roster-member-sex">{{ genderLabel(detailRow.memberGenders?.[index]) }}</i></span>
            </div>
          </el-descriptions-item>
          <el-descriptions-item label="报名时间">{{ detailRow.createTime || '—' }}</el-descriptions-item>
        </el-descriptions>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { get } from '@/utils/request'
import { useUserStore } from '@/stores/user'
import { genderClass, genderLabel, teamGenderClass } from '@/utils/gender'
import EventProjectSplitLayout, { type SplitEventItem, type SplitProjectItem } from '@/components/EventProjectSplitLayout.vue'

interface SportItemEntry {
  id: number
  eventId: number
  name: string
  participationMode?: string
  currentParticipants?: number
}

const props = defineProps<{ ownedOnly?: boolean; ownedProjects?: { id: number; eventId: number }[] }>()
const ownedProjectPool = computed(() => props.ownedProjects ?? userStore.assignedProjects)
const route = useRoute()
const userStore = useUserStore()
const events = ref<SplitEventItem[]>([])
const loadingEvents = ref(false)
const projectCache = reactive<Record<number, SportItemEntry[]>>({})
const loadingItems = ref(false)

const selectedEventId = ref<number | null>(null)
const selectedItemIds = ref<number[]>([])
const selectedCollege = ref('')
const keyword = ref('')
const viewMode = ref<'cards' | 'table'>('cards')

const rows = ref<any[]>([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(20)
const loadingRows = ref(false)

const detailVisible = ref(false)
const detailRow = ref<any>({})

let rowRequest = 0
let keywordTimer: number | undefined

function parseId(val: unknown) {
  if (typeof val !== 'string' || !/^\d+$/.test(val)) return null
  const n = Number(val)
  return Number.isSafeInteger(n) && n > 0 ? n : null
}

const currentEventItems = computed<SportItemEntry[]>(() => {
  if (!selectedEventId.value) return []
  return projectCache[selectedEventId.value] || []
})

const splitProjects = computed<SplitProjectItem[]>(() =>
  currentEventItems.value.map(item => ({
    id: item.id,
    name: item.name,
    participationMode: item.participationMode,
    count: item.currentParticipants ?? 0
  }))
)

const isAllSelected = computed(() =>
  currentEventItems.value.length > 0 && selectedItemIds.value.length === currentEventItems.value.length
)

const singleSelectedItem = computed(() => {
  if (selectedItemIds.value.length !== 1) return null
  return currentEventItems.value.find(i => i.id === selectedItemIds.value[0]) || null
})

const shouldGroupByProject = computed(() => !singleSelectedItem.value)

const summaryUnit = computed(() => {
  if (singleSelectedItem.value) return singleSelectedItem.value.participationMode === 'TEAM' ? '队' : '人'
  return '条'
})

const collegeChips = computed(() => {
  const counts = new Map<string, number>()
  for (const r of rows.value) {
    if (!r.college) continue
    counts.set(r.college, (counts.get(r.college) || 0) + 1)
  }
  return Array.from(counts.entries())
    .map(([name, count]) => ({ name, count }))
    .sort((a, b) => b.count - a.count)
})

const displayedRows = computed(() => {
  if (!selectedCollege.value) return rows.value
  return rows.value.filter(r => r.college === selectedCollege.value)
})

const groupedRows = computed(() => {
  const map = new Map<string, { key: string; eventId: number; eventName: string; sportItemId: number; sportItemName: string; rows: any[] }>()
  for (const r of displayedRows.value) {
    const key = `${r.eventId}-${r.sportItemId}`
    let g = map.get(key)
    if (!g) {
      g = {
        key,
        eventId: r.eventId,
        eventName: r.eventName || '—',
        sportItemId: r.sportItemId,
        sportItemName: r.sportItemName || '运动项目',
        rows: []
      }
      map.set(key, g)
    }
    g.rows.push(r)
  }
  return Array.from(map.values())
})

// 项目负责人视角：只保留本人当前负责的校园公开赛（OPEN）项目
const ownedOpenProjectIds = computed(() => {
  if (!props.ownedOnly) return []
  const eventIds = new Set(events.value.map(e => e.id))
  return ownedProjectPool.value.filter(p => eventIds.has(p.eventId)).map(p => p.id)
})

async function fetchEvents() {
  loadingEvents.value = true
  try {
    const res = await get<{ records: SplitEventItem[] }>('/events', { size: 100 })
    let records = res.data.records || []
    if (props.ownedOnly) {
      const ownedEventIds = new Set(ownedProjectPool.value.map(p => p.eventId))
      records = records.filter(e => ownedEventIds.has(e.id) && e.participationScope === 'OPEN')
      records = records.map(e => ({ ...e, sportItemCount: ownedProjectPool.value.filter(p => p.eventId === e.id).length }))
    }
    events.value = records.filter(e => [2, 3, 4].includes(e.status ?? 0))
  } catch {
    events.value = []
  } finally {
    loadingEvents.value = false
  }
}

async function ensureEventItems(eventId: number) {
  if (projectCache[eventId]) return projectCache[eventId]
  loadingItems.value = true
  try {
    const res = await get<{ records: SportItemEntry[] }>('/sport-items', { eventId, size: 100 })
    let records = res.data.records || []
    if (props.ownedOnly) {
      const owned = new Set(ownedProjectPool.value.map(p => p.id))
      records = records.filter(item => owned.has(item.id))
    }
    projectCache[eventId] = records
  } catch {
    projectCache[eventId] = []
  } finally {
    loadingItems.value = false
  }
  return projectCache[eventId]
}

async function handleSelectEvent(eventId: number | null, presetItemId: number | null = null) {
  if (props.ownedOnly && eventId != null && !events.value.some(e => e.id === eventId)) return
  selectedEventId.value = eventId
  selectedCollege.value = ''
  currentPage.value = 1
  if (!eventId) {
    selectedItemIds.value = []
    void loadRows()
    return
  }
  const items = await ensureEventItems(eventId)
  if (presetItemId && items.some(i => i.id === presetItemId)) {
    selectedItemIds.value = [presetItemId]
  } else {
    selectedItemIds.value = items.map(i => i.id)
  }
  void loadRows()
}

function handleProjectIdsChange(ids: number[]) {
  selectedItemIds.value = ids
  selectedCollege.value = ''
  currentPage.value = 1
  if (selectedEventId.value && currentEventItems.value.length > 0 && ids.length === 0) {
    rows.value = []
    total.value = 0
    return
  }
  void loadRows()
}

async function focusSingleProject(eventId: number, sportItemId: number) {
  await handleSelectEvent(eventId, sportItemId)
}

function pickCollege(name: string) {
  selectedCollege.value = selectedCollege.value === name ? '' : name
}

function onKeywordInput() {
  if (keywordTimer) window.clearTimeout(keywordTimer)
  keywordTimer = window.setTimeout(() => {
    currentPage.value = 1
    void loadRows()
  }, 240)
}

function onKeywordClear() {
  if (keywordTimer) window.clearTimeout(keywordTimer)
  currentPage.value = 1
  void loadRows()
}

async function loadRows() {
  if (selectedEventId.value && selectedItemIds.value.length === 0) {
    rows.value = []
    total.value = 0
    return
  }
  if (props.ownedOnly && !selectedEventId.value && !ownedOpenProjectIds.value.length) {
    rows.value = []
    total.value = 0
    return
  }
  const req = ++rowRequest
  loadingRows.value = true
  try {
    const params: Record<string, any> = {
      current: currentPage.value,
      size: pageSize.value,
      eventId: selectedEventId.value || undefined,
      scope: 'PUBLIC',
      keyword: keyword.value.trim() || undefined
    }
    if (props.ownedOnly) {
      // 只查本人负责的公开赛项目，不能因为选中‘全部项目’而带出同赛事其他项目
      if (!selectedEventId.value) {
        params.sportItemIds = ownedOpenProjectIds.value.join(',')
      } else if (selectedItemIds.value.length === 1) {
        params.sportItemId = selectedItemIds.value[0]
      } else {
        params.sportItemIds = selectedItemIds.value.join(',')
      }
    } else if (selectedEventId.value && selectedItemIds.value.length > 0 && !isAllSelected.value) {
      if (selectedItemIds.value.length === 1) {
        params.sportItemId = selectedItemIds.value[0]
      } else {
        params.sportItemIds = selectedItemIds.value.join(',')
      }
    }
    const res = await get<{ records: any[]; total: number }>('/registrations', params)
    if (req === rowRequest && res.code === 200) {
      rows.value = res.data.records || []
      total.value = res.data.total || 0
    }
  } catch {
    if (req === rowRequest) {
      rows.value = []
      total.value = 0
    }
  } finally {
    if (req === rowRequest) loadingRows.value = false
  }
}

function openDetail(row: any) {
  detailRow.value = row
  detailVisible.value = true
}

async function initFromRoute() {
  if (!events.value.length) await fetchEvents()
  const qEventId = parseId(route.query.eventId)
  const qItemId = qEventId ? parseId(route.query.sportItemId) : null
  if (qEventId && (!props.ownedOnly || events.value.some(e => e.id === qEventId))) {
    await handleSelectEvent(qEventId, qItemId)
    return
  }
  if (events.value.length && selectedEventId.value === null) {
    await handleSelectEvent(events.value[0].id)
    return
  }
  if (!events.value.length) {
    selectedEventId.value = null
    selectedItemIds.value = []
  }
  void loadRows()
}

onMounted(() => {
  void initFromRoute()
})

watch(() => [route.query.eventId, route.query.sportItemId], () => {
  if (route.name !== 'Registrations') return
  const qEventId = parseId(route.query.eventId)
  const qItemId = qEventId ? parseId(route.query.sportItemId) : null
  if (qEventId && (!props.ownedOnly || events.value.some(e => e.id === qEventId))) {
    void handleSelectEvent(qEventId, qItemId)
  }
})

onUnmounted(() => {
  if (keywordTimer) window.clearTimeout(keywordTimer)
})
</script>

<style lang="scss" scoped>
.roster-board {
  border: 1px solid #dde3e1;
  border-radius: 14px;
  background: #fff;
  padding: 16px;
  box-shadow: 0 3px 14px rgb(24 55 61 / 3%);
}

.roster-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px 14px;
  padding-bottom: 12px;
  border-bottom: 1px solid #eef1f0;
}

.roster-toolbar-info {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  strong { font-size: 15px; color: #1f2a30; }
}

.roster-count-pill {
  padding: 2px 9px;
  border-radius: 999px;
  background: #eef7f3;
  color: #0f766e;
  font-size: 12px;
  font-weight: 600;
}

.roster-scope-hint { font-size: 12px; color: #6d848c; }

.roster-toolbar-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.roster-search { width: 220px; }

.roster-college-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
  margin-top: 12px;
}

.college-chip {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  border: 1px solid #dce8e6;
  border-radius: 999px;
  background: #f9fcfb;
  color: #46616a;
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  &:hover { border-color: #0f766e; color: #0f766e; }
  &.is-active { background: #0f766e; border-color: #0f766e; color: #fff; .college-chip-count { color: #d5f4e8; } }
}

.college-chip-count { font-size: 12px; color: #7a9199; }

.roster-stage { margin-top: 14px; min-height: 120px; }
.roster-groups { display: flex; flex-direction: column; gap: 18px; }

.roster-group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
  padding-bottom: 6px;
  border-bottom: 1px dashed #e2eeec;
}

.roster-group-title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  strong { font-size: 14px; color: #1f2a30; }
}

.roster-group-event { font-size: 12px; color: #6f868e; }
.roster-group-count {
  padding: 1px 7px;
  border-radius: 999px;
  background: #eef5f4;
  color: #4e6972;
  font-size: 12px;
}

.roster-drill-btn {
  border: 0;
  background: transparent;
  color: #0f766e;
  font: inherit;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  &:hover { text-decoration: underline; }
}

.roster-card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 10px;
}

.roster-card {
  padding: 12px 13px;
  border: 1px solid #e4efed;
  border-radius: 11px;
  background: #fbfdfc;
  cursor: pointer;
  transition: border-color .15s, box-shadow .15s, transform .15s;
  &:hover {
    border-color: #9db8c6;
    box-shadow: 0 4px 12px rgb(28 51 68 / 8%);
    transform: translateY(-1px);
  }
}

.roster-card-top { display: flex; align-items: center; gap: 10px; }

.roster-avatar {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  background: #eef2f4;
  color: #566a73;
  font-size: 14px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  &.is-male { background: #e2f0fa; color: #1f5f8a; }
  &.is-female { background: #fbe8f0; color: #96445f; }
  &.is-team { background: #fbf1e2; color: #7a5416; }
  &.is-team.is-male-team { background: #e2f0fa; color: #1f5f8a; }
  &.is-team.is-female-team { background: #fbe8f0; color: #96445f; }
  &.is-team.is-mixed-team { background: linear-gradient(135deg, #dcecf8 0 50%, #f8deea 50% 100%); color: #35505e; box-shadow: inset 0 0 0 1px #fff, 0 0 0 2px #bacdd8; }
  &.is-lg { width: 46px; height: 46px; font-size: 18px; }
}

.roster-person-name { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; min-width: 0; }
.roster-detail-name { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.roster-table-members { display: flex; flex-wrap: wrap; gap: 4px; }

.roster-gender-tag {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 20px;
  padding: 0 6px;
  border: 1px solid transparent;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  line-height: 1;
  white-space: nowrap;
  &.is-male { color: #1f5f8a; background: #e8f3fb; border-color: #c4dceb; }
  &.is-female { color: #96445f; background: #fceef3; border-color: #efc9d7; }
}

.roster-person {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
  strong {
    font-size: 14px;
    color: #1a3842;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
  > span {
    font-size: 12px;
    color: #6d838b;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

.roster-members { display: flex; flex-wrap: wrap; gap: 5px; margin-top: 8px; }

.roster-member-pill {
  display: inline-flex;
  align-items: center;
  padding: 2px 7px;
  border: 1px solid transparent;
  border-radius: 999px;
  background: #eef5f4;
  color: #3f5c65;
  font-size: 12px;
  &.is-male { color: #255f84; background: #edf5fb; border-color: #cfdfec; }
  &.is-female { color: #96445f; background: #fcf1f5; border-color: #efd0db; }
}

.roster-member-sex { margin-left: 4px; font-size: 11px; font-style: normal; font-weight: 700; opacity: .82; }

.roster-table-sub { font-size: 12px; color: #748a92; }
.detail-box { display: flex; flex-direction: column; gap: 18px; }
.detail-hero { display: flex; align-items: center; gap: 12px; }
.detail-hero-info {
  flex: 1;
  min-width: 0;
  h3 { margin: 0; font-size: 16px; color: #193741; }
  p { margin: 4px 0 0; font-size: 13px; color: #6e858d; }
}
.mt-20 { margin-top: 16px; }
@media (max-width: 820px) { .roster-search { width: 170px; } }
</style>
