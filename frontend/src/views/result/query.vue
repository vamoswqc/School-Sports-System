<template>
  <div class="page-container">
    <el-card shadow="never" class="result-query-card">
      <el-tabs :model-value="tab" class="result-query-tabs" @update:model-value="changeTab" @tab-click="onTabClick">
        <el-tab-pane name="mine" label="我的成绩">
          <MyResults v-if="tab === 'mine'" />
        </el-tab-pane>
        <el-tab-pane name="published" label="已发布成绩">
          <PublishedResults v-if="tab === 'published'" :key="route.fullPath" />
        </el-tab-pane>
        <el-tab-pane name="records" label="校纪录">
          <SchoolRecords v-if="tab === 'records'" />
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { TabsPaneContext } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import MyResults from './my.vue'
import PublishedResults from './published.vue'
import SchoolRecords from './SchoolRecords.vue'

const route = useRoute()
const router = useRouter()
const tab = computed(() => route.query.tab === 'published' || route.query.tab === 'records' ? route.query.tab : 'mine')

function changeTab(value: string | number) {
  if (value !== tab.value) {
    void router.replace({ name: 'StudentResults', query: value === 'mine' ? {} : { tab: String(value) } })
  }
}

function onTabClick(pane: TabsPaneContext) {
  if (pane.paneName === 'published' && tab.value === 'published' && route.query.sportItemId) {
    void router.replace({ name: 'StudentResults', query: { tab: 'published' } })
  }
}
</script>

<style scoped>
.result-query-card :deep(> .el-card__body) {
  padding-top: 14px;
}

.result-query-tabs :deep(.el-tabs__header) {
  margin-bottom: 20px;
}

.result-query-tabs :deep(.el-tabs__item) {
  height: 44px;
  font-size: 15px;
  font-weight: 500;
}

.result-query-tabs :deep(.el-tabs__item.is-active) {
  font-weight: 600;
}
</style>
