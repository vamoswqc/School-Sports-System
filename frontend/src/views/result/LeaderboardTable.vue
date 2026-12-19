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
  const classes: string[] = []
  if (row.mine) classes.push('own-result-row')
  if (row.ranking === 1) classes.push('top-rank-one')
  else if (row.ranking === 2) classes.push('top-rank-two')
  else if (row.ranking === 3) classes.push('top-rank-three')
  return classes.join(' ')
}
</script>

<style lang="scss" scoped>
.leaderboard-table {
  :deep(.el-table__body tr.own-result-row > td.el-table__cell) {
    background-color: #eef7f5;
  }

  :deep(.el-table__body tr.own-result-row > td.el-table__cell:first-child) {
    box-shadow: inset 3px 0 0 #0f766e;
  }

  :deep(.el-table__body tr.top-rank-one > td.el-table__cell:first-child) { box-shadow: inset 3px 0 0 #b78a2e; }
  :deep(.el-table__body tr.top-rank-two > td.el-table__cell:first-child) { box-shadow: inset 3px 0 0 #91a2af; }
  :deep(.el-table__body tr.top-rank-three > td.el-table__cell:first-child) { box-shadow: inset 3px 0 0 #b47d5d; }
}

.rank-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  padding: 4px 11px;
  border-radius: 99px;
  font-size: 12px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;

  &::before { width: 5px; height: 5px; content: ''; border-radius: 50%; background: currentColor; opacity: .7; }

  &.is-rank-1 {
    color: #7a4f0a;
    background: linear-gradient(135deg, #fae9b9, #fff7dc);
    border: 1px solid #d8b45c;
    box-shadow: inset 0 1px 0 rgb(255 255 255 / 70%);
  }

  &.is-rank-2 {
    color: #425666;
    background: linear-gradient(135deg, #e6edf2, #f8fafb);
    border: 1px solid #c4d1dc;
  }

  &.is-rank-3 {
    color: #7c4525;
    background: linear-gradient(135deg, #f3decf, #fcf5ef);
    border: 1px solid #dbb9a2;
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
  font-weight: 600;
  color: #1f2a30;
}

.score-cell {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-variant-numeric: tabular-nums;
  strong {
    font-size: 16px;
    font-weight: 700;
    color: #1f2a30;
  }
  span {
    font-size: 12px;
    color: #5f7078;
  }
}

.score-empty {
  color: #98a6ad;
}
</style>
