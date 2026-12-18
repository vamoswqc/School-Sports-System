<template>
  <el-table :data="rows" v-loading="loading" :empty-text="emptyText" :row-class-name="rowClassName" class="leaderboard-table">
    <el-table-column label="名次" width="108" align="center">
      <template #default="{ row }">
        <span v-if="statusLabels[row.resultStatus]" class="rank-muted">未计名次</span>
        <span v-else-if="row.ranking >= 1 && row.ranking <= 3" class="rank-pill" :class="`is-rank-${row.ranking}`">
          第 {{ row.ranking }} 名
        </span>
        <span v-else class="rank-number">{{ row.ranking ?? '—' }}</span>
      </template>
    </el-table-column>
    <el-table-column label="参赛者 / 队伍" min-width="200">
      <template #default="{ row }">
        <div class="participant-cell">
          <span class="participant-name">{{ row.participantName }}</span>
          <el-tag v-if="row.mine" class="own-entry" size="small" effect="light" type="primary">我参与的</el-tag>
        </div>
      </template>
    </el-table-column>
    <el-table-column label="成绩" min-width="150">
      <template #default="{ row }">
        <el-tag v-if="statusLabels[row.resultStatus]" size="small" effect="plain" type="info">
          {{ statusLabels[row.resultStatus] }}
        </el-tag>
        <div v-else-if="row.score != null" class="score-cell">
          <strong>{{ row.score }}</strong>
          <span v-if="row.unit">{{ row.unit }}</span>
          <el-tag v-if="row.isWin === 1" size="small" effect="light" type="success">胜</el-tag>
          <el-tag v-else-if="row.isWin === 0" size="small" effect="light" type="danger">负</el-tag>
        </div>
        <span v-else class="score-empty">—</span>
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

<style lang="scss" scoped>
.leaderboard-table {
  :deep(.el-table__body tr.own-result-row > td.el-table__cell) {
    background-color: #eef7f5;
  }

  :deep(.el-table__body tr.own-result-row > td.el-table__cell:first-child) {
    box-shadow: inset 3px 0 0 #168578;
  }
}

.rank-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 3px 10px;
  border-radius: 99px;
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;

  &.is-rank-1 {
    color: #926622;
    background: #faf3e0;
    border: 1px solid #ead4a1;
  }

  &.is-rank-2 {
    color: #546470;
    background: #eef2f5;
    border: 1px solid #d2dbe2;
  }

  &.is-rank-3 {
    color: #965733;
    background: #f8eee7;
    border: 1px solid #e6c6b1;
  }
}

.rank-number {
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: #5b6e78;
}

.rank-muted {
  font-size: 12px;
  color: #8c9ca4;
}

.participant-cell {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.participant-name {
  font-weight: 500;
  color: #243b48;
}

.score-cell {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-variant-numeric: tabular-nums;
  strong {
    font-size: 15px;
    font-weight: 700;
    color: #243b48;
  }
  span {
    font-size: 12px;
    color: #7c8c95;
  }
}

.score-empty {
  color: #98a6ad;
}
</style>
