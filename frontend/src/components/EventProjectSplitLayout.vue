<template>
  <div class="split-layout" :class="{ 'is-nav-collapsed': navCollapsed }">
    <!-- 左侧：可收起/展开的赛事选择列 -->
    <aside v-if="!navCollapsed" class="split-nav" aria-label="赛事选择列">
      <header class="split-nav-head">
        <div class="split-nav-title">
          <strong>{{ allEventsLabel }}</strong>
          <span class="split-nav-count">{{ events.length }}</span>
        </div>
        <button type="button" class="nav-collapse-btn" title="收起赛事列" @click="navCollapsed = true">
          收起 ◂
        </button>
      </header>

      <div class="split-nav-search">
        <el-input v-model="eventKeyword" size="small" clearable placeholder="筛选赛事名称..." />
      </div>

      <div v-loading="loadingEvents" class="split-event-list">
        <button v-if="showAllEvents" type="button" class="split-event-item is-all"
          :class="{ 'is-active': !selectedEventId }"
          @click="emit('select-event', null)">
          <span class="event-item-name">{{ allEventsLabel }}</span>
          <span class="event-item-badge">{{ events.length }} 场</span>
        </button>

        <button v-for="ev in filteredEvents" :key="ev.id" type="button" class="split-event-item"
          :class="{ 'is-active': selectedEventId === ev.id }"
          @click="onClickEvent(ev.id)">
          <span v-if="ev.status != null" class="split-status-dot" :class="`is-s${ev.status}`"></span>
          <div class="event-item-body">
            <strong class="event-item-name">{{ ev.name }}</strong>
            <span class="event-item-sub">
              <template v-if="ev.subText">{{ ev.subText }}</template>
              <template v-else>
                {{ ev.participationScope === 'COLLEGE' ? '学院赛' : ev.participationScope === 'OPEN' ? '公开赛' : '' }}
                <template v-if="typeof ev.sportItemCount === 'number'">
                  <template v-if="ev.participationScope"> · </template>{{ ev.sportItemCount }} 项
                </template>
                <template v-if="ev.startDate"> · {{ ev.startDate.slice(5) }}</template>
              </template>
            </span>
          </div>
          <span class="event-item-arrow">›</span>
        </button>

        <div v-if="!loadingEvents && !filteredEvents.length" class="split-empty-hint">暂无匹配赛事</div>
      </div>
    </aside>

    <!-- 左侧收起后的竖向展开条 -->
    <button v-else type="button" class="split-nav-rail" title="展开赛事列表" @click="navCollapsed = false">
      <span class="rail-arrow">▸</span>
      <span class="rail-text">展开赛事</span>
    </button>

    <!-- 右侧：展开的项目多选区 + 实时同步内容区 -->
    <section class="split-main">
      <div class="split-project-panel">
        <header class="project-panel-head">
          <div class="project-panel-title">
            <h2>{{ currentEvent?.name || allEventsLabel }}</h2>
            <el-tag v-if="currentEvent?.participationScope" size="small"
              :type="currentEvent.participationScope === 'COLLEGE' ? 'success' : 'info'" effect="plain">
              {{ currentEvent.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}
            </el-tag>
            <span v-if="currentEvent?.startDate || currentEvent?.location" class="project-panel-meta">
              <template v-if="currentEvent?.startDate">开赛 {{ currentEvent.startDate }}</template>
              <template v-if="currentEvent?.location"> · {{ currentEvent.location }}</template>
            </span>
          </div>

          <div class="project-panel-ops">
            <slot name="header-actions" />
            <template v-if="selectedEventId">
              <template v-if="projects.length && !projectsCollapsed">
                <button type="button" class="proj-op-btn" :class="{ 'is-active': isAllSelected }"
                  @click="selectAllProjects">全选</button>
                <button type="button" class="proj-op-btn" @click="invertProjects">反选</button>
                <button type="button" class="proj-op-btn" :disabled="!selectedProjectIds.length"
                  @click="clearProjects">清空</button>
              </template>
              <button type="button" class="proj-toggle-btn" @click="projectsCollapsed = !projectsCollapsed">
                {{ projectsCollapsed ? `展开项目 (${projects.length}) ▾` : '收起项目 ▴' }}
              </button>
            </template>
          </div>
        </header>

        <!-- 收起项目时的紧凑摘要条 -->
        <div v-if="selectedEventId && projectsCollapsed" class="project-collapsed-bar" @click="projectsCollapsed = false">
          <span class="collapsed-label">已选项目</span>
          <strong class="collapsed-summary">{{ selectedSummary }}</strong>
          <span class="collapsed-hint">点击展开调整</span>
        </div>

        <!-- 展开态：多选项目卡片列表 -->
        <div v-else-if="selectedEventId" v-loading="loadingProjects" class="project-picker-body">
          <div v-if="projects.length" class="project-chip-grid">
            <button v-for="item in projects" :key="item.id" type="button"
              class="project-check-chip" :class="{ 'is-checked': selectedSet.has(item.id) }"
              :aria-pressed="selectedSet.has(item.id)"
              @click="toggleProject(item.id)">
              <span class="chip-checkbox" aria-hidden="true">{{ selectedSet.has(item.id) ? '✓' : '' }}</span>
              <span class="chip-name">{{ item.name }}</span>
              <span v-if="item.badge" class="chip-mode">{{ item.badge }}</span>
              <span v-else-if="item.participationMode === 'TEAM'" class="chip-mode">团队</span>
              <span v-if="item.count != null" class="chip-count">{{ item.count }}</span>
            </button>
          </div>
          <div v-else-if="!loadingProjects" class="split-empty-hint">{{ emptyProjectsText }}</div>
        </div>
      </div>

      <!-- 清空所有项目勾选时的统一引导 -->
      <div v-if="showEmptySelectionGuard && selectedEventId && projects.length > 0 && selectedProjectIds.length === 0"
        class="split-board split-empty-guard">
        <el-empty :image-size="68" description="当前未勾选任何运动项目">
          <el-button type="primary" size="small" @click="selectAllProjects">全选全部项目</el-button>
        </el-empty>
      </div>

      <slot v-else :selected-summary="selectedSummary" :is-all-selected="isAllSelected" />
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'

export interface SplitEventItem {
  id: number
  name: string
  status?: number
  participationScope?: string
  sportItemCount?: number | null
  startDate?: string
  location?: string
  subText?: string
}

export interface SplitProjectItem {
  id: number
  name: string
  participationMode?: string
  count?: number | null
  badge?: string
}

const props = withDefaults(defineProps<{
  events: SplitEventItem[]
  loadingEvents?: boolean
  selectedEventId: number | null
  projects: SplitProjectItem[]
  loadingProjects?: boolean
  selectedProjectIds: number[]
  allEventsLabel?: string
  showAllEvents?: boolean
  emptyProjectsText?: string
  showEmptySelectionGuard?: boolean
}>(), {
  loadingEvents: false,
  loadingProjects: false,
  allEventsLabel: '全部赛事',
  showAllEvents: true,
  emptyProjectsText: '该赛事暂无运动项目',
  showEmptySelectionGuard: true
})

const emit = defineEmits<{
  'select-event': [eventId: number | null]
  'update:selectedProjectIds': [ids: number[]]
}>()

const navCollapsed = ref(false)
const projectsCollapsed = ref(false)
const eventKeyword = ref('')

const filteredEvents = computed(() => {
  const q = eventKeyword.value.trim().toLowerCase()
  if (!q) return props.events
  return props.events.filter(ev => ev.name.toLowerCase().includes(q))
})

const currentEvent = computed(() => props.events.find(e => e.id === props.selectedEventId) || null)
const selectedSet = computed(() => new Set(props.selectedProjectIds))
const isAllSelected = computed(() =>
  props.projects.length > 0 && props.selectedProjectIds.length === props.projects.length
)

const selectedSummary = computed(() => {
  if (!props.selectedEventId) return props.allEventsLabel
  const all = props.projects
  if (!all.length) return '暂无项目'
  if (props.selectedProjectIds.length === 0) return '未选择项目'
  if (props.selectedProjectIds.length === all.length) return `全部项目（${all.length} 项）`
  const names = all.filter(i => selectedSet.value.has(i.id)).map(i => i.name)
  if (names.length <= 3) return `已选 ${names.length} 项：${names.join('、')}`
  return `已选 ${names.length} / ${all.length} 项：${names.slice(0, 2).join('、')} 等`
})

function onClickEvent(eventId: number) {
  projectsCollapsed.value = false
  emit('select-event', eventId)
}

function toggleProject(id: number) {
  if (selectedSet.value.has(id)) {
    emit('update:selectedProjectIds', props.selectedProjectIds.filter(item => item !== id))
  } else {
    emit('update:selectedProjectIds', [...props.selectedProjectIds, id])
  }
}

function selectAllProjects() {
  emit('update:selectedProjectIds', props.projects.map(item => item.id))
}

function invertProjects() {
  const cur = selectedSet.value
  emit('update:selectedProjectIds', props.projects.filter(item => !cur.has(item.id)).map(item => item.id))
}

function clearProjects() {
  emit('update:selectedProjectIds', [])
}
</script>

<style lang="scss" scoped>
.split-layout {
  display: grid;
  grid-template-columns: 248px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
  &.is-nav-collapsed {
    grid-template-columns: 38px minmax(0, 1fr);
  }
}

.split-nav {
  position: sticky;
  top: 14px;
  border: 1px solid #dde3e1;
  border-radius: 14px;
  background: #fff;
  overflow: hidden;
  box-shadow: 0 3px 14px rgb(24 55 61 / 3%);
}

.split-nav-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 12px 10px;
  border-bottom: 1px solid #eef1f0;
  background: #f8f9f7;
}

