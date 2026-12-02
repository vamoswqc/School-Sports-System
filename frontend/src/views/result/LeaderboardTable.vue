<template>
  <el-table :data="rows" v-loading="loading" :empty-text="emptyText" :row-class-name="rowClassName" border>
    <el-table-column label="名次" width="90" align="center">
      <template #default="{ row }">
        <el-tag v-if="row.ranking >= 1 && row.ranking <= 3" size="small" effect="plain" type="warning">
          第 {{ row.ranking }} 名
        </el-tag>
        <span v-else>{{ row.ranking ?? '—' }}</span>
      </template>
    </el-table-column>
    <el-table-column label="参赛者 / 队伍" min-width="180">
      <template #default="{ row }">
        {{ row.participantName }}
        <el-tag v-if="row.mine" class="own-entry" size="small" effect="plain">我参与的</el-tag>
      </template>
    </el-table-column>
    <el-table-column label="成绩" min-width="105">
      <template #default="{ row }">
        <template v-if="row.score != null">{{ row.score }} {{ row.unit }}</template>
        <template v-else>—</template>
      </template>
    </el-table-column>
    <el-table-column label="状态" min-width="105">
      <template #default="{ row }">
        <el-tag v-if="statusLabels[row.resultStatus]" size="small" effect="plain" type="info">
          {{ statusLabels[row.resultStatus] }}
        </el-tag>
        <span v-else>{{ row.isWin === 1 ? '胜' : row.isWin === 0 ? '负' : '正常' }}</span>
      </template>
    </el-table-column>
  </el-table>
</template>

<script lang="ts">
export interface LeaderboardRow {
  ranking: number | null
  participantName: string
  score: number | null
  unit?: string
  resultStatus: string
  isWin?: number
  mine: boolean
}
</script>

<script setup lang="ts">
defineProps<{ rows: LeaderboardRow[]; loading: boolean; emptyText: string }>()

const statusLabels: Record<string, string> = { DNS: '未出赛', DNF: '未完成', DSQ: '取消资格' }

function rowClassName({ row }: { row: LeaderboardRow }) {
  return row.mine ? 'own-result-row' : ''
}
</script>

<style scoped>
:deep(.el-table__body tr.own-result-row > td.el-table__cell) {
  background-color: var(--el-color-primary-light-9);
}

.own-entry {
  margin-left: 6px;
}
</style>
