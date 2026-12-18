<template>
  <el-button type="primary" link @click="open">
    {{ canScore ? '本场录分' : status === 3 ? '场次成绩' : '参赛名单' }}
  </el-button>
  <el-dialog v-model="visible" :title="title || '本场参赛名单'" width="min(780px, 94vw)" append-to-body destroy-on-close>
    <div v-if="canScore" class="mb-10">
      <el-tag type="info" effect="plain">保存本场成绩后，系统将自动计算本场名次并同步更新项目总成绩（未发布，需在成绩管理中发布）</el-tag>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe max-height="420">
      <el-table-column prop="laneNo" label="道次/序号" width="90" align="center" />
      <el-table-column prop="displayName" label="参赛者 / 队伍" min-width="140" />
      <el-table-column prop="college" label="学院" min-width="120" show-overflow-tooltip />
      <el-table-column label="状态" width="120">
        <template #default="{ row }">
          <el-select v-if="canScore" v-model="row.resultStatus" size="small">
            <el-option v-for="(label, val) in statusNames" :key="val" :label="label" :value="val" />
          </el-select>
          <span v-else>{{ statusNames[row.resultStatus] || '正常' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="本场成绩" width="140">
        <template #default="{ row }">
          <el-input-number v-if="canScore" v-model="row.score" :disabled="row.resultStatus !== 'NORMAL'"
            :precision="2" :step="0.1" :min="0" size="small" style="width: 115px" />
          <span v-else>{{ row.score != null ? row.score : '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="成绩说明 / 备注" min-width="140">
        <template #default="{ row }">
          <el-input v-if="canScore" v-model="row.scoreText" size="small" placeholder="可选" maxlength="100" />
          <span v-else>{{ row.scoreText || row.remark || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="ranking" label="本场名次" width="88" align="center">
        <template #default="{ row }">{{ row.ranking != null ? `第${row.ranking}名` : '—' }}</template>
      </el-table-column>
      <template #empty>
        <el-empty :image-size="60" :description="failed ? '加载失败，请重试' : '暂无参赛名单'" />
      </template>
    </el-table>
    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button v-if="canScore && rows.length" type="primary" :loading="saving" @click="submitScores">
        保存并同步总成绩
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { get, put } from '@/utils/request'

const props = defineProps<{
  scheduleId: number
  title?: string
  status: number
  canScore: boolean
}>()
const emit = defineEmits<{ saved: [] }>()

type ParticipantRow = {
  userId: number
  displayName: string
  college?: string
  laneNo: number
  score: number | null
  scoreText?: string
  ranking?: number | null
  resultStatus: string
  remark?: string
}

const statusNames: Record<string, string> = { NORMAL: '正常', DNS: '未出赛', DNF: '未完成', DSQ: '取消资格' }
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const failed = ref(false)
const rows = ref<ParticipantRow[]>([])

async function open() {
  visible.value = true
  await load()
}

async function load() {
  loading.value = true
  failed.value = false
  try {
    const { data } = await get<ParticipantRow[]>(`/schedules/${props.scheduleId}/participants`)
    rows.value = (data || []).map(row => ({
      ...row,
      score: row.score ?? null,
      resultStatus: row.resultStatus || 'NORMAL'
    }))
  } catch {
    failed.value = true
    rows.value = []
  } finally {
    loading.value = false
  }
}

async function submitScores() {
  if (saving.value) return
  for (const row of rows.value) {
    if (row.resultStatus === 'NORMAL' && (row.score == null || Number.isNaN(Number(row.score)))) {
      ElMessage.warning(`请填写 ${row.displayName} 的本场成绩，或将其状态设为未出赛/未完成`)
      return
    }
  }
  saving.value = true
  try {
    await put(`/schedules/${props.scheduleId}/participant-scores`, rows.value.map(row => ({
      userId: row.userId,
      score: row.resultStatus === 'NORMAL' ? row.score : null,
      scoreText: row.scoreText || null,
      resultStatus: row.resultStatus,
      remark: row.remark || null
    })))
    ElMessage.success('本场成绩已保存并同步至项目总成绩')
    await load()
    emit('saved')
  } finally {
    saving.value = false
  }
}
</script>
