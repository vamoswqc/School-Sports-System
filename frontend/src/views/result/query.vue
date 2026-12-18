<template>
  <div class="page-container">
    <PublishedResults v-if="tab === 'published'" :key="route.fullPath" />
    <el-card v-else shadow="never" class="result-query-card">
      <MyResults v-if="tab === 'mine'" />
      <SchoolRecords v-else />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useUserStore } from '@/stores/user'
import MyResults from './my.vue'
import PublishedResults from './published.vue'
import SchoolRecords from './SchoolRecords.vue'

const route = useRoute()
const userStore = useUserStore()
const tab = computed(() => {
  if (userStore.isStudent) {
    return route.query.tab === 'published' || route.query.tab === 'records' ? route.query.tab : 'mine'
  }
  return route.query.tab === 'records' ? 'records' : 'published'
})
</script>

<style scoped>
.result-query-card :deep(> .el-card__body) {
  padding-top: 18px;
}
</style>
