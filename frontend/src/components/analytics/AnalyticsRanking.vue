<template>
  <div class="analytics-ranking" v-loading="busy" :aria-busy="busy">
    <ol v-if="rows.length" class="analytics-ranking-list">
      <li v-for="(row, index) in rows" :key="row.eventId" class="analytics-ranking-row">
        <span class="analytics-rank-index" aria-hidden="true">{{ String(index + 1).padStart(2, '0') }}</span>
        <div class="analytics-rank-content">
          <span class="analytics-rank-name" :title="row.eventName">{{ row.eventName }}</span>
          <span class="analytics-rank-track" aria-hidden="true">
            <span :style="{ width: (row.count / maxCount) * 100 + '%' }"></span>
          </span>
        </div>
        <strong class="analytics-rank-value">{{ formatter.format(row.count) }}</strong>
      </li>
    </ol>
    <div v-else-if="!busy" class="analytics-empty" role="status">
      <el-icon :size="27" aria-hidden="true"><Histogram /></el-icon>
      <span>{{ emptyText || '暂无赛事报名数据' }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { Histogram } from '@element-plus/icons-vue'

const props = defineProps<{
  rows: { eventId: number; eventName: string; count: number }[]
  busy: boolean
  emptyText?: string
}>()
const maxCount = computed(() => Math.max(1, ...props.rows.map(row => row.count)))
const formatter = new Intl.NumberFormat('zh-CN')
</script>