.split-nav-title {
  display: flex;
  align-items: center;
  gap: 6px;
  strong { font-size: 14px; color: #1f2a30; }
}

.split-nav-count {
  padding: 1px 7px;
  border-radius: 999px;
  background: #e5f3ef;
  color: #157c6e;
  font-size: 12px;
  font-weight: 600;
}

.nav-collapse-btn {
  padding: 3px 8px;
  border: 1px solid #d7e7e4;
  border-radius: 6px;
  background: #fff;
  color: #566a73;
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  &:hover { border-color: #0f766e; color: #0f766e; }
}

.split-nav-rail {
  position: sticky;
  top: 14px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 14px 6px;
  border: 1px solid #dceae8;
  border-radius: 12px;
  background: #f8f9f7;
  color: #0f766e;
  cursor: pointer;
  font: inherit;
  transition: background .15s, border-color .15s;
  &:hover { background: #ebf6f3; border-color: #0f766e; }
}

.rail-arrow { font-size: 13px; font-weight: 700; }
.rail-text {
  writing-mode: vertical-rl;
  letter-spacing: 3px;
  font-size: 12px;
  font-weight: 600;
}

.split-nav-search {
  padding: 10px 10px 8px;
  border-bottom: 1px solid #eef4f3;
}

.split-event-list {
  max-height: calc(100vh - 230px);
  overflow-y: auto;
  padding: 8px;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.split-event-item {
  width: 100%;
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 9px 10px;
  border: 1px solid transparent;
  border-radius: 10px;
  background: transparent;
  text-align: left;
  font: inherit;
  cursor: pointer;
  transition: background .14s, border-color .14s, color .14s;
  &:hover { background: #eef7f3; border-color: #dcebe8; }
  &.is-active {
    background: #0f766e;
    border-color: #0f766e;
    color: #fff;
    .event-item-name { color: #fff; }
    .event-item-sub { color: #d6f3ea; }
    .event-item-badge { background: rgba(255, 255, 255, 0.2); color: #fff; }
    .event-item-arrow { color: #fff; }
    .split-status-dot { box-shadow: 0 0 0 2px rgba(255, 255, 255, 0.4); }
  }
  &.is-all {
    align-items: center;
    justify-content: space-between;
    background: #f8f9f7;
    &.is-active { background: #0f766e; }
  }
}

.event-item-body {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.event-item-name {
  font-size: 13px;
  font-weight: 600;
  color: #1f2a30;
  line-height: 1.35;
  word-break: break-word;
}

.event-item-sub {
  font-size: 12px;
  color: #778e96;
}

.event-item-badge {
  padding: 1px 7px;
  border-radius: 999px;
  background: #e7f1f0;
  color: #566a73;
  font-size: 12px;
  font-weight: 500;
}

.event-item-arrow {
  color: #9bb0b6;
  font-size: 15px;
  line-height: 1.2;
  margin-top: 1px;
}

.split-status-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  margin-top: 6px;
  flex: none;
  background: #9fb2b8;
  &.is-s1 { background: #b0bec5; }
  &.is-s2 { background: #e6a23c; }
  &.is-s3 { background: #0f766e; }
  &.is-s4 { background: #90a4ae; }
  &.is-s5 { background: #e06c6c; }
}

.split-main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.split-project-panel {
  border: 1px solid #dde3e1;
  border-radius: 14px;
  background: #fff;
  padding: 14px 16px;
  box-shadow: 0 3px 14px rgb(24 55 61 / 3%);
}

.project-panel-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px 14px;
}

.project-panel-title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 10px;
  min-width: 0;
  h2 {
    margin: 0;
    font-size: 17px;
    font-weight: 650;
    color: #183640;
  }
}

.project-panel-meta {
  font-size: 12px;
  color: #708890;
}

.project-panel-ops {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.proj-op-btn {
  padding: 4px 10px;
  border: 1px solid #d5e5e2;
  border-radius: 7px;
  background: #fff;
  color: #3f5c65;
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  &:hover:not(:disabled) { border-color: #0f766e; color: #0f766e; }
  &.is-active { background: #eaf7f3; border-color: #9ad2c3; color: #127166; font-weight: 600; }
  &:disabled { opacity: 0.45; cursor: not-allowed; }
}

.proj-toggle-btn {
  padding: 4px 10px;
  border: 1px solid #cde4de;
  border-radius: 7px;
  background: #f4faf8;
  color: #14766a;
  font: inherit;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  &:hover { background: #e6f4f0; }
}

.project-collapsed-bar {
  margin-top: 10px;
  padding: 8px 12px;
  border-radius: 9px;
  background: #f8f9f7;
  border: 1px dashed #d3e5e1;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 10px;
  cursor: pointer;
  font-size: 13px;
  &:hover { border-color: #0f766e; background: #eff8f5; }
}

.collapsed-label { font-size: 12px; color: #6c838b; }
.collapsed-summary { color: #1c3d46; font-weight: 600; flex: 1; min-width: 120px; }
.collapsed-hint { font-size: 12px; color: #0f766e; }

.project-picker-body {
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid #eef1f0;
}

.project-chip-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.project-check-chip {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 7px 12px;
  border: 1px solid #d5e4e2;
  border-radius: 9px;
  background: #fafdfd;
  color: #2f4b54;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
  transition: border-color .14s, background .14s, color .14s;
  &:hover { border-color: #0f766e; background: #f0f9f6; }
  &.is-checked {
    border-color: #0f766e;
    background: #eaf7f3;
    color: #126b60;
    font-weight: 600;
    .chip-checkbox {
      background: #0f766e;
      border-color: #0f766e;
      color: #fff;
    }
    .chip-count { background: #0f766e; color: #fff; }
  }
}

.chip-checkbox {
  width: 15px;
  height: 15px;
  border-radius: 4px;
  border: 1.5px solid #96aeb4;
  background: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  line-height: 1;
  flex: none;
}

.chip-mode {
  padding: 1px 5px;
  border-radius: 4px;
  background: #e5f0f5;
  color: #3a6882;
  font-size: 12px;
  font-weight: 500;
}

.chip-count {
  padding: 1px 6px;
  border-radius: 999px;
  background: #e8f1f0;
  color: #5d747c;
  font-size: 12px;
  font-weight: 600;
}

.split-board {
  border: 1px solid #dde3e1;
  border-radius: 14px;
  background: #fff;
  padding: 16px;
  box-shadow: 0 3px 14px rgb(24 55 61 / 3%);
}

.split-empty-guard {
  padding: 20px 16px;
}

.split-empty-hint {
  padding: 10px 6px;
  font-size: 12px;
  color: #879da4;
  text-align: center;
}

@media (max-width: 820px) {
  .split-layout {
    grid-template-columns: 205px minmax(0, 1fr);
    gap: 12px;
  }
}

@media (max-width: 560px) {
  .split-layout,
  .split-layout.is-nav-collapsed {
    grid-template-columns: 1fr;
  }
  .split-nav,
  .split-nav-rail {
    position: static;
  }
  .split-nav-rail {
    flex-direction: row;
    justify-content: center;
    padding: 8px 12px;
  }
  .rail-text {
    writing-mode: horizontal-tb;
    letter-spacing: 0;
  }
  .split-event-list { max-height: 220px; }
}
</style>
