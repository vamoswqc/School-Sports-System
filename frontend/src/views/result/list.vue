<template>
  <div :class="isEmbedded ? 'management-page embedded-pane' : 'page-container management-page'">
    <el-card shadow="never" :class="isEmbedded ? 'embedded-card' : 'management-panel'">
      <el-tabs v-if="userStore.isProjectResponsible" v-model="activeTab" class="mb-10" @tab-change="onTabChange">
        <el-tab-pane label="项目总成绩" name="scores" />
        <el-tab-pane label="对抗场次比分" name="matches" />
      </el-tabs>

      <template v-if="activeTab === 'scores'">
      <div v-if="isEmbedded && sportItemOptions.length" class="assigned-quick-bar">
        <span class="assigned-quick-label">本赛事项目</span>
        <div class="assigned-quick-list">
          <button type="button" class="assigned-quick-chip" :class="{ 'is-active': !queryParams.sportItemId }"
            @click="selectEmbeddedProject(null)">
            <span class="chip-title">全部项目</span>
          </button>
          <button v-for="project in sportItemOptions" :key="project.id" type="button" class="assigned-quick-chip"
            :class="{ 'is-active': queryParams.sportItemId === project.id }"
            @click="selectEmbeddedProject(project.id)">
            <span class="chip-title">{{ project.name }}</span>
          </button>
        </div>
      </div>

      <div v-else-if="!isEmbedded && userStore.isProjectResponsible && userStore.assignedProjects.length" class="assigned-quick-bar">
        <span class="assigned-quick-label">我负责的项目</span>
        <div class="assigned-quick-list">
          <button v-for="project in userStore.assignedProjects" :key="project.id" type="button"
            class="assigned-quick-chip"
            :class="{ 'is-active': queryParams.eventId === project.eventId && queryParams.sportItemId === project.id }"
            @click="selectAssignedProject(project)">
            <span class="chip-title">{{ project.name }}</span>
            <span class="chip-event">{{ project.eventName }}</span>
            <el-tag size="small" :type="assignedProjectProgress(project).type">
              {{ assignedProjectProgress(project).label }}
            </el-tag>
          </button>
        </div>
      </div>

      <!-- 搜索表单 -->
      <el-form :inline="true" class="search-form" @submit.prevent="search">
        <el-form-item v-if="!isEmbedded" label="赛事">
          <el-select v-model="queryParams.eventId" class="result-event-filter" placeholder="全部赛事"
            clearable filterable @change="changeQueryEvent">
            <el-option v-for="item in eventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目">
          <el-select v-model="queryParams.sportItemId" class="result-item-filter"
            :placeholder="queryParams.eventId ? '全部项目' : '请先选择赛事'"
            :disabled="!queryParams.eventId" :loading="loadingProjects" clearable filterable>
            <el-option v-for="item in sportItemOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="userStore.isStaff" label="发布状态">
          <el-select v-model="queryParams.published" class="result-status-filter" placeholder="全部状态" clearable>
            <el-option label="已发布" :value="true" />
            <el-option label="成绩未发布" :value="false" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" native-type="submit" :loading="loading">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- 操作按钮 -->
      <div class="mb-10">
        <el-button v-if="userStore.isProjectResponsible" type="primary" :disabled="!managedProjects.length" @click="handleAdd">
          <el-icon><Plus /></el-icon>录入成绩
        </el-button>
        <el-button type="success" @click="handleExport">
          <el-icon><Download /></el-icon>导出成绩
        </el-button>
        <el-button v-if="userStore.isProjectResponsible" type="warning" :disabled="!managedProjects.length" @click="handleImport">
          <el-icon><Upload /></el-icon>导入成绩
        </el-button>
        <el-button v-if="canSyncSelectedProject" type="primary" plain :loading="syncingMatches" @click="syncFromMatches()">
          从对抗比分汇总成绩
        </el-button>
        <el-button v-if="userStore.isProjectResponsible" type="primary" :disabled="!canPublishSelectedProject"
          @click="openPublication">发布成绩</el-button>
        <el-button @click="router.push({ name: 'SchoolRecordManagement' })">校纪录管理</el-button>
      </div>

      <!-- 数据表格 -->
      <el-table :data="tableData" v-loading="loading" class="management-table">
        <el-table-column label="参赛者 / 队伍" min-width="150">
          <template #default="{ row }">
            <strong>{{ row.teamName || row.userName || '—' }}</strong>
            <div v-if="row.teamName && row.userName && row.teamName !== row.userName" class="result-row-name">
              {{ row.userName }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="成绩" width="130">
          <template #default="{ row }">
            <span v-if="row.resultStatus && row.resultStatus !== 'NORMAL'">{{ statusNames[row.resultStatus] }}</span>
            <strong v-else-if="row.score != null">{{ row.score }}{{ row.unit ? ' ' + row.unit : '' }}</strong>
            <span v-else>{{ row.scoreText || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="ranking" label="名次" width="80">
          <template #default="{ row }">
            <el-tag v-if="row.ranking === 1" type="warning">🥇 第1名</el-tag>
            <el-tag v-else-if="row.ranking === 2" type="info">🥈 第2名</el-tag>
            <el-tag v-else-if="row.ranking === 3" type="danger">🥉 第3名</el-tag>
            <span v-else>{{ row.ranking == null ? '—' : '第' + row.ranking + '名' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="发布状态" width="115">
          <template #default="{ row }">
            <el-tag :type="row.published ? 'success' : 'warning'">{{ row.published ? '已发布' : '成绩未发布' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sportItemName" label="运动项目" min-width="132" />
        <el-table-column prop="isWin" label="胜负" width="80">
          <template #default="{ row }">
            <el-tag v-if="row.isWin === 1" type="success">胜</el-tag>
            <el-tag v-else-if="row.isWin === 0" type="danger">负</el-tag>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column prop="eventName" label="赛事名称" min-width="150" show-overflow-tooltip />
        <el-table-column prop="scoreText" label="成绩说明 / 比分" min-width="150" show-overflow-tooltip />
        <el-table-column prop="points" label="积分" width="80" />
        <el-table-column prop="studentNo" label="学号" width="120" />
        <el-table-column prop="recorderName" label="记录人" width="100" />
        <el-table-column prop="recordTime" label="记录时间" width="160" />
        <el-table-column prop="id" label="编号" width="72" />
        <el-table-column v-if="userStore.isProjectResponsible || userStore.isEventOrganizer" label="操作"
          :width="userStore.isProjectResponsible ? 185 : 108" fixed="right">
          <template #default="{ row }">
            <template v-if="userStore.managesProject(row.sportItemId)">
              <el-button type="primary" link @click="handleEdit(row)">编辑</el-button>
              <el-button v-if="!row.published" type="danger" link @click="handleDelete(row)">删除</el-button>
              <el-button v-if="canSubmitRecord(row)" type="primary" link @click="submitRecord(row)">提报校纪录</el-button>
            </template>
            <el-button v-else-if="userStore.isEventOrganizer && row.published" type="warning" link
              @click="withdrawPublication(row)">撤回发布</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 分页 -->
      <el-pagination
        class="mt-20"
        v-model:current-page="queryParams.current"
        v-model:page-size="queryParams.size"
        :page-sizes="[10, 20, 50, 100]"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="loadData"
        @current-change="loadData"
      />
      </template>

      <template v-else-if="activeTab === 'matches'">
        <el-form :inline="true" class="search-form" @submit.prevent="searchMatchScores">
          <el-form-item label="赛事">
            <el-select v-model="matchQuery.eventId" class="result-event-filter" placeholder="全部负责赛事"
              clearable filterable @change="onMatchEventChange">
              <el-option v-for="item in managedEventOptions" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="我负责的对抗项目">
            <el-select v-model="matchQuery.sportItemId" class="result-item-filter" placeholder="全部负责项目"
              clearable filterable>
              <el-option v-for="item in matchItemOptions" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="场次状态">
            <el-select v-model="matchQuery.status" class="result-status-filter" placeholder="全部状态" clearable>
              <el-option label="未开始" :value="1" />
              <el-option label="进行中" :value="2" />
              <el-option label="已结束" :value="3" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" native-type="submit" :loading="matchLoading">查询</el-button>
            <el-button @click="resetMatchScores">重置</el-button>
          </el-form-item>
        </el-form>
        <div class="mb-10">
          <el-button type="primary" plain :disabled="!matchQuery.eventId || !matchQuery.sportItemId"
            :loading="syncingMatches" @click="syncFromMatches(matchQuery.eventId, matchQuery.sportItemId)">
            汇总生成本项目总成绩
          </el-button>
        </div>
        <div v-loading="matchLoading">
          <div v-if="matchRows.length" class="vs-match-grid">
            <article v-for="row in matchRows" :key="row.id" class="vs-match-card">
              <header class="vs-match-head">
                <div>
                  <strong>{{ row.sportItemName }}</strong>
                  <span class="management-meta">{{ [row.roundName, row.groupNo].filter(Boolean).join(' · ') }}</span>
                </div>
                <el-tag size="small" :type="row.status === 3 ? 'success' : row.status === 2 ? 'primary' : 'info'" round>
                  {{ row.statusName }}
                </el-tag>
              </header>
              <div class="vs-board">
                <div class="vs-side" :class="{ 'is-winner': row.winnerId && row.winnerId === row.player1Id }">
                  <span class="vs-name">{{ row.player1Name || '待定' }}</span>
                  <el-tag v-if="row.winnerId && row.winnerId === row.player1Id" size="small" type="success" effect="plain">胜</el-tag>
                </div>
                <div class="vs-score-box">
                  <strong>{{ row.score1 ?? '-' }} : {{ row.score2 ?? '-' }}</strong>
                </div>
                <div class="vs-side is-right" :class="{ 'is-winner': row.winnerId && row.winnerId === row.player2Id }">
                  <el-tag v-if="row.winnerId && row.winnerId === row.player2Id" size="small" type="success" effect="plain">胜</el-tag>
                  <span class="vs-name">{{ row.player2Name || '待定' }}</span>
                </div>
              </div>
              <div class="vs-meta">
                <span v-if="row.matchTime">{{ row.matchTime }}</span>
                <span>{{ row.location || '场地待定' }}</span>
                <span v-if="row.winnerName">胜者：{{ row.winnerName }}</span>
              </div>
              <footer class="vs-footer">
                <el-button v-if="canScoreMatch(row)" type="primary" link @click="openMatchScoreDialog(row)">
                  {{ row.score1 != null && row.score2 != null ? '修改比分' : '录入比分' }}
                </el-button>
                <span v-else class="management-meta">{{ row.eventStatus === 2 ? '待赛事开赛' : '待发布对阵' }}</span>
              </footer>
            </article>
          </div>
          <el-empty v-else-if="!matchLoading" :image-size="70" description="暂无负责项目的对阵场次" />
        </div>
        <el-pagination
          class="mt-20"
          v-model:current-page="matchQuery.current"
          v-model:page-size="matchQuery.size"
          :page-sizes="[10, 20, 50, 100]"
          :total="matchTotal"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="loadMatchScores"
          @current-change="loadMatchScores"
        />
      </template>
    </el-card>

    <el-dialog v-model="matchScoreDialogVisible" title="录入对阵比分" width="460px" destroy-on-close>
      <el-form v-if="editingMatch" label-width="90px">
        <el-form-item label="对阵双方">
          <strong>{{ editingMatch.player1Name }} 对 {{ editingMatch.player2Name }}</strong>
        </el-form-item>
        <el-form-item label="场次信息">
          <span>{{ [editingMatch.sportItemName, editingMatch.roundName, editingMatch.location].filter(Boolean).join(' · ') }}</span>
        </el-form-item>
        <el-form-item label="比分">
          <el-input-number v-model="matchScoreForm.score1" :min="0" :max="999" />
          <span style="margin: 0 8px">:</span>
          <el-input-number v-model="matchScoreForm.score2" :min="0" :max="999" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="matchScoreForm.remark" type="textarea" :rows="2" placeholder="可选备注" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="matchScoreDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="matchScoreSaving" @click="submitMatchScore">保存比分</el-button>
      </template>
    </el-dialog>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="600px" destroy-on-close>
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="100px">
        <el-form-item label="赛事" prop="eventId">
          <el-select v-model="formData.eventId" :disabled="!!editingId" placeholder="请选择" filterable @change="onEventChange">
            <el-option v-for="item in managedEventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目" prop="sportItemId">
          <el-select v-model="formData.sportItemId" :disabled="!!editingId" placeholder="请选择" filterable @change="onSportItemChange">
            <el-option v-for="item in formSportItemOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="参赛者" prop="userId">
          <el-select v-model="formData.userId" :disabled="!!editingId" placeholder="请选择" filterable>
            <el-option v-for="item in participantOptions" :key="item.userId" :label="(item.teamName || item.realName || item.username)" :value="item.userId" />
          </el-select>
        </el-form-item>
        <el-form-item label="成绩类型">
          <el-tag type="info">{{ resultTypeName }}</el-tag>
          <span class="form-tip">由所属项目决定</span>
        </el-form-item>
        <el-form-item label="成绩状态">
          <el-select v-model="formData.resultStatus">
            <el-option v-for="(label, value) in statusNames" :key="value" :label="label" :value="value" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="formData.resultType === 'WIN_LOSS' && formData.resultStatus === 'NORMAL'" label="胜负" prop="isWin">
          <el-radio-group :model-value="formData.isWin ?? undefined" @update:model-value="value => formData.isWin = Number(value)">
            <el-radio :value="1">胜</el-radio>
            <el-radio :value="0">负</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="formData.resultStatus === 'NORMAL'" :label="scoreLabel" prop="score">
          <el-input-number v-model="formData.score" :precision="2" :step="0.1" />
        </el-form-item>
        <el-form-item label="成绩说明" prop="scoreText">
          <el-input v-model="formData.scoreText" placeholder="如 3:1、11:9,11:7" style="width: 220px" />
        </el-form-item>
        <el-form-item label="单位" prop="unit">
          <el-input v-model="formData.unit" placeholder="如：秒、米、分" style="width: 150px" />
        </el-form-item>
        <el-form-item label="名次" prop="ranking">
          <el-input-number v-model="formData.ranking" :min="1" :max="100" disabled />
          <span class="form-tip">保存后按项目规则自动计算</span>
        </el-form-item>
        <el-form-item label="积分" prop="points">
          <el-input-number v-model="formData.points" :min="0" :max="100" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="formData.remark" type="textarea" :rows="2" placeholder="请输入备注" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="publicationVisible" title="发布项目成绩" width="min(780px, 94vw)"
      :close-on-click-modal="false" :show-close="!savingPublication">
      <div v-if="publicationScope" class="publication-heading">
        <strong>{{ publicationScope.eventName }} · {{ publicationScope.sportItemName }}</strong>
        <el-tag v-if="publication?.leaderboard.total" :type="allPublished ? 'success' : 'warning'">
          {{ allPublished ? '已发布' : publishedCount ? '部分已发布' : '成绩未发布' }}
        </el-tag>
      </div>
      <LeaderboardTable :rows="publication?.leaderboard.records ?? []" :loading="loadingPublication"
        :empty-text="publicationFailed ? '预览加载失败' : '该项目暂无成绩'" />
      <el-pagination v-if="publication && publication.leaderboard.total > publicationPageSize" class="mt-20"
        :current-page="publication.leaderboard.current" :page-size="publicationPageSize"
        :total="publication.leaderboard.total" layout="total, prev, pager, next" @current-change="loadPublication" />
      <template #footer>
        <el-button :disabled="savingPublication" @click="publicationVisible = false">关闭</el-button>
        <el-button v-if="publicationFailed" @click="loadPublication()">重试</el-button>
        <el-button v-if="publishedCount > 0" :disabled="loadingPublication" :loading="savingPublication"
          @click="changePublication(false)">撤回发布</el-button>
        <el-button v-if="publication?.leaderboard.total && !allPublished" type="primary" :disabled="loadingPublication"
          :loading="savingPublication" @click="changePublication(true)">确认发布成绩</el-button>
      </template>
    </el-dialog>

    <!-- 导入弹窗 -->
    <el-dialog v-model="importDialogVisible" title="按项目导入成绩" width="min(620px, 94vw)" destroy-on-close>
      <el-form label-width="96px">
        <el-form-item label="赛事" required>
          <el-select v-model="importEventId" placeholder="请选择负责赛事" filterable style="width: 100%" @change="onImportEventChange">
            <el-option v-for="item in managedEventOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="运动项目" required>
          <el-select v-model="importSportItemId" :disabled="!importEventId" placeholder="请选择负责的运动项目" filterable style="width: 100%"
            @change="importSummary = null">
            <el-option v-for="item in importProjectOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="selectedImportProject" label="计分规则">
          <div class="import-rule-box">
            <div class="import-rule-tags">
              <el-tag size="small" type="primary">{{ scoreModeLabel(selectedImportProject.scoreType, selectedImportProject.scoreUnit) }}</el-tag>
              <el-tag size="small" type="info">{{ selectedImportProject.participationMode === 'TEAM' ? '团队项目（按队伍与队长匹配）' : '个人项目（按学号匹配）' }}</el-tag>
            </div>
            <p class="import-rule-tip">{{ importRuleDescription }}</p>
          </div>
        </el-form-item>
        <el-form-item label="导入模板">
          <el-button type="primary" plain :disabled="!importEventId || !importSportItemId" :loading="templateDownloading"
            @click="downloadTemplate">
            <el-icon><Download /></el-icon>下载本项目成绩模板（含参赛名单）
          </el-button>
        </el-form-item>
        <el-form-item label="上传文件" required>
          <el-upload
            ref="uploadRef"
            :auto-upload="false"
            :limit="1"
            accept=".xlsx,.xls"
            :on-change="handleFileChange"
            :on-remove="() => { importFile = null }"
          >
            <el-button type="primary">选择Excel文件</el-button>
            <template #tip>
              <div class="el-upload__tip">请上传填写完成的项目模板文件（xlsx/xls）；未填写成绩的空白行会自动跳过，导入后为「成绩未发布」状态。</div>
            </template>
          </el-upload>
        </el-form-item>
      </el-form>
      <div v-if="importSummary" class="import-summary">
        <el-alert
          :type="importSummary.fail > 0 ? 'warning' : 'success'"
          :closable="false"
          show-icon
          :title="`导入统计：新增 ${importSummary.created ?? 0} 条，更新 ${importSummary.updated ?? 0} 条，跳过空白 ${importSummary.skipped ?? 0} 行，失败 ${importSummary.fail ?? 0} 行`"
        />
        <el-table v-if="importSummary.errors?.length" :data="importSummary.errors" size="small" border class="mt-10" max-height="200">
          <el-table-column prop="row" label="行号" width="68" />
          <el-table-column prop="studentNo" label="学号 / 队伍" min-width="120" show-overflow-tooltip />
          <el-table-column prop="name" label="姓名" width="90" show-overflow-tooltip />
          <el-table-column prop="message" label="失败原因" min-width="200" />
        </el-table>
      </div>
      <template #footer>
        <el-button @click="importDialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="importLoading" :disabled="!importEventId || !importSportItemId || !importFile"
          @click="submitImport">确定导入</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, FormInstance, FormRules, UploadInstance } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { get, post, put, del } from '@/utils/request'
import service from '@/utils/request'
import LeaderboardTable, { type LeaderboardRow } from './LeaderboardTable.vue'
import type { AssignedProject } from '@/types/auth'
import { assignedProjectProgress, scoreModeLabel } from '@/utils/projectStatus'

const props = defineProps<{ embeddedEventId?: number }>()
const isEmbedded = computed(() => !!props.embeddedEventId)

const userStore = useUserStore()
const route = useRoute()
const router = useRouter()
const activeTab = ref<'scores' | 'matches'>('scores')
const syncingMatches = ref(false)
const matchLoading = ref(false)
const matchRows = ref<any[]>([])
const matchTotal = ref(0)
const matchQuery = reactive({
  current: 1,
  size: 10,
  eventId: null as number | null,
  sportItemId: null as number | null,
  scheduleId: null as number | null,
  status: null as number | null
})
const matchScoreDialogVisible = ref(false)
const matchScoreSaving = ref(false)
const editingMatch = ref<any>(null)
const matchScoreForm = reactive({ score1: 0 as number | null, score2: 0 as number | null, remark: '' })
const statusNames: Record<string, string> = { NORMAL: '正常', DNS: '未出赛', DNF: '未完成', DSQ: '取消资格' }
const loading = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
const eventOptions = ref<any[]>([])
const entryProjects = ref<any[]>([])
const sportItemOptions = ref<any[]>([])
const loadingProjects = ref(false)

const queryParams = reactive({
  current: 1,
  size: 10,
  eventId: null as number | null,
  sportItemId: null as number | null,
  published: undefined as boolean | undefined
})
let listRequest = 0

interface PublicationScope {
  eventId: number
  sportItemId: number
  eventName: string
  sportItemName: string
}

interface PublicationPreview {
  publishedCount: number
  leaderboard: { records: LeaderboardRow[]; total: number; current: number }
}

const publicationVisible = ref(false)
const publicationScope = ref<PublicationScope>()
const publication = ref<PublicationPreview>()
const loadingPublication = ref(false)
const savingPublication = ref(false)
const publicationFailed = ref(false)
const publicationPageSize = 20
const publishedCount = computed(() => publication.value?.publishedCount ?? 0)
const allPublished = computed(() => publishedCount.value > 0 && publishedCount.value === publication.value?.leaderboard.total)
let previewRequest = 0

const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)

const formSportItemOptions = ref<any[]>([])
const participantOptions = ref<any[]>([])

const formData = reactive({
  eventId: null as number | null,
  sportItemId: null as number | null,
  userId: null as number | null,
  score: 0,
  resultStatus: 'NORMAL',
  unit: '',
  resultType: 'SCORE',
  scoreText: '',
  isWin: null as number | null,
  ranking: 1,
  points: 0,
  remark: ''
})

const resultTypeName = computed(() => {
  const map: Record<string, string> = {
    TIME: '计时（按项目单位）',
    DISTANCE: '计距（越大越好）',
    SCORE: '计分 / 计数（按项目排序）',
    WIN_LOSS: '胜负（对抗项目）'
  }
  return map[formData.resultType] || formData.resultType || '未设置'
})

const scoreLabel = computed(() => {
  const map: Record<string, string> = {
    TIME: '用时',
    DISTANCE: '距离',
    SCORE: '得分 / 次数',
    WIN_LOSS: '胜局/得分'
  }
  return map[formData.resultType] || '成绩'
})

const rules: FormRules = {
  eventId: [{ required: true, message: '请选择赛事', trigger: 'change' }],
  sportItemId: [{ required: true, message: '请选择运动项目', trigger: 'change' }],
  userId: [{ required: true, message: '请选择参赛者', trigger: 'change' }],
  score: [{ required: true, message: '请输入成绩', trigger: 'blur' }]
}

const importDialogVisible = ref(false)
const importLoading = ref(false)
const templateDownloading = ref(false)
const importEventId = ref<number | null>(null)
const importSportItemId = ref<number | null>(null)
const uploadRef = ref<UploadInstance>()
const importFile = ref<File | null>(null)
const importSummary = ref<{
  total?: number
  success?: number
  created?: number
  updated?: number
  skipped?: number
  fail: number
  errors?: { row: number; studentNo?: string; name?: string; message: string }[]
} | null>(null)

const managedProjects = computed(() => entryProjects.value.filter(p => userStore.managesProject(p.id)))
const managedEventOptions = computed(() => Array.from(new Map(managedProjects.value.map(p => [p.eventId, {
  id: p.eventId, name: p.eventName
}])).values()))
const importProjectOptions = computed(() => managedProjects.value.filter(p => p.eventId === importEventId.value))
const selectedImportProject = computed(() => importProjectOptions.value.find(p => p.id === importSportItemId.value))
const importRuleDescription = computed(() => {
  const project = selectedImportProject.value
  if (!project) return ''
  switch ((project.scoreType || '').toUpperCase()) {
    case 'TIME':
      return `计时项目：直接填写数值（如 11.85）或分秒格式（如 1:25.30，系统自动换算为秒并保留原始展示），用时越短名次越靠前。`
    case 'DISTANCE':
      return `计距项目：填写有效成绩数值（如 6.45 ${project.scoreUnit || '米'}），数值越大名次越靠前；缺席/取消资格可在状态列填 DNS/DNF/DSQ。`
    case 'WIN_LOSS':
      return `胜负对抗项目：在「胜负」列填写 胜 或 负，并可填写得分/胜局与比分说明（如 2:1）；亦可直接使用「从对抗比分汇总成绩」。`
    default:
      return `计分/计数项目：填写有效得分或次数（如 92 ${project.scoreUnit || '分'}），保存后按项目排序规则自动重算名次。`
  }
})
const matchItemOptions = computed(() => managedProjects.value.filter(p =>
  (!matchQuery.eventId || p.eventId === matchQuery.eventId) && p.scoreType === 'WIN_LOSS'
))
const canSyncSelectedProject = computed(() => {
  if (!userStore.isProjectResponsible || !queryParams.eventId || !queryParams.sportItemId) return false
  if (!userStore.managesProject(queryParams.sportItemId)) return false
  const project = entryProjects.value.find(p => p.id === queryParams.sportItemId)
  if (!project) return false
  return project.scoreType === 'WIN_LOSS' || project.competitionFormat === 'KNOCKOUT' || project.competitionFormat === 'ROUND_ROBIN'
})
const canPublishSelectedProject = computed(() =>
  userStore.isProjectResponsible
  && !!queryParams.eventId
  && !!queryParams.sportItemId
  && userStore.managesProject(queryParams.sportItemId)
)

function readRouteId(val: unknown) {
  const n = typeof val === 'string' ? Number(val) : NaN
  return Number.isSafeInteger(n) && n > 0 ? n : null
}

function applyScoreRouteFilters(query: typeof route.query) {
  const eventId = readRouteId(query.eventId)
  const sportItemId = readRouteId(query.sportItemId)
  if (eventId) {
    queryParams.eventId = eventId
    sportItemOptions.value = entryProjects.value.filter(project => project.eventId === eventId)
    queryParams.sportItemId = sportItemId && sportItemOptions.value.some(p => p.id === sportItemId) ? sportItemId : null
  }
}

onMounted(async () => {
  await loadEventOptions()
  if (isEmbedded.value && props.embeddedEventId) {
    queryParams.eventId = props.embeddedEventId
    sportItemOptions.value = entryProjects.value.filter(project => project.eventId === props.embeddedEventId)
    void loadData()
    return
  }
  if (userStore.isProjectResponsible && route.query.tab === 'matches') {
    activeTab.value = 'matches'
    matchQuery.eventId = readRouteId(route.query.eventId)
    matchQuery.sportItemId = readRouteId(route.query.sportItemId)
    matchQuery.scheduleId = readRouteId(route.query.scheduleId)
    void loadMatchScores()
  } else {
    applyScoreRouteFilters(route.query)
    void loadData()
  }
})

watch(() => props.embeddedEventId, id => {
  if (!id) return
  queryParams.eventId = id
  queryParams.sportItemId = null
  sportItemOptions.value = entryProjects.value.filter(project => project.eventId === id)
  queryParams.current = 1
  void loadData()
})

watch(() => route.query, query => {
  if (isEmbedded.value || route.name !== 'Results' || !userStore.isProjectResponsible) return
  if (query.tab === 'matches') {
    activeTab.value = 'matches'
    matchQuery.eventId = readRouteId(query.eventId)
    matchQuery.sportItemId = readRouteId(query.sportItemId)
    matchQuery.scheduleId = readRouteId(query.scheduleId)
    void loadMatchScores()
  } else if (query.eventId || query.sportItemId) {
    activeTab.value = 'scores'
    applyScoreRouteFilters(query)
    queryParams.current = 1
    void loadData()
  }
})

function selectEmbeddedProject(sportItemId: number | null) {
  queryParams.sportItemId = sportItemId
  search()
}

function selectAssignedProject(project: AssignedProject) {
  activeTab.value = 'scores'
  queryParams.eventId = project.eventId
  sportItemOptions.value = entryProjects.value.filter(item => item.eventId === project.eventId)
  queryParams.sportItemId = project.id
  search()
}

function onTabChange(tab: string | number) {
  if (tab === 'matches') {
    void loadMatchScores()
  } else {
    void loadData()
  }
}

function onMatchEventChange() {
  matchQuery.sportItemId = null
  matchQuery.scheduleId = null
  searchMatchScores()
}

function searchMatchScores() {
  matchQuery.current = 1
  void loadMatchScores()
}

function resetMatchScores() {
  matchQuery.eventId = null
  matchQuery.sportItemId = null
  matchQuery.scheduleId = null
  matchQuery.status = null
  searchMatchScores()
}

function canScoreMatch(row: any) {
  return row.status !== 4 && row.matchesPublished !== false && (row.eventStatus === 3 || row.eventStatus === 4)
}

async function loadMatchScores() {
  matchLoading.value = true
  try {
    const res = await get('/matches', { ...matchQuery, onlyMine: true })
    if (res.code === 200) {
      matchRows.value = res.data.records || []
      matchTotal.value = res.data.total ?? 0
    }
  } finally {
    matchLoading.value = false
  }
}

function openMatchScoreDialog(row: any) {
  editingMatch.value = row
  matchScoreForm.score1 = row.score1 ?? 0
  matchScoreForm.score2 = row.score2 ?? 0
  matchScoreForm.remark = row.remark || ''
  matchScoreDialogVisible.value = true
}

async function submitMatchScore() {
  if (!editingMatch.value || matchScoreSaving.value) return
  if (matchScoreForm.score1 == null || matchScoreForm.score2 == null) {
    ElMessage.warning('请填写双方有效比分')
    return
  }
  matchScoreSaving.value = true
  try {
    await put(`/matches/${editingMatch.value.id}`, {
      ...editingMatch.value,
      score1: matchScoreForm.score1,
      score2: matchScoreForm.score2,
      remark: matchScoreForm.remark
    })
    ElMessage.success('比分已保存')
    matchScoreDialogVisible.value = false
    await loadMatchScores()
  } finally {
    matchScoreSaving.value = false
  }
}

async function syncFromMatches(eventId = queryParams.eventId, sportItemId = queryParams.sportItemId) {
  if (!eventId || !sportItemId || syncingMatches.value) return
  syncingMatches.value = true
  try {
    const res = await post<number>('/results/sync-from-matches', null, {
      params: { eventId, sportItemId }
    })
    ElMessage.success(`已汇总 ${res.data} 条参赛成绩至项目总成绩`)
    void userStore.fetchUserInfo()
    if (activeTab.value === 'scores') {
      await loadData()
    } else {
      activeTab.value = 'scores'
      queryParams.eventId = eventId
      queryParams.sportItemId = sportItemId
      await loadData()
    }
  } finally {
    syncingMatches.value = false
  }
}

async function loadEventOptions() {
  const res = await get('/results/entry-projects')
  if (res.code === 200) {
    entryProjects.value = res.data || []
    eventOptions.value = Array.from(new Map(entryProjects.value.map(project => [project.eventId, {
      id: project.eventId, name: project.eventName, status: project.eventStatus, endDate: project.endDate
    }])).values())
  }
}

async function loadData() {
  const request = ++listRequest
  loading.value = true
  try {
    const res = await get('/results', { ...queryParams })
    if (request === listRequest && res.code === 200) {
      tableData.value = res.data.records
      total.value = res.data.total
    }
  } catch {
    if (request === listRequest) {
      tableData.value = []
      total.value = 0
    }
  } finally {
    if (request === listRequest) loading.value = false
  }
}

async function changeQueryEvent() {
  queryParams.sportItemId = null
  await loadEventOptions()
  sportItemOptions.value = entryProjects.value.filter(project => project.eventId === queryParams.eventId)
}

function search() {
  queryParams.current = 1
  void loadData()
}

function resetQuery() {
  queryParams.published = undefined
  if (props.embeddedEventId) {
    queryParams.eventId = props.embeddedEventId
    queryParams.sportItemId = null
    sportItemOptions.value = entryProjects.value.filter(project => project.eventId === props.embeddedEventId)
    search()
    return
  }
  queryParams.eventId = null
  void changeQueryEvent()
  search()
}

async function handleAdd() {
  await loadEventOptions()
  if (!entryProjects.value.length) return
  editingId.value = null
  dialogTitle.value = '录入成绩'
  Object.assign(formData, {
    eventId: null, sportItemId: null, userId: null,
    score: 0, resultStatus: 'NORMAL', unit: '', resultType: 'SCORE', scoreText: '', isWin: null,
    ranking: 1, points: 0, remark: ''
  })
  formSportItemOptions.value = []
  participantOptions.value = []
  dialogVisible.value = true
}

async function handleEdit(row: any) {
  editingId.value = row.id
  dialogTitle.value = '编辑成绩'
  await onEventChange(row.eventId)
  await onSportItemChange(row.sportItemId)
  Object.assign(formData, row)
  formData.resultStatus = row.resultStatus || 'NORMAL'
  if (!formData.resultType) {
    const item = formSportItemOptions.value.find((x: any) => x.id === row.sportItemId)
    formData.resultType = item?.scoreType || 'SCORE'
  }
  dialogVisible.value = true
}

async function onEventChange(eventId: number) {
  formData.sportItemId = null
  formData.userId = null
  participantOptions.value = []
  await loadEventOptions()
  formSportItemOptions.value = entryProjects.value.filter(project => project.eventId === eventId && userStore.managesProject(project.id))
}

async function onSportItemChange(sportItemId: number) {
  formData.userId = null
  const item = formSportItemOptions.value.find((x: any) => x.id === sportItemId)
  if (item) {
    formData.resultType = item.scoreType || 'SCORE'
    formData.unit = item.scoreUnit || ''
    formData.isWin = null
    formData.scoreText = ''
  }
  if (sportItemId) {
    // 获取该项目已通过审核的报名人员
    const res = await get('/results/entry-participants', { sportItemId })
    if (res.code === 200) {
      participantOptions.value = res.data || []
    }
  } else {
    participantOptions.value = []
  }
}

async function handleSubmit() {
  if (!formRef.value || submitLoading.value) return
  await formRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    submitLoading.value = true
    try {
      if (editingId.value) {
        await put(`/results/${editingId.value}`, formData)
        ElMessage.success('更新成功')
      } else {
        await post('/results', formData)
        ElMessage.success('录入成功')
      }
      dialogVisible.value = false
      loadData()
      void userStore.fetchUserInfo()
    } finally {
      submitLoading.value = false
    }
  })
}

function openPublication() {
  const { eventId, sportItemId } = queryParams
  if (!eventId || !sportItemId) return
  publicationScope.value = {
    eventId, sportItemId,
    eventName: eventOptions.value.find(event => event.id === eventId)?.name || '赛事',
    sportItemName: sportItemOptions.value.find(item => item.id === sportItemId)?.name || '项目'
  }
  publication.value = undefined
  publicationVisible.value = true
  void loadPublication()
}

async function loadPublication(current = 1) {
  const scope = publicationScope.value
  if (!scope) return
  const request = ++previewRequest
  loadingPublication.value = true
  publicationFailed.value = false
  try {
    const { eventId, sportItemId } = scope
    const res = await get<PublicationPreview>('/results/publication', {
      eventId, sportItemId, current, size: publicationPageSize
    })
    if (request === previewRequest) publication.value = res.data
  } catch {
    if (request === previewRequest) {
      publicationFailed.value = true
      publication.value = undefined
    }
  } finally {
    if (request === previewRequest) loadingPublication.value = false
  }
}

async function changePublication(published: boolean) {
  const scope = publicationScope.value
  if (!scope || savingPublication.value || loadingPublication.value) return
  const label = published ? '发布' : '撤回发布'
  const message = published
    ? `确定发布「${scope.sportItemName}」的全部成绩？发布后学生即可查询成绩与排名。`
    : `确定撤回「${scope.sportItemName}」的成绩发布？撤回后学生端将显示“成绩未发布”。`
  savingPublication.value = true
  try {
    const confirmed = await ElMessageBox.confirm(message, label + '项目成绩', { type: 'warning' })
      .then(() => true, () => false)
    if (!confirmed) return
    const { eventId, sportItemId } = scope
    await put('/results/publication', null, { params: { eventId, sportItemId, published } })
    ElMessage.success(label + '成功')
    queryParams.current = 1
    await Promise.all([loadPublication(), loadData(), userStore.fetchUserInfo()])
  } catch {
    // 错误由全局请求提示处理
  } finally {
    savingPublication.value = false
  }
}

async function withdrawPublication(row: any) {
  const confirmed = await ElMessageBox.confirm(
    `确定撤回「${row.sportItemName || '本项目'}」的成绩发布？撤回后学生端将显示“成绩未发布”。`,
    '撤回项目成绩',
    { type: 'warning' }
  ).then(() => true, () => false)
  if (!confirmed) return
  await put('/results/publication', null, {
    params: { eventId: row.eventId, sportItemId: row.sportItemId, published: false }
  })
  ElMessage.success('已撤回发布')
  await loadData()
}

async function handleDelete(row: any) {
  await ElMessageBox.confirm('确定要删除该未发布的成绩记录吗？', '提示', { type: 'warning' })
  await del(`/results/${row.id}`)
  ElMessage.success('删除成功')
  await Promise.all([loadData(), userStore.fetchUserInfo()])
}

function canSubmitRecord(row: { published: boolean; resultStatus: string; score: number; sportItemName: string; eventId: number }) {
  const event = eventOptions.value.find(event => event.id === row.eventId)
  return row.published && row.resultStatus === 'NORMAL' && row.score > 0 && (!event || event.status === 4)
    && /^(男子|女子|混合)?(100米|跳远|铅球|4[×xX]100米接力|50米自由泳)$/.test(row.sportItemName.replace(/\s/g, ''))
}

async function submitRecord(row: { id: number; eventId: number; sportItemName: string }) {
  const date = eventOptions.value.find(event => event.id === row.eventId)?.endDate || ''
  try {
    const result = await ElMessageBox.prompt('请输入创纪录日期（YYYY-MM-DD），并核对原始成绩和项目组别。',
      '提报校纪录 · ' + row.sportItemName, {
        inputValue: date,
        inputPattern: /^\d{4}-\d{2}-\d{2}$/,
        inputErrorMessage: '请按 YYYY-MM-DD 格式输入日期',
        confirmButtonText: '提交'
      })
    await post('/school-records', { resultId: row.id, achievedOn: result.value })
    ElMessage.success('已提报，待赛事组织者核定')
  } catch {
    // 取消或请求错误无需额外提示
  }
}

async function downloadFile(url: string, params: any, fileName: string) {
  const resp: any = await service.get(url, { params, responseType: 'blob' })
  const blob = new Blob([resp.data], {
    type: resp.headers['content-type'] || 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
  })
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = fileName
  link.click()
  URL.revokeObjectURL(link.href)
}

async function handleExport() {
  if (!queryParams.eventId) {
    ElMessage.warning('请先选择赛事')
    return
  }
  await downloadFile('/results/export', { eventId: queryParams.eventId }, '成绩导出.xlsx')
}

async function handleImport() {
  await loadEventOptions()
  importFile.value = null
  importSummary.value = null
  uploadRef.value?.clearFiles()
  const preferred = (queryParams.sportItemId && managedProjects.value.find(p => p.id === queryParams.sportItemId))
    || (queryParams.eventId && managedProjects.value.find(p => p.eventId === queryParams.eventId))
    || managedProjects.value[0]
  importEventId.value = preferred?.eventId ?? null
  importSportItemId.value = preferred?.id ?? null
  importDialogVisible.value = true
}

function onImportEventChange(eventId: number) {
  importSummary.value = null
  const first = managedProjects.value.find(p => p.eventId === eventId)
  importSportItemId.value = first?.id ?? null
}

function handleFileChange(file: any) {
  importFile.value = file.raw
  importSummary.value = null
}

async function downloadTemplate() {
  if (!importEventId.value || !importSportItemId.value) {
    ElMessage.warning('请先选择赛事和运动项目')
    return
  }
  const project = selectedImportProject.value
  const fileName = project
    ? `${project.eventName}-${project.name}-成绩导入模板.xlsx`.replace(/[\\/:*?"<>|]/g, '_')
    : '成绩导入模板.xlsx'
  templateDownloading.value = true
  try {
    await downloadFile('/results/template', {
      eventId: importEventId.value,
      sportItemId: importSportItemId.value
    }, fileName)
  } finally {
    templateDownloading.value = false
  }
}

async function submitImport() {
  if (!importEventId.value || !importSportItemId.value) {
    ElMessage.warning('请选择赛事和运动项目')
    return
  }
  if (!importFile.value) {
    ElMessage.warning('请选择文件')
    return
  }

  importLoading.value = true
  try {
    const formData = new FormData()
    formData.append('file', importFile.value)
    formData.append('eventId', String(importEventId.value))
    formData.append('sportItemId', String(importSportItemId.value))

    const res = await post('/results/import', formData)
    const summary: any = res.data || {}
    importSummary.value = summary
    queryParams.eventId = importEventId.value
    sportItemOptions.value = entryProjects.value.filter(project => project.eventId === importEventId.value)
    queryParams.sportItemId = importSportItemId.value
    queryParams.current = 1
    await Promise.all([loadData(), userStore.fetchUserInfo()])
    if (!summary.fail) {
      ElMessage.success(
        `导入成功：新增 ${summary.created ?? 0} 条，更新 ${summary.updated ?? 0} 条（跳过空白 ${summary.skipped ?? 0} 行），当前为「成绩未发布」`
      )
      importDialogVisible.value = false
    } else {
      ElMessage.warning(`部分数据导入失败：成功 ${summary.success ?? 0} 条，失败 ${summary.fail ?? 0} 行，请查看下方明细`)
    }
  } finally {
    importLoading.value = false
  }
}
</script>

<style scoped>
.result-row-name {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.result-event-filter {
  width: min(245px, 45vw);
}

.result-item-filter {
  width: min(200px, 45vw);
}

.result-status-filter {
  width: 125px;
}

.publication-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  margin-bottom: 14px;
}

.assigned-quick-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  gap: 10px 14px;
  padding: 12px 14px;
  margin-bottom: 16px;
  border: 1px solid #dce9e4;
  border-radius: 10px;
  background: #f8fbfa;
}

.assigned-quick-label {
  font-size: 13px;
  font-weight: 600;
  color: #243b48;
  line-height: 28px;
  flex: none;
}

.assigned-quick-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  flex: 1;
}

.assigned-quick-chip {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 5px 10px;
  border: 1px solid #d7e5e0;
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  font-family: inherit;
  transition: border-color .15s, background-color .15s;

  &:hover {
    border-color: #6ab5a4;
    background: #f1f9f7;
  }

  &.is-active {
    border-color: #168578;
    background: #e9f6f3;
  }
}

.chip-title {
  font-size: 13px;
  font-weight: 600;
  color: #243b48;
}

.chip-event {
  font-size: 12px;
  color: #718890;
}

.import-rule-box {
  width: 100%;
  padding: 10px 12px;
  border: 1px solid #e4ecea;
  border-radius: 8px;
  background: #f8fbfa;
}

.import-rule-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 6px;
}

.import-rule-tip {
  margin: 0;
  font-size: 12px;
  line-height: 1.6;
  color: #5c737b;
}

.import-summary {
  margin-top: 8px;
}

.mt-10 {
  margin-top: 10px;
}

.embedded-card {
  border: 0;
  background: transparent;
}

.embedded-card :deep(> .el-card__body) {
  padding: 4px 0 0;
}

.vs-match-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 330px), 1fr));
  gap: 12px;
}

.vs-match-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 15px 17px;
  border: 1px solid var(--management-border, #e1ebea);
  border-radius: 12px;
  background: #fff;
}

.vs-match-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  strong { font-size: 14px; color: var(--management-ink, #243b48); margin-right: 6px; }
}

.vs-board {
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--management-soft, #f7faf9);
}

.vs-side {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: 14px;
  color: var(--management-ink, #243b48);
  &.is-right { justify-content: flex-end; text-align: right; }
  &.is-winner .vs-name { font-weight: 700; color: #168578; }
}

.vs-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.vs-score-box {
  padding: 4px 10px;
  border-radius: 8px;
  background: #fff;
  border: 1px solid var(--management-border, #e1ebea);
  font-variant-numeric: tabular-nums;
  strong { font-size: 16px; color: var(--management-ink, #243b48); }
}

.vs-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  font-size: 12px;
  color: var(--management-muted, #6c8088);
}

.vs-footer {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: auto;
  padding-top: 8px;
  border-top: 1px solid var(--management-border, #e1ebea);
}
</style>

<style scoped>
.form-tip {
  margin-left: 10px;
  color: #94a3b8;
  font-size: 12px;
}
</style>
