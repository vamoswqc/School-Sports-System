<template>
  <ResultList v-if="userStore.isEventOrganizer || centerTab === 'manage'" />
  <div v-else-if="centerTab === 'published'" class="page-container">
    <PublishedResults :key="route.fullPath" />
  </div>
  <div v-else class="page-container">
    <el-card shadow="never" class="result-center-card">
      <SchoolRecords />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useUserStore } from '@/stores/user'
import ResultList from './list.vue'
import PublishedResults from './published.vue'
import SchoolRecords from './SchoolRecords.vue'

const route = useRoute()
const userStore = useUserStore()

const centerTab = computed<'manage' | 'published' | 'records'>(() => {
  if (route.query.tab === 'published') return 'published'
  if (route.query.tab === 'records') return 'records'
  if (userStore.canAccessResultManagement) return 'manage'
  return 'published'
})
</script>

<style scoped>
.result-center-card :deep(> .el-card__body) {
  padding-top: 18px;
}
</style>
