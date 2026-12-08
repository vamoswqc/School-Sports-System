<template>
  <el-button type="primary" link @click="open">查看对阵</el-button>
  <el-dialog v-model="visible" title="本场对阵" width="min(680px, calc(100vw - 24px))" append-to-body destroy-on-close>
    <p class="published-match-context">{{ title }}</p>
    <el-table v-loading="loading" :data="rows">
      <el-table-column label="对阵双方" min-width="170">
        <template #default="{ row }">{{ row.player1Name || '—' }} 对 {{ row.player2Name || '—' }}</template>
      </el-table-column>
      <el-table-column label="比分" width="76">
        <template #default="{ row }">{{ row.score1 == null || row.score2 == null ? '—' : row.score1 + ' : ' + row.score2 }}</template>
      </el-table-column>
      <el-table-column prop="statusName" label="状态" width="90" />
      <el-table-column label="胜者" min-width="118">
        <template #default="{ row }">{{ row.winnerName || '—' }}</template>
      </el-table-column>
      <template #empty>
        <el-empty :description="failed ? '对阵暂时无法查看' : '暂无已发布对阵'" :image-size="60">
          <el-button v-if="failed" @click="load">重试</el-button>
        </el-empty>
      </template>
    </el-table>
    <template #footer><el-button @click="visible = false">关闭</el-button></template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { get } from '@/utils/request'

type PublicMatch = {
  id: number
  player1Name: string
  player2Name: string
  score1?: number
  score2?: number
  winnerName?: string
  statusName: string
}
const props = defineProps<{ scheduleId: number; title: string }>()
const visible = ref(false)
const loading = ref(false)
const failed = ref(false)
const rows = ref<PublicMatch[]>([])

function open() {
  visible.value = true
  void load()
}

async function load() {
  loading.value = true
  failed.value = false
  rows.value = []
  try {
    const { data } = await get<PublicMatch[]>('/schedules/' + props.scheduleId + '/published-matches')
    rows.value = data
  } catch {
    failed.value = true
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.published-match-context {
  margin: 0 0 10px;
  color: var(--el-text-color-secondary);
}
</style>
