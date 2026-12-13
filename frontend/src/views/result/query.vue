<template>
  <div class="page-container">
    <el-card shadow="never">
      <template #header>成绩查询</template>
      <el-tabs :model-value="tab" @update:model-value="changeTab">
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
import { useRoute, useRouter } from 'vue-router'
import MyResults from './my.vue'
import PublishedResults from './published.vue'
import SchoolRecords from './SchoolRecords.vue'
import { useStudentShortcuts } from '@/router/studentShortcuts'

const route = useRoute()
const router = useRouter()
const { shortcut } = useStudentShortcuts()
const tab = computed(() => route.query.tab === 'published' || route.query.tab === 'records' ? route.query.tab : 'mine')

function changeTab(value: string | number) {
  if (value !== tab.value) {
    void router.push(shortcut({ name: 'StudentResults', query: value === 'mine' ? {} : { tab: value } }))
  }
}
</script>
