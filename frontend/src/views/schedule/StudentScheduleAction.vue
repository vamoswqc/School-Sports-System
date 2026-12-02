<template>
  <RouterLink v-if="schedule.status === 3 && publication === 'published'" class="schedule-link"
    :to="{ name: 'StudentResults', query: { tab: 'published', eventId: schedule.eventId, sportItemId: schedule.sportItemId } }">
    查看项目成绩
  </RouterLink>
  <span v-else-if="schedule.status === 3 && publication === 'unpublished'" class="schedule-note">
    成绩尚未公示
  </span>
  <span v-else-if="schedule.status === 3 && publication === 'unavailable'" class="schedule-note">
    暂时无法核对公示状态
  </span>
  <RouterLink v-else-if="(schedule.status === 1 || schedule.status === 2) && schedule.projectActive"
    class="schedule-link" :to="projectLink" :replace="sameEvent">
    查看项目详情
  </RouterLink>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import type { PublicationState } from './useProjectPublication'

const props = defineProps<{
  schedule: { eventId: number; sportItemId: number; status: number; projectActive: boolean }
  publication: PublicationState
}>()
const route = useRoute()
const sameEvent = computed(() => route.name === 'EventDetail' && Number(route.params.id) === props.schedule.eventId)
const projectLink = computed(() => ({
  name: 'EventDetail',
  params: { id: props.schedule.eventId },
  query: { ...(sameEvent.value ? route.query : {}), sportItemId: props.schedule.sportItemId }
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
