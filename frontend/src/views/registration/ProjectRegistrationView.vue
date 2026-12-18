<template>
  <div class="project-registration-view">
    <el-tabs v-model="activeTab" class="project-registration-tabs">
      <el-tab-pane :label="`当前负责项目（${currentProjects.length}）`" name="current" />
      <el-tab-pane :label="`历史负责项目（${historyProjects.length}）`" name="history" />
    </el-tabs>

    <el-alert v-if="activeTab === 'history' && activeProjects.length" class="project-registration-note"
      type="info" :closable="false" show-icon
      title="仅展示历史负责项目的报名名单。" />

    <el-empty v-if="!activeProjects.length"
      :description="activeTab === 'history' ? '暂无历史负责的公开赛项目' : '暂无当前负责的公开赛项目'" />

    <PublicRosterView v-else :key="activeTab" owned-only :owned-projects="activeProjects" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useUserStore } from '@/stores/user'
import PublicRosterView from './PublicRosterView.vue'

const userStore = useUserStore()

// 仅公开赛项目进入“负责项目报名”；当前负责与历史负责分 Tab 展示
// 已结束的负责项目自动归入历史；仍由本人负责的进行中/报名中公开赛项目属于当前
const currentProjects = computed(() => userStore.assignedProjects.filter(
  p => p.participationScope === 'OPEN' && p.eventStatus !== 4
))
const historyProjects = computed(() => {
  const endedAssigned = userStore.assignedProjects.filter(
    p => p.participationScope === 'OPEN' && p.eventStatus === 4
  )
  const previous = userStore.historicalProjects.filter(p => p.participationScope === 'OPEN')
  return Array.from(new Map([...endedAssigned, ...previous].map(p => [p.id, p])).values())
})
const activeTab = ref<'current' | 'history'>(
  currentProjects.value.length ? 'current' : historyProjects.value.length ? 'history' : 'current'
)
const activeProjects = computed(() => activeTab.value === 'history' ? historyProjects.value : currentProjects.value)
</script>

<style scoped>
.project-registration-view { display: flex; flex-direction: column; gap: 12px; min-width: 0; }
.project-registration-tabs :deep(.el-tabs__header) { margin-bottom: 12px; }
.project-registration-tabs :deep(.el-tabs__nav-wrap::after) { height: 1px; background: #e7efee; }
.project-registration-note { margin-bottom: 4px; }
</style>
