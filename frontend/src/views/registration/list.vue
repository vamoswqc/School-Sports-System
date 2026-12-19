<template>
  <PublicRosterView v-if="isPublicView" key="public-roster" />
  <div v-else :class="isEmbedded ? 'management-page embedded-pane' : 'page-container management-page'">
    <div v-if="isProjectView" class="project-registration-tabs-wrap">
      <el-tabs v-model="projectRange" class="project-registration-tabs" @tab-change="handleProjectRangeChange">
        <el-tab-pane :label="`当前负责项目（${currentOwnedOpenProjects.length}）`" name="current" />
        <el-tab-pane :label="`历史负责项目（${historicalOwnedOpenProjects.length}）`" name="history" />
      </el-tabs>
    </div>
    <component
      :is="isEmbedded ? 'div' : EventProjectSplitLayout"
      v-bind="isEmbedded ? {} : {
        events: splitEvents,
        loadingEvents: loadingEvents,
        selectedEventId: queryParams.eventId,
        projects: splitProjects,
        loadingProjects: loadingProjects,
        selectedProjectIds: selectedProjectIds,
        emptyProjectsText: isProjectView ? '该赛事下暂无负责项目' : '该赛事暂无运动项目'
      }"
      @select-event="handleSplitSelectEvent"
      @update:selected-project-ids="handleSplitProjectIdsChange"
    >
    <el-card shadow="never" :class="isEmbedded ? 'embedded-card' : 'management-panel reg-split-card'">
      <!-- 顶部即时搜索与操作栏 -->
      <div class="reg-top-bar">
        <div class="reg-search-wrap">
          <el-input v-model="keyword" class="reg-search-input" clearable
            placeholder="搜索姓名、学号、队名、学院或项目"
            @input="onKeywordInput" @clear="onKeywordClear" />
          <el-button v-if="hasActiveFilters" text type="primary" @click="resetQuery">清空筛选</el-button>
        </div>
        <div class="management-actions">
          <el-radio-group v-model="viewMode" size="small" aria-label="视图切换">
            <el-radio-button value="cards">卡片视图</el-radio-button>
            <el-radio-button value="table">表格视图</el-radio-button>
          </el-radio-group>
          <el-button v-if="canReviewAny && viewMode === 'cards' && reviewableRows.length" size="small" plain
            @click="toggleSelectAllReviewable">
            {{ selectedIds.length === reviewableRows.length ? '取消全选' : `全选可审 (${reviewableRows.length})` }}
          </el-button>
          <el-button v-if="canReviewAny" type="success" :disabled="!selectedIds.length" :loading="batchLoading"
            @click="approveSelected">批量通过<template v-if="selectedIds.length"> ({{ selectedIds.length }})</template></el-button>
          <el-button v-if="canReviewAny" type="danger" :disabled="!selectedIds.length" @click="handleReject()">批量拒绝</el-button>
          <el-button v-if="canExport" :disabled="!queryParams.eventId" :loading="exporting" @click="exportList">导出名单</el-button>
          <el-button v-if="userStore.isEventOrganizer && selectedMatchProject" type="primary" plain
            @click="router.push({ name: 'EventDetail', params: { id: queryParams.eventId }, query: { tab: 'matches', sportItemId: queryParams.sportItemId } })">
            查看对阵进度
          </el-button>
        </div>
      </div>

      <!-- 嵌入式单赛事工作台的项目快捷切换 -->
      <div v-if="isEmbedded && projectOptions.length" class="reg-browser-box">
        <div class="reg-browser-row">
          <span class="reg-browser-label">本赛事项目</span>
          <div class="reg-pill-list">
            <button type="button" class="reg-nav-pill is-item" :class="{ 'is-active': !queryParams.sportItemId }"
              @click="pickProject(null)">
              全部项目
            </button>
            <button v-for="item in projectOptions" :key="item.id" type="button" class="reg-nav-pill is-item"
              :class="{ 'is-active': queryParams.sportItemId === item.id }"
              @click="pickProject(item.id)">
              {{ item.name }}
            </button>
          </div>
        </div>
      </div>

      <div v-if="canFilterAllStatuses" class="management-results-bar mb-10 reg-status-tabbar">
        <el-tabs class="reg-status-tabs" :model-value="queryParams.status || 'ALL'" @tab-change="handleStatusTabChange">
          <el-tab-pane v-for="opt in visibleStatusFilters" :key="opt.value || 'ALL'" :label="opt.label" :name="opt.value || 'ALL'" />
        </el-tabs>
        <span class="management-meta">共 {{ total }} 条</span>
      </div>
      <el-alert v-if="collegeReviewNotice" class="mb-10" type="info" :closable="false" show-icon
        :title="collegeReviewNotice" />
      <div v-if="projectSummary" class="mb-10">
        <strong v-if="isPublicView">已确认参赛 {{ projectSummary.approved }}{{ summaryUnit }}</strong>
        <strong v-else>待审核 {{ projectSummary.pending }}{{ summaryUnit }}，已通过 {{ projectSummary.approved }}{{ summaryUnit }}</strong>
        <span v-if="projectSummary.maxPerCollege" class="ml-10">
          {{ '每学院上限 ' + projectSummary.maxPerCollege }}{{ summaryUnit }}
        </span>
        <div v-if="projectSummary.colleges.length" class="mt-10">
          <el-tag v-for="college in projectSummary.colleges" :key="college.college" class="mr-10 mb-10" effect="plain">
            <template v-if="isPublicView">
              {{ college.college }} · 已确认 {{ college.approved }}{{ summaryUnit }}
            </template>
            <template v-else>
              {{ college.college }} · 已通过 {{ college.approved }}{{ summaryUnit }} · 待审核 {{ college.pending }}{{ summaryUnit }}
            </template>
          </el-tag>
        </div>
      </div>
      <!-- 卡片视图（未选中单一项目时按赛事·项目自动分组，避免信息混杂） -->
      <div v-if="viewMode === 'cards'" v-loading="loading" class="reg-card-stage">
        <template v-if="tableData.length">
          <div v-if="shouldGroupByProject" class="reg-groups">
            <section v-for="group in groupedRows" :key="group.key" class="reg-group-section">
              <header class="reg-group-header">
                <div class="reg-group-title">
                  <strong>{{ group.sportItemName }}</strong>
                  <span v-if="!isEmbedded" class="reg-group-event">{{ group.eventName }}</span>
                  <el-tag size="small" :type="group.participationScope === 'COLLEGE' ? 'success' : 'info'" effect="plain">
                    {{ group.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}
                  </el-tag>
                  <span class="reg-group-count">{{ group.rows.length }} 条</span>
                </div>
                <button v-if="group.eventId && group.sportItemId" type="button" class="reg-group-drill"
                  @click="drillIntoProject(group.eventId, group.sportItemId)">
                  只看本项目 →
                </button>
              </header>
              <div class="reg-card-grid">
                <article v-for="row in group.rows" :key="row.id" class="reg-card"
                  :class="{ 'is-selected': selectedIds.includes(row.id), 'is-pending': row.status === 'PENDING' }">
                  <header class="reg-card-head">
                    <div class="reg-person">
                      <el-checkbox v-if="canReviewAny && canReview(row)"
                        :model-value="selectedIds.includes(row.id)"
                        @change="val => toggleCardSelection(row.id, Boolean(val))" />
                      <span class="reg-avatar" :class="row.teamName ? ['is-team', teamGenderClass(row.memberGenders)] : genderClass(row.gender)">
                        {{ (row.teamName || row.realName || row.username || '?').charAt(0) }}
                      </span>
                      <div class="reg-person-meta">
                        <div class="reg-person-name">
                        <strong>{{ row.realName || row.username || '—' }}</strong>
                        <span v-if="!row.teamName && genderLabel(row.gender)" class="reg-gender-tag" :class="genderClass(row.gender)">{{ genderLabel(row.gender) }}</span>
                      </div>
                        <span>{{ row.studentNo || '—' }} · {{ row.college || '未填学院' }}</span>
                      </div>
                    </div>
                    <el-tag :type="getStatusType(row.status)" round effect="light" size="small">
                      {{ row.statusName }}
                    </el-tag>
                  </header>

                  <div class="reg-card-body">
                    <div v-if="row.teamName" class="reg-team-box">
                      <span class="reg-team-title">团队 · {{ row.teamName }}（{{ row.teamSize }}人）</span>
                      <div v-if="row.memberNames?.length" class="reg-team-members">
                        <span v-for="(member, index) in row.memberNames" :key="`${member}-${index}`" class="reg-member-chip" :class="genderClass(row.memberGenders?.[index])">{{ member }}<i v-if="genderLabel(row.memberGenders?.[index])" class="reg-member-sex">{{ genderLabel(row.memberGenders?.[index]) }}</i></span>
                      </div>
                    </div>
                    <div class="reg-mode-note">{{ row.teamName ? '团队参赛' : '个人参赛' }} · 报名时间 {{ row.createTime?.slice(0, 16) || '—' }}</div>
                    <div v-if="!isPublicView && row.remark" class="reg-remark-note">备注：{{ row.remark }}</div>
                  </div>

                  <footer class="reg-card-foot">
                    <div class="reg-card-actions">
                      <template v-if="canReview(row)">
                        <el-button type="success" size="small" @click="handleApprove(row)">通过</el-button>
                        <el-button type="danger" size="small" plain @click="handleReject(row)">拒绝</el-button>
                      </template>
                      <span v-else-if="row.status === 'PENDING' && userStore.isEventOrganizer && row.participationScope === 'COLLEGE'"
                        class="management-meta">由学院负责人审核</span>
                    </div>
                    <el-button type="primary" link @click="handleView(row)">详情 →</el-button>
                  </footer>
                </article>
              </div>
            </section>
          </div>
          <div v-else class="reg-card-grid">
            <article v-for="row in tableData" :key="row.id" class="reg-card"
              :class="{ 'is-selected': selectedIds.includes(row.id), 'is-pending': row.status === 'PENDING' }">
              <header class="reg-card-head">
                <div class="reg-person">
                  <el-checkbox v-if="canReviewAny && canReview(row)"
                    :model-value="selectedIds.includes(row.id)"
                    @change="val => toggleCardSelection(row.id, Boolean(val))" />
                  <span class="reg-avatar" :class="row.teamName ? ['is-team', teamGenderClass(row.memberGenders)] : genderClass(row.gender)">
                    {{ (row.teamName || row.realName || row.username || '?').charAt(0) }}
                  </span>
                  <div class="reg-person-meta">
                    <div class="reg-person-name">
                        <strong>{{ row.realName || row.username || '—' }}</strong>
                        <span v-if="!row.teamName && genderLabel(row.gender)" class="reg-gender-tag" :class="genderClass(row.gender)">{{ genderLabel(row.gender) }}</span>
                      </div>
                    <span>{{ row.studentNo || '—' }} · {{ row.college || '未填学院' }}</span>
                  </div>
                </div>
                <el-tag :type="getStatusType(row.status)" round effect="light" size="small">
                  {{ row.statusName }}
                </el-tag>
              </header>

              <div class="reg-card-body">
                <div v-if="row.teamName" class="reg-team-box">
                  <span class="reg-team-title">团队 · {{ row.teamName }}（{{ row.teamSize }}人）</span>
                  <div v-if="row.memberNames?.length" class="reg-team-members">
                    <span v-for="(member, index) in row.memberNames" :key="`${member}-${index}`" class="reg-member-chip" :class="genderClass(row.memberGenders?.[index])">{{ member }}<i v-if="genderLabel(row.memberGenders?.[index])" class="reg-member-sex">{{ genderLabel(row.memberGenders?.[index]) }}</i></span>
                  </div>
                </div>
                <div class="reg-mode-note">{{ row.teamName ? '团队参赛' : '个人参赛' }} · 报名时间 {{ row.createTime?.slice(0, 16) || '—' }}</div>
                <div v-if="!isPublicView && row.remark" class="reg-remark-note">备注：{{ row.remark }}</div>
              </div>

              <footer class="reg-card-foot">
                <div class="reg-card-actions">
                  <template v-if="canReview(row)">
                    <el-button type="success" size="small" @click="handleApprove(row)">通过</el-button>
                    <el-button type="danger" size="small" plain @click="handleReject(row)">拒绝</el-button>
                  </template>
                  <span v-else-if="row.status === 'PENDING' && userStore.isEventOrganizer && row.participationScope === 'COLLEGE'"
                    class="management-meta">由学院负责人审核</span>
                </div>
                <el-button type="primary" link @click="handleView(row)">详情 →</el-button>
              </footer>
            </article>
          </div>
        </template>
        <el-empty v-else-if="!loading" :description="emptyRegistrationText">
          <el-button v-if="hasActiveFilters" @click="resetQuery">显示全部</el-button>
        </el-empty>
      </div>

      <!-- 数据表格 -->
      <el-table v-else :data="tableData" v-loading="loading" class="management-table" row-key="id" @selection-change="selectRows">
        <el-table-column v-if="canReviewAny" type="selection" width="48" :selectable="canReview" />
        <el-table-column label="报名人 / 学号" min-width="145">
          <template #default="{ row }">
            <div class="reg-person-name">
              <strong class="management-row-title">{{ row.realName || row.username || '—' }}</strong>
              <span v-if="!row.teamName && genderLabel(row.gender)" class="reg-gender-tag" :class="genderClass(row.gender)">{{ genderLabel(row.gender) }}</span>
            </div>
            <div class="management-meta">{{ row.studentNo || '—' }} · {{ row.college || '未填学院' }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="statusName" label="审核状态" width="100">
          <template #default="{ row }">
            <el-tag class="management-status" :type="getStatusType(row.status)" round disable-transitions>{{ row.statusName }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sportItemName" label="运动项目" min-width="135" />
        <el-table-column label="个人 / 团队" min-width="180">
          <template #default="{ row }">
            <span>{{ row.teamName ? row.teamName + ' · ' + row.teamSize + '人' : '个人' }}</span>
            <div v-if="row.teamName && row.memberNames?.length" class="reg-table-members">
              <span v-for="(member, index) in row.memberNames" :key="`${member}-${index}`" class="reg-member-chip" :class="genderClass(row.memberGenders?.[index])">{{ member }}<i v-if="genderLabel(row.memberGenders?.[index])" class="reg-member-sex">{{ genderLabel(row.memberGenders?.[index]) }}</i></span>
            </div>
          </template>
        </el-table-column>
        <el-table-column v-if="!isEmbedded" prop="eventName" label="所属赛事" min-width="165" show-overflow-tooltip>
          <template #default="{ row }">
            <div>{{ row.eventName }}</div>
            <el-tag size="small" :type="row.participationScope === 'COLLEGE' ? 'success' : 'info'" effect="plain">
              {{ row.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="报名时间" width="160" />
        <el-table-column v-if="!isPublicView" prop="remark" label="备注" min-width="120" show-overflow-tooltip />
        <el-table-column label="操作" width="168" fixed="right">
          <template #default="{ row }">
            <template v-if="canReview(row)">
              <el-button type="success" link @click="handleApprove(row)">通过</el-button>
              <el-button type="danger" link @click="handleReject(row)">拒绝</el-button>
            </template>
            <span v-else-if="row.status === 'PENDING' && userStore.isEventOrganizer && row.participationScope === 'COLLEGE'"
              class="management-meta" style="margin-right: 8px">由学院审核</span>
            <el-button type="primary" link @click="handleView(row)">详情</el-button>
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
    </el-card>
    </component>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailDialogVisible" title="报名详情" size="min(480px, 94vw)" destroy-on-close>
      <div class="reg-drawer">
        <div class="reg-drawer-hero">
          <span class="reg-avatar is-lg" :class="currentRow.teamName ? ['is-team', teamGenderClass(currentRow.memberGenders)] : genderClass(currentRow.gender)">
            {{ (currentRow.teamName || currentRow.realName || currentRow.username || '?').charAt(0) }}
          </span>
          <div class="reg-drawer-hero-info">
            <div class="reg-detail-name"><h3>{{ currentRow.realName || currentRow.username || '—' }}</h3><span v-if="!currentRow.teamName && genderLabel(currentRow.gender)" class="reg-gender-tag" :class="genderClass(currentRow.gender)">{{ genderLabel(currentRow.gender) }}</span></div>
            <p>{{ currentRow.studentNo || '—' }} · {{ currentRow.college || '未填学院' }}</p>
          </div>
          <el-tag :type="getStatusType(currentRow.status)" round>{{ currentRow.statusName }}</el-tag>
        </div>

        <el-descriptions :column="1" border class="reg-drawer-desc">
          <el-descriptions-item label="所属赛事">{{ currentRow.eventName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="赛事类型">
            {{ currentRow.participationScope === 'COLLEGE' ? '学院代表赛' : '校园公开赛' }}
          </el-descriptions-item>
          <el-descriptions-item label="运动项目">{{ currentRow.sportItemName || '—' }}</el-descriptions-item>
          <el-descriptions-item v-if="currentRow.teamName" label="参赛队伍">
            {{ currentRow.teamName }}（{{ currentRow.teamSize }}人）
          </el-descriptions-item>
          <el-descriptions-item v-if="currentRow.teamName && currentRow.memberNames?.length" label="队伍成员">
            <div class="reg-team-members">
              <span v-for="(member, index) in currentRow.memberNames" :key="`${member}-${index}`" class="reg-member-chip" :class="genderClass(currentRow.memberGenders?.[index])">{{ member }}<i v-if="genderLabel(currentRow.memberGenders?.[index])" class="reg-member-sex">{{ genderLabel(currentRow.memberGenders?.[index]) }}</i></span>
            </div>
          </el-descriptions-item>
          <el-descriptions-item v-if="!isPublicView" label="联系电话">{{ currentRow.phone || '—' }}</el-descriptions-item>
          <el-descriptions-item v-if="!isPublicView" label="报名备注">{{ currentRow.remark || '—' }}</el-descriptions-item>
        </el-descriptions>

        <div class="reg-drawer-section">
          <h4>报名进度时间线</h4>
          <el-timeline>
            <el-timeline-item type="primary" :timestamp="currentRow.createTime || '—'">
              提交报名（{{ currentRow.sportItemName }}）
            </el-timeline-item>
            <el-timeline-item v-if="currentRow.status === 'PENDING'" type="warning" timestamp="待审核">
              {{ currentRow.participationScope === 'COLLEGE' ? '待学院负责人审核' : '待赛事组织者审核' }}
            </el-timeline-item>
            <el-timeline-item v-else-if="currentRow.status === 'APPROVED'" type="success"
              :timestamp="isPublicView ? '审核已通过' : (currentRow.auditTime || '已通过')">
              已通过审核，获得参赛资格
              <template v-if="!isPublicView && currentRow.reviewerName">（审核人：{{ currentRow.reviewerName }}）</template>
            </el-timeline-item>
            <el-timeline-item v-else-if="currentRow.status === 'REJECTED'" type="danger"
              :timestamp="currentRow.auditTime || '已拒绝'">
              审核未通过
              <template v-if="!isPublicView && currentRow.reviewerName">（审核人：{{ currentRow.reviewerName }}）</template>
              <div v-if="!isPublicView && currentRow.auditRemark" class="reg-timeline-note">原因：{{ currentRow.auditRemark }}</div>
            </el-timeline-item>
            <el-timeline-item v-else type="info" timestamp="已取消">
              报名已取消
            </el-timeline-item>
          </el-timeline>
        </div>

        <div v-if="canReview(currentRow)" class="reg-drawer-actions">
          <el-button type="success" @click="approveFromDrawer">通过该申请</el-button>
          <el-button type="danger" plain @click="rejectFromDrawer">驳回该申请</el-button>
        </div>
      </div>
    </el-drawer>

    <!-- 拒绝原因弹窗 -->
    <el-dialog v-model="rejectDialogVisible" title="拒绝报名" width="400px">
      <el-form ref="rejectFormRef" :model="rejectForm" :rules="rejectRules" label-width="80px">
        <el-form-item label="拒绝原因" prop="reason">
          <el-input v-model="rejectForm.reason" type="textarea" maxlength="255" show-word-limit :rows="3" placeholder="请输入拒绝原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="rejectLoading" @click="submitReject">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import type { ProjectRegistrationSummary } from '@/types/registration'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import service, { get, post } from '@/utils/request'
import { genderClass, genderLabel, teamGenderClass } from '@/utils/gender'
import PublicRosterView from './PublicRosterView.vue'
import EventProjectSplitLayout, { type SplitEventItem, type SplitProjectItem } from '@/components/EventProjectSplitLayout.vue'

const props = defineProps<{ embeddedEventId?: number; eventStatus?: number; active?: boolean }>()
const isEmbedded = computed(() => !!props.embeddedEventId)
const isEventLocked = computed(() => isEmbedded.value && [4, 5].includes(props.eventStatus ?? 0))
const statusFilters = [
  { label: '全部', value: '' },
  { label: '待审核', value: 'PENDING' },
  { label: '已通过', value: 'APPROVED' },
  { label: '已拒绝', value: 'REJECTED' },
  { label: '已取消', value: 'CANCELLED' }
]

const loading = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
const keyword = ref('')
const viewMode = ref<'cards' | 'table'>('cards')
const selectedIds = ref<number[]>([])
const batchLoading = ref(false)
const exporting = ref(false)
type FilterOption = { id: number; name: string; type?: string; scoreType?: string; status?: number; participationScope?: string; sportItemCount?: number; startDate?: string; location?: string; participationMode?: string; currentParticipants?: number }
let keywordTimer: number | undefined
const eventOptions = ref<FilterOption[]>([])
const projectOptions = ref<FilterOption[]>([])
const eventReviewStats = ref<Record<number, { pending: number; approved: number }>>({})
const loadingEvents = ref(false)
const loadingProjects = ref(false)
const selectedProjectIds = ref<number[]>([])
const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const teacherView = computed<'public' | 'college' | 'project'>(() => {
  const raw = String(route.query.view || '').toLowerCase()
  if (raw === 'public') return 'public'
  if (raw === 'project' && userStore.isSportsTeacher) return 'project'
  // 所有教师默认进入本院报名审核（只读或审核由组件内按钮控制）
  return 'college'
})
const isPublicView = computed(() =>
  !isEmbedded.value && (
    userStore.isStudent
    || userStore.isSystemAdmin
    || (userStore.isEventOrganizer && String(route.query.view || '').toLowerCase() === 'public')
    || (userStore.isCoach && teacherView.value === 'public')
  )
)
const isCollegeView = computed(() => userStore.isCoach && !isEmbedded.value && teacherView.value === 'college')
const isProjectView = computed(() => userStore.isCoach && !isEmbedded.value && teacherView.value === 'project')
const currentOwnedOpenProjects = computed(() => userStore.assignedProjects.filter(
  p => p.participationScope === 'OPEN' && p.eventStatus !== 4
))
const historicalOwnedOpenProjects = computed(() => {
  const endedAssigned = userStore.assignedProjects.filter(
    p => p.participationScope === 'OPEN' && p.eventStatus === 4
  )
  const previous = userStore.historicalProjects.filter(p => p.participationScope === 'OPEN')
  return Array.from(new Map([...endedAssigned, ...previous].map(p => [p.id, p])).values())
})
const projectRange = ref<'current' | 'history'>(
  currentOwnedOpenProjects.value.length ? 'current' : historicalOwnedOpenProjects.value.length ? 'history' : 'current'
)
const projectRangeProjects = computed(() =>
  projectRange.value === 'current' ? currentOwnedOpenProjects.value : historicalOwnedOpenProjects.value
)
const apiScope = computed(() => {
  if (isEmbedded.value) return undefined
  if (isPublicView.value) return 'PUBLIC'
  if (userStore.isCoach) return teacherView.value.toUpperCase()
  return undefined
})
const visibleStatusFilters = computed(() => statusFilters)
const canReviewAny = computed(() =>
  !isEventLocked.value && (
    (userStore.isEventOrganizer && !isPublicView.value)
    || (isCollegeView.value && userStore.isCollegeResponsible)
    || (isProjectView.value && projectRange.value === 'current' && currentOwnedOpenProjects.value.length > 0)
  )
)
const isFormerCollegeLead = computed(() =>
  isCollegeView.value && !userStore.isCollegeResponsible && userStore.userInfo?.hasCollegeReviewAccess === true
)
const collegeReviewNotice = computed(() => {
  if (!isCollegeView.value || userStore.isCollegeResponsible) return ''
  const college = (userStore.userInfo?.college || userStore.userInfo?.department || '本院').trim()
  if (isFormerCollegeLead.value) return '你曾任学院负责人：可查看本院报名记录和你曾审核过的记录，当前仅可查看，不能审核。'
  return `当前为只读查看：可查看${college}的学院赛报名记录，审核由现任学院负责人操作。`
})
const emptyRegistrationText = computed(() => {
  if (keyword.value) return '未找到匹配的报名记录'
  if (isProjectView.value && projectRangeProjects.value.length === 0) {
    return projectRange.value === 'history' ? '暂无历史负责的公开赛项目' : '暂无当前负责的公开赛项目'
  }
  if (isCollegeView.value) {
    if (isFormerCollegeLead.value) return '你担任学院负责人期间暂无经手过的学院赛报名记录。'
    if (!userStore.isCollegeResponsible) return '当前筛选下暂无本院报名记录。'
    if (queryParams.status === 'PENDING') return '当前没有待审核的报名，可切换到“已通过”查看。'
  }
  return '当前筛选下暂无报名记录'
})
const canFilterAllStatuses = computed(() =>
  (userStore.isEventOrganizer && !isPublicView.value) || isCollegeView.value || isProjectView.value
)
const canExport = computed(() =>
  (userStore.isEventOrganizer && !isPublicView.value) || isCollegeView.value || isProjectView.value
)
const projectSummary = ref<ProjectRegistrationSummary>()
const summaryUnit = computed(() => projectSummary.value?.team ? '队' : '人')
const hasActiveFilters = computed(() =>
  !!queryParams.eventId || !!queryParams.sportItemId || !!queryParams.status || !!keyword.value.trim()
)
const splitEvents = computed<SplitEventItem[]>(() => {
  if (isProjectView.value) {
    const all = projectRangeProjects.value
    const map = new Map<number, SplitEventItem & { _count: number }>()
    for (const p of all) {
      const existing = map.get(p.eventId)
      if (existing) {
        existing._count++
        existing.sportItemCount = existing._count
      } else {
        map.set(p.eventId, { id: p.eventId, name: p.eventName, sportItemCount: 1, _count: 1 })
      }
    }
    return Array.from(map.values())
  }
  const source = isCollegeView.value
    ? eventOptions.value.filter(ev => ev.participationScope === 'COLLEGE')
    : eventOptions.value
  return source.map(ev => {
    const stats = isCollegeView.value ? eventReviewStats.value[ev.id] : undefined
    return {
      id: ev.id,
      name: ev.name,
      status: ev.status,
      participationScope: ev.participationScope,
      sportItemCount: ev.sportItemCount,
      startDate: ev.startDate,
      location: ev.location,
      subText: stats ? `学院赛 · 待审核 ${stats.pending} · 已通过 ${stats.approved}` : undefined
    }
  })
})

const splitProjects = computed<SplitProjectItem[]>(() => {
  if (isProjectView.value && queryParams.eventId) {
    return projectRangeProjects.value
      .filter(p => p.eventId === queryParams.eventId)
      .map(p => ({
        id: p.id,
        name: p.name,
        participationMode: p.participationMode
      }))
  }
  return projectOptions.value.map(p => ({
    id: p.id,
    name: p.name,
    participationMode: p.participationMode,
    count: p.currentParticipants
  }))
})

const isAllSplitProjectsSelected = computed(() =>
  splitProjects.value.length > 0 && selectedProjectIds.value.length === splitProjects.value.length
)

const shouldGroupByProject = computed(() => {
  if (isEmbedded.value) return !queryParams.sportItemId
  return !queryParams.eventId || selectedProjectIds.value.length !== 1
})
const groupedRows = computed(() => {
  const map = new Map<string, {
    key: string
    eventId: number
    eventName: string
    sportItemId: number
    sportItemName: string
    participationScope: string
    rows: any[]
  }>()
  for (const row of tableData.value) {
    const key = `${row.eventId}-${row.sportItemId}`
    let group = map.get(key)
    if (!group) {
      group = {
        key,
        eventId: row.eventId,
        eventName: row.eventName || '—',
        sportItemId: row.sportItemId,
        sportItemName: row.sportItemName || '运动项目',
        participationScope: row.participationScope || 'OPEN',
        rows: []
      }
      map.set(key, group)
    }
    group.rows.push(row)
  }
  return Array.from(map.values())
})
const reviewableRows = computed(() => tableData.value.filter(row => canReview(row)))

function parseId(value: unknown) {
  if (typeof value !== 'string' || !/^\d+$/.test(value)) return null
  const id = Number(value)
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

const queryParams = reactive({
  current: 1,
  size: 20,
  eventId: null as number | null,
  sportItemId: null as number | null,
  status: ''
})
let listRequest = 0
const selectedMatchProject = computed(() => projectOptions.value.some(item => item.id === queryParams.sportItemId
  && (item.type === 'BALL' || item.scoreType === 'WIN_LOSS')))

const detailDialogVisible = ref(false)
const currentRow = ref<any>({})

const rejectDialogVisible = ref(false)
const rejectLoading = ref(false)
const rejectFormRef = ref<FormInstance>()
const rejectForm = reactive({
  reason: ''
})
const rejectRules: FormRules = {
  reason: [{ required: true, message: '请输入拒绝原因', trigger: 'blur' }]
}
const rejectingId = ref<number | null>(null)

// 嵌入工作台时只跟随赛事变化重置；标签切换（route.query.tab）不能把筛选清空
watch(() => props.embeddedEventId, () => {
  if (!props.embeddedEventId) return
  queryParams.eventId = props.embeddedEventId
  queryParams.sportItemId = null
  queryParams.status = ''
  void loadProjectOptions()
  search()
}, { immediate: true })

watch(() => route.fullPath, () => {
  if (props.embeddedEventId) return
  if (route.name !== 'Registrations' || isPublicView.value) return
  const query = route.query
  selectedIds.value = []
  queryParams.eventId = parseId(query.eventId)
  queryParams.sportItemId = queryParams.eventId ? parseId(query.sportItemId) : null
  if (isProjectView.value) {
    const availableIds = new Set(projectRangeProjects.value.map(p => p.eventId))
    if (!queryParams.eventId || !availableIds.has(queryParams.eventId)) {
      queryParams.eventId = projectRangeProjects.value[0]?.eventId ?? null
      queryParams.sportItemId = null
    }
  }
  queryParams.status = !isPublicView.value && typeof query.status === 'string' && ['PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'].includes(query.status)
    ? query.status : ''
  // 现任学院负责人进入时默认先看待审核，直接去处理任务
  if (isCollegeView.value && userStore.isCollegeResponsible && !query.status) queryParams.status = 'PENDING'
  if (isProjectView.value && projectRange.value === 'current' && !queryParams.status) queryParams.status = 'PENDING'
  void loadEventOptions(queryParams.eventId)
  void loadProjectOptions()
  search()
}, { immediate: true })

watch(() => props.active, active => {
  if (!active || !props.embeddedEventId) return
  void loadData()
  void loadProjectOptions()
})

function selectStatusFilter(value: string) {
  if (queryParams.status === value) return
  queryParams.status = value
  search()
}

function handleStatusTabChange(name: string | number) {
  selectStatusFilter(name === 'ALL' ? '' : String(name))
}

async function loadEventOptions(eventId: number | null) {
  loadingEvents.value = true
  try {
    const res = await get<{ records: FilterOption[] }>('/events', { size: 100 })
    const options = res.data.records || []
    if (eventId && queryParams.eventId === eventId && !options.some(event => event.id === eventId)) {
      const detail = await get<FilterOption>(`/events/${eventId}`)
      options.push(detail.data)
    }
    if (queryParams.eventId === eventId || !eventOptions.value.length) eventOptions.value = options
    if (isCollegeView.value) void loadCollegeEventStats()
  } catch {
    // 请求错误由全局提示处理
  } finally {
    loadingEvents.value = false
  }
}

async function loadCollegeEventStats() {
  const collegeEvents = eventOptions.value.filter(ev => ev.participationScope === 'COLLEGE')
  for (const ev of collegeEvents) {
    try {
      const [pending, approved] = await Promise.all([
        get<{ total: number }>('/registrations', { current: 1, size: 1, eventId: ev.id, status: 'PENDING', scope: 'COLLEGE' }),
        get<{ total: number }>('/registrations', { current: 1, size: 1, eventId: ev.id, status: 'APPROVED', scope: 'COLLEGE' })
      ])
      eventReviewStats.value = { ...eventReviewStats.value, [ev.id]: { pending: pending.data?.total ?? 0, approved: approved.data?.total ?? 0 } }
    } catch {
      // 计数加载失败不阻塞报名列表
    }
  }
}

async function loadProjectOptions() {
  const eventId = queryParams.eventId
  projectOptions.value = []
  if (!eventId) {
    selectedProjectIds.value = []
    return
  }
  if (isProjectView.value) {
    const items = splitProjects.value
    if (queryParams.sportItemId && items.some(i => i.id === queryParams.sportItemId)) {
      selectedProjectIds.value = [queryParams.sportItemId]
    } else {
      selectedProjectIds.value = items.map(i => i.id)
    }
    return
  }
  loadingProjects.value = true
  try {
    const res = await get<{ records: FilterOption[] }>('/sport-items', { eventId, size: 100 })
    if (queryParams.eventId !== eventId) return
    const options = res.data.records || []
    projectOptions.value = options
    const projectId = queryParams.sportItemId
    if (projectId && !options.some(project => project.id === projectId)) {
      const detail = await get<FilterOption & { eventId: number }>(`/sport-items/${projectId}`)
      if (queryParams.eventId === eventId && detail.data.eventId === eventId) {
        projectOptions.value.push(detail.data)
      }
    }
    if (projectId && projectOptions.value.some(p => p.id === projectId)) {
      selectedProjectIds.value = [projectId]
    } else {
      selectedProjectIds.value = projectOptions.value.map(p => p.id)
    }
  } catch {
    // 请求错误由全局提示处理
  } finally {
    loadingProjects.value = false
  }
}

async function handleProjectRangeChange(value: string | number) {
  projectRange.value = value === 'history' ? 'history' : 'current'
  selectedIds.value = []
  selectedProjectIds.value = []
  queryParams.sportItemId = null
  queryParams.status = projectRange.value === 'current' ? 'PENDING' : ''
  queryParams.current = 1
  const firstEventId = projectRangeProjects.value[0]?.eventId ?? null
  if (firstEventId !== null) {
    await handleSplitSelectEvent(firstEventId)
    return
  }
  queryParams.eventId = null
  projectSummary.value = undefined
  tableData.value = []
  total.value = 0
}

async function handleSplitSelectEvent(eventId: number | null) {
  queryParams.eventId = eventId
  queryParams.sportItemId = null
  projectSummary.value = undefined
  await loadProjectOptions()
  if (eventId && selectedProjectIds.value.length === 1) {
    queryParams.sportItemId = selectedProjectIds.value[0]
  }
  search()
}

function handleSplitProjectIdsChange(ids: number[]) {
  selectedProjectIds.value = ids
  queryParams.sportItemId = ids.length === 1 ? ids[0] : null
  if (queryParams.eventId && splitProjects.value.length > 0 && ids.length === 0) {
    tableData.value = []
    total.value = 0
    projectSummary.value = undefined
    return
  }
  search()
}

function onKeywordInput() {
  if (keywordTimer) window.clearTimeout(keywordTimer)
  keywordTimer = window.setTimeout(() => {
    search()
  }, 260)
}

function onKeywordClear() {
  if (keywordTimer) window.clearTimeout(keywordTimer)
  search()
}

function pickProject(sportItemId: number | null) {
  if (queryParams.sportItemId === sportItemId) return
  queryParams.sportItemId = sportItemId
  search()
}

async function drillIntoProject(eventId: number, sportItemId: number) {
  queryParams.eventId = eventId
  queryParams.sportItemId = sportItemId
  await loadEventOptions(eventId)
  await loadProjectOptions()
  search()
}

async function loadData() {
  if (!isEmbedded.value && queryParams.eventId && splitProjects.value.length > 0 && selectedProjectIds.value.length === 0) {
    tableData.value = []
    total.value = 0
    return
  }
  const request = ++listRequest
  loading.value = true
  void loadProjectSummary(request)
  try {
    const params: Record<string, any> = {
      current: queryParams.current,
      size: queryParams.size,
      eventId: queryParams.eventId || undefined,
      status: queryParams.status || undefined,
      scope: apiScope.value,
      keyword: keyword.value.trim() || undefined
    }
    if (isEmbedded.value) {
      params.sportItemId = queryParams.sportItemId || undefined
    } else if (queryParams.eventId && selectedProjectIds.value.length > 0 && !isAllSplitProjectsSelected.value) {
      if (selectedProjectIds.value.length === 1) {
        params.sportItemId = selectedProjectIds.value[0]
      } else {
        params.sportItemIds = selectedProjectIds.value.join(',')
      }
    }
    const res = await get('/registrations', params)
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

async function loadProjectSummary(request: number) {
  const { eventId, sportItemId } = queryParams
  projectSummary.value = undefined
  if (!eventId || !sportItemId) return
  try {
    const res = await get<ProjectRegistrationSummary>('/registrations/project-summary', {
      eventId,
      sportItemId,
      scope: apiScope.value
    })
    if (request === listRequest && eventId === queryParams.eventId && sportItemId === queryParams.sportItemId) {
      projectSummary.value = res.data
    }
  } catch {
    // 请求错误由全局提示处理
  }
}

function search() {
  queryParams.current = 1
  loadData()
}

function canReview(row: any) {
  return row.canReview === true
}

function selectRows(rows: any[]) {
  selectedIds.value = rows.map(row => row.id)
}

function toggleCardSelection(id: number, checked: boolean) {
  if (checked) {
    if (!selectedIds.value.includes(id)) selectedIds.value = [...selectedIds.value, id]
  } else {
    selectedIds.value = selectedIds.value.filter(item => item !== id)
  }
}

function toggleSelectAllReviewable() {
  if (selectedIds.value.length === reviewableRows.value.length) {
    selectedIds.value = []
  } else {
    selectedIds.value = reviewableRows.value.map(row => row.id)
  }
}

async function approveSelected() {
  const ids = [...selectedIds.value]
  if (!ids.length || batchLoading.value) return
  const confirmed = await ElMessageBox.confirm('通过所选 ' + ids.length + ' 条报名？', '提示', { type: 'warning' })
    .then(() => true, () => false)
  if (!confirmed) return
  batchLoading.value = true
  try {
    await post('/registrations/batch-review', { ids, status: 'APPROVED' })
    ElMessage.success('已批量通过')
    await loadData()
  } finally {
    batchLoading.value = false
  }
}

async function exportList() {
  if (!queryParams.eventId || exporting.value) return
  exporting.value = true
  try {
    const response = await service.get('/registrations/export', {
      params: { ...queryParams, scope: apiScope.value },
      responseType: 'blob'
    })
    const url = URL.createObjectURL(response.data)
    const link = document.createElement('a')
    link.href = url
    link.download = '报名名单.xlsx'
    link.click()
    window.setTimeout(() => URL.revokeObjectURL(url), 1000)
  } finally {
    exporting.value = false
  }
}

function resetQuery() {
  queryParams.eventId = props.embeddedEventId ?? null
  queryParams.sportItemId = null
  if (!props.embeddedEventId) {
    projectOptions.value = []
    selectedProjectIds.value = []
  }
  queryParams.status = ''
  keyword.value = ''
  selectedIds.value = []
  queryParams.current = 1
  loadData()
}

function getStatusType(status: string): any {
  const map: Record<string, string> = {
    PENDING: 'warning',
    APPROVED: 'success',
    REJECTED: 'danger',
    CANCELLED: 'info'
  }
  return map[status] || 'info'
}

function handleView(row: any) {
  currentRow.value = row
  detailDialogVisible.value = true
}

async function handleApprove(row: any) {
  await ElMessageBox.confirm('确定要通过该报名申请吗？', '提示', { type: 'warning' })
  await post(`/registrations/${row.id}/approve`)
  ElMessage.success('审核通过')
  selectedIds.value = selectedIds.value.filter(id => id !== row.id)
  loadData()
}

async function approveFromDrawer() {
  await handleApprove(currentRow.value)
  detailDialogVisible.value = false
}

function rejectFromDrawer() {
  detailDialogVisible.value = false
  handleReject(currentRow.value)
}

function handleReject(row?: any) {
  rejectingId.value = row?.id ?? null
  rejectForm.reason = ''
  rejectDialogVisible.value = true
}

async function submitReject() {
  if (!rejectFormRef.value || rejectLoading.value) return
  await rejectFormRef.value.validate(async (valid: boolean) => {
    if (!valid) return
    rejectLoading.value = true
    try {
      if (rejectingId.value === null) {
        await post('/registrations/batch-review', { ids: selectedIds.value, status: 'REJECTED', reason: rejectForm.reason })
      } else {
        await post('/registrations/' + rejectingId.value + '/reject', null, { params: { reason: rejectForm.reason } })
      }
      ElMessage.success('已拒绝')
      rejectDialogVisible.value = false
      loadData()
    } finally {
      rejectLoading.value = false
    }
  })
}
</script>

<style lang="scss" scoped>
.embedded-card {
  border: 0;
  background: transparent;
}

.embedded-card :deep(> .el-card__body) {
  padding: 4px 0 0;
}

.reg-status-tabbar {
  align-items: flex-end;
}

.reg-status-tabs {
  flex: 1;
  min-width: 0;
}

.reg-status-tabs :deep(.el-tabs__header) {
  margin: 0;
}

.reg-status-tabs :deep(.el-tabs__item) {
  height: 36px;
  font-size: 13px;
}

.reg-status-tabs :deep(.el-tabs__nav-wrap::after) {
  height: 1px;
  background: #e7efee;
}

.reg-status-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.reg-status-pill {
  padding: 6px 12px;
  border: 1px solid var(--management-border, #dde3e1);
  border-radius: 99px;
  background: #fff;
  color: var(--management-muted, #5f7078);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
  transition: border-color .15s, background-color .15s, color .15s;
}

.reg-status-pill:hover {
  border-color: #9ecfc2;
  color: var(--management-accent, #0f766e);
}

.reg-status-pill[aria-pressed='true'] {
  border-color: #0f766e;
  background: #eaf4f2;
  color: #0f766e;
  font-weight: 600;
}

.assigned-quick-bar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #f8f9f7;
  border: 1px solid #e2eeeb;
}

.assigned-quick-label {
  font-size: 12px;
  font-weight: 600;
  color: #4f6b72;
  white-space: nowrap;
}

.assigned-quick-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.assigned-quick-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border: 1px solid #d6e6e2;
  border-radius: 8px;
  background: #fff;
  color: #2f4b54;
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  transition: border-color .15s, background-color .15s;
}

.assigned-quick-chip:hover {
  border-color: #8bc4b6;
  background: #f0f8f6;
}

.assigned-quick-chip.is-active {
  border-color: #0f766e;
  background: #e6f4f1;
  color: #12695f;
  font-weight: 600;
}

.assigned-quick-chip .chip-event {
  color: #7c939b;
  font-weight: 400;
}

.reg-top-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.reg-search-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1 1 300px;
  max-width: 460px;
}

.reg-search-input {
  width: 100%;
}

.reg-browser-box {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 16px;
  margin-bottom: 14px;
  border-radius: 12px;
  background: #f8f9f7;
  border: 1px solid #e1ecea;
}

.reg-browser-row {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  &.is-sub {
    padding-top: 10px;
    border-top: 1px dashed #dce9e6;
  }
}

.reg-browser-label {
  flex: none;
  padding-top: 5px;
  font-size: 12px;
  font-weight: 600;
  color: #547078;
  min-width: 58px;
}

.reg-pill-list {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  flex: 1;
}

.reg-nav-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: 8px;
  border: 1px solid #d7e6e3;
  background: #fff;
  color: #36525c;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
  transition: border-color .15s, background-color .15s, color .15s;
  &:hover { border-color: #8bc4b6; color: #0f766e; }
  &.is-active {
    border-color: #0f766e;
    background: #0f766e;
    color: #fff;
    font-weight: 600;
    .event-status-dot { background: #c9f2df !important; }
  }
  &.is-item {
    border-radius: 99px;
    font-size: 12px;
    padding: 4px 12px;
  }
}

.event-status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #8fa3ab;
  &.is-s2 { background: #d49a3a; }
  &.is-s3 { background: #26997a; }
  &.is-s4 { background: #8fa3ab; }
}

.reg-nav-more {
  border: 0;
  background: transparent;
  color: #0f766e;
  font: inherit;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  padding: 4px 6px;
  &:hover { text-decoration: underline; }
}

.reg-empty-hint {
  font-size: 12px;
  color: #889ca4;
  padding-top: 4px;
}

.reg-groups {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.reg-group-section {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.reg-group-header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px 12px;
  padding: 9px 14px;
  border-radius: 10px;
  background: #eef7f3;
  border: 1px solid #dfece8;
}

.reg-group-title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  strong { font-size: 14px; color: #1f2a30; }
}

.reg-group-event {
  font-size: 13px;
  color: #637c85;
}

.reg-group-count {
  font-size: 12px;
  color: #7c939b;
}

.reg-group-drill {
  border: 0;
  background: transparent;
  color: #0f766e;
  font: inherit;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  &:hover { text-decoration: underline; }
}

.reg-card-stage {
  min-height: 120px;
}

.reg-card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(310px, 1fr));
  gap: 14px;
}

.reg-card {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 12px;
  padding: 16px;
  border: 1px solid #e3eded;
  border-radius: 12px;
  background: #fff;
  transition: border-color .16s, box-shadow .16s;
  &:hover { border-color: #a9d6c9; box-shadow: 0 6px 18px rgb(22 72 66 / 6%); }
  &.is-selected { border-color: #0f766e; background: #f4fbf9; }
  &.is-pending { border-left: 3px solid #d49a3a; }
}

.reg-card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.reg-person {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.reg-avatar {
  width: 36px;
  height: 36px;
  flex: none;
  border-radius: 10px;
  display: grid;
  place-items: center;
  font-weight: 700;
  font-size: 14px;
  color: #566a73;
  background: #eef2f4;
  &.is-male { color: #1f5f8a; background: #e2f0fa; }
  &.is-female { color: #96445f; background: #fbe8f0; }
  &.is-team { color: #7a5416; background: #fbf1e2; }
  &.is-team.is-male-team { color: #1f5f8a; background: #e2f0fa; }
  &.is-team.is-female-team { color: #96445f; background: #fbe8f0; }
  &.is-team.is-mixed-team { color: #35505e; background: linear-gradient(135deg, #dcecf8 0 50%, #f8deea 50% 100%); box-shadow: inset 0 0 0 1px #fff, 0 0 0 2px #bacdd8; }
  &.is-lg { width: 46px; height: 46px; font-size: 18px; border-radius: 12px; }
}

.reg-person-name { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; min-width: 0; }
.reg-person-name strong { display: inline-block; }
.reg-detail-name { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.reg-table-members { display: flex; flex-wrap: wrap; gap: 4px; margin-top: 4px; }

.reg-gender-tag {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 20px;
  padding: 0 6px;
  border: 1px solid transparent;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  line-height: 1;
  white-space: nowrap;
  &.is-male { color: #1f5f8a; background: #e8f3fb; border-color: #c4dceb; }
  &.is-female { color: #96445f; background: #fceef3; border-color: #efc9d7; }
}

.reg-person-meta {
  min-width: 0;
  strong { display: block; font-size: 15px; color: #1f2a30; }
  > span { display: block; font-size: 12px; color: #7b9098; margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
}

.reg-card-body {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.reg-project-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.reg-sport-name {
  font-size: 14px;
  color: #167b70;
}

.reg-event-name {
  font-size: 13px;
  color: #48606a;
}

.reg-team-box {
  padding: 8px 10px;
  border-radius: 8px;
  background: #f5f9fa;
  border: 1px solid #e6eff1;
}

.reg-team-title {
  display: block;
  font-size: 12px;
  font-weight: 600;
  color: #3a5460;
  margin-bottom: 6px;
}

.reg-team-members {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}

.reg-member-chip {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: 99px;
  font-size: 12px;
  background: #fff;
  border: 1px solid #dce7ea;
  color: #49636d;
  &.is-male { color: #255f84; background: #edf5fb; border-color: #cfdfec; }
  &.is-female { color: #96445f; background: #fcf1f5; border-color: #efd0db; }
}

.reg-member-sex { margin-left: 4px; font-size: 11px; font-style: normal; font-weight: 700; opacity: .82; }

.reg-mode-note {
  font-size: 12px;
  color: #82969e;
}

.reg-remark-note {
  font-size: 12px;
  color: #627881;
  background: #fafcfc;
  border-radius: 6px;
  padding: 5px 8px;
}

.reg-card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding-top: 10px;
  border-top: 1px solid #edf3f3;
}

.reg-card-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.reg-drawer {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.reg-drawer-hero {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px;
  border-radius: 12px;
  background: #f4f9f8;
  border: 1px solid #e0eeea;
}

.reg-drawer-hero-info {
  flex: 1;
  min-width: 0;
  h3 { margin: 0; font-size: 17px; color: #1f2a30; }
  p { margin: 4px 0 0; font-size: 12px; color: #758a92; }
}

.reg-drawer-section {
  h4 { margin: 0 0 12px; font-size: 14px; color: #1f2a30; }
}

.reg-timeline-note {
  margin-top: 4px;
  font-size: 12px;
  color: #b04b50;
}

.reg-drawer-actions {
  display: flex;
  gap: 10px;
  padding-top: 12px;
  border-top: 1px solid #ebf1f1;
}

.project-registration-tabs-wrap {
  margin-bottom: 12px;
  padding: 0 16px;
  border: 1px solid #e0ecea;
  border-radius: 12px;
  background: #fff;
}

.project-registration-tabs :deep(.el-tabs__header) {
  margin-bottom: 0;
}
</style>
