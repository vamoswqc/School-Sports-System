<template>
  <RouterLink v-if="schedule.status === 3 && publication === 'published'" class="schedule-link"
    :to="resultLink">
    查看项目成绩
  </RouterLink>
  <span v-else-if="schedule.status === 3 && publication === 'unpublished'" class="schedule-note">
    成绩尚未公示
  </span>
  <span v-else-if="schedule.status === 3 && publication === 'unavailable'" class="schedule-note">
    暂时无法核对公示状态
  </span>
  <el-button v-else-if="canOpenProject && openProject" type="primary" link
    @click="openProject(schedule.sportItemId)">查看项目详情</el-button>
  <RouterLink v-else-if="canOpenProject" class="schedule-link" :to="projectLink">
    查看项目详情
  </RouterLink>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useStudentShortcuts } from '@/router/studentShortcuts'
import type { PublicationState } from './useProjectPublication'

const props = defineProps<{
  schedule: { eventId: number; sportItemId: number; status: number; projectActive: boolean }
  publication: PublicationState
  openProject?: (sportItemId: number) => void
}>()
const { shortcut } = useStudentShortcuts()
const canOpenProject = computed(() => (props.schedule.status === 1 || props.schedule.status === 2) && props.schedule.projectActive)
const resultLink = computed(() => shortcut({
  name: 'StudentResults',
  query: { tab: 'published', eventId: props.schedule.eventId, sportItemId: props.schedule.sportItemId }
}))
const projectLink = computed(() => shortcut({
  name: 'EventDetail',
  params: { id: props.schedule.eventId },
  query: { sportItemId: props.schedule.sportItemId }
}))
</script>

<style scoped>
.schedule-link {
  color: var(--el-color-primary);
  text-decoration: underline;
  text-underline-offset: 2px;
}

.schedule-link,
.schedule-note {
  font-size: 13px;
}

.schedule-note {
  color: var(--el-text-color-secondary);
}
</style>
