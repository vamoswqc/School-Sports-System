<template>
  <dl class="analytics-metrics" v-loading="busy" :aria-busy="busy">
    <div v-for="metric in metrics" :key="metric.label" class="analytics-metric" :data-tone="metric.tone">
      <div class="analytics-metric-main">
        <dt>{{ metric.label }}</dt>
        <dd>
          <strong>{{ metric.value == null ? '—' : formatter.format(metric.value) }}</strong>
          <span v-if="metric.value != null">{{ metric.unit }}</span>
        </dd>
      </div>
      <span class="analytics-metric-icon" aria-hidden="true">
        <el-icon :size="22"><component :is="metric.icon" /></el-icon>
      </span>
    </div>
  </dl>
</template>

<script setup lang="ts">
import type { Component } from 'vue'

defineProps<{
  metrics: { label: string; value?: number; icon: Component; unit: string; tone: 'neutral' | 'primary' | 'info' | 'success' | 'warning' | 'violet' }[]
  busy: boolean
}>()

const formatter = new Intl.NumberFormat('zh-CN')
</script>
