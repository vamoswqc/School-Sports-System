<template>
  <div :class="isCompactHost ? 'management-page embedded-pane' : 'page-container management-page'">
    <div v-if="!isEmbedded && userStore.isCoach" class="result-role-tabs-wrap">
      <el-tabs v-model="scoreScope" class="result-role-tabs" @tab-change="onScoreScopeChange">
        <el-tab-pane :label="`当前负责项目（${scoreScopeCounts.current}）`" name="current" />
        <el-tab-pane :label="`历史负责项目（${scoreScopeCounts.history}）`" name="history" />
      </el-tabs>
    </div>

    <!-- 独立页面「项目总成绩」：统一左赛事列 + 右项目多选 + 同步榜单 -->
    <template v-if="!isEmbedded && activeTab === 'scores'">
      <EventProjectSplitLayout
        :events="splitEvents"
        :loading-events="loadingEvents"
        :selected-event-id="queryParams.eventId"
        :projects="splitProjects"
        :loading-projects="loadingProjects"
        :selected-project-ids="selectedProjectIds"
        empty-projects-text="该赛事暂无关联运动项目"
        @select-event="handleSplitSelectEvent"
        @update:selected-project-ids="handleSplitProjectIdsChange"
      >
        <template #default="{ selectedSummary }">
          <div class="score-split-board">
            <div class="score-board-toolbar">
              <div class="score-toolbar-left">
                <strong>成绩榜单</strong>
                <span class="score-count-pill">共 {{ total }} 条</span>
                <span v-if="queryParams.eventId && sportItemOptions.length" class="score-scope-hint">
                  {{ selectedSummary }}
                </span>
              </div>
              <div class="score-toolbar-right">
                <div class="score-pub-pills" role="group" aria-label="按发布状态筛选">
                  <button type="button" class="score-pub-pill" :class="{ 'is-active': queryParams.published === undefined }"
                    @click="setPublishedFilter(undefined)">全部</button>
                  <button type="button" class="score-pub-pill" :class="{ 'is-active': queryParams.published === true }"
                    @click="setPublishedFilter(true)">已发布</button>
                  <button type="button" class="score-pub-pill" :class="{ 'is-active': queryParams.published === false }"
                    @click="setPublishedFilter(false)">未发布</button>
                </div>
                <el-input v-model="keyword" class="score-search-input" size="small" clearable
                  placeholder="搜姓名、学号、队名、学院..."
                  @input="onKeywordInput" @clear="onKeywordClear" />
                <el-radio-group v-model="scoreViewMode" size="small" aria-label="成绩展示视图">
                  <el-radio-button value="cards">卡片</el-radio-button>
                  <el-radio-button value="table">表格</el-radio-button>
                </el-radio-group>
              </div>
            </div>

            <div class="mb-10 score-action-bar score-action-bar-split">
              <div class="score-action-left">
                <el-dropdown trigger="click" @command="handleScoreExportCommand">
                  <el-button type="primary" size="small" plain
                    :disabled="!queryParams.eventId || !exportScoreProjects.length">
                    <el-icon><Download /></el-icon>导出 ▾
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="blank">导出空白成绩模板</el-dropdown-item>
                      <el-dropdown-item command="scores">导出已录成绩明细</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
                <el-dropdown v-if="canEditProjectScores" trigger="click" @command="handleScoreEntryCommand">
                  <el-button type="warning" size="small" plain
                    :disabled="!managedProjects.length || isProjectFullyPublished(queryParams.sportItemId || 0)">
                    <el-icon><Upload /></el-icon>录入成绩 ▾
                  </el-button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="import">从 Excel 导入成绩</el-dropdown-item>
                      <el-dropdown-item command="add">手工补录成绩</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
                <el-button v-if="canEditProjectScores" type="primary" size="small" :disabled="!canPublishSelectedProject"
                  :loading="batchPublishLoading" @click="handlePublishAction">发布成绩</el-button>
              </div>
            </div>

            <el-alert v-if="showRegistrationHint" type="info" :closable="false" show-icon class="mb-10"
              title="该赛事正在报名中，尚未开赛：可先导出空白成绩模板，开赛后才能导入、补录和发布成绩。" />

            <!-- 榜单卡片视图（多项目自动分组，单项目直接平铺） -->
            <div v-if="scoreViewMode === 'cards'" v-loading="loading" class="score-card-stage">
              <template v-if="tableData.length">
                <div v-if="shouldGroupScores" class="score-groups">
                  <section v-for="group in groupedScores" :key="group.key" class="score-group">
                    <header class="score-group-head">
                      <div class="score-group-title">
                        <strong>{{ group.sportItemName }}</strong>
                        <span v-if="!queryParams.eventId" class="score-group-event">{{ group.eventName }}</span>
                        <span class="score-group-count">{{ group.rows.length }} 条</span>
                      </div>
                      <button v-if="group.eventId && group.sportItemId" type="button" class="score-drill-btn"
                        @click="focusSingleScoreProject(group.eventId, group.sportItemId)">
                        只看此项 →
                      </button>
                    </header>
                    <div class="score-card-grid">
                      <article v-for="row in group.rows" :key="row.id" class="score-card"
                        :class="[row.ranking && row.ranking <= 3 ? `is-rank-${row.ranking}` : '', { 'is-unpublished': !row.published }]">
                        <header class="score-card-head">
                          <div class="score-rank-badge">
                            <span v-if="row.ranking === 1">🥇 第 1 名</span>
                            <span v-else-if="row.ranking === 2">🥈 第 2 名</span>
                            <span v-else-if="row.ranking === 3">🥉 第 3 名</span>
                            <span v-else-if="row.ranking != null">第 {{ row.ranking }} 名</span>
                            <span v-else>待排定名次</span>
                          </div>
                          <el-tag size="small" :type="row.published ? 'success' : 'warning'" round>
                            {{ row.published ? '已发布' : '未发布' }}
                          </el-tag>
                        </header>
                        <div class="score-card-main">
                          <div class="score-contestant">
                            <strong>{{ row.teamName || row.userName || '—' }}</strong>
                            <span>
                              <template v-if="row.teamName && row.userName && row.teamName !== row.userName">{{ row.userName }} · </template>
                              {{ row.studentNo || '—' }}
                              <template v-if="row.college"> · {{ row.college }}</template>
                            </span>
                          </div>
                          <div class="score-readout">
                            <span v-if="row.resultStatus && row.resultStatus !== 'NORMAL'" class="score-status-text">
                              {{ statusNames[row.resultStatus] }}
                            </span>
                            <template v-else-if="row.score != null">
                              <strong>{{ row.score }}</strong>
                              <small v-if="row.unit">{{ row.unit }}</small>
                            </template>
                            <span v-else>{{ row.scoreText || '—' }}</span>
                          </div>
                        </div>
                        <div class="score-card-meta">
                          <el-tag v-if="row.isWin === 1" size="small" type="success" effect="plain">胜</el-tag>
                          <el-tag v-else-if="row.isWin === 0" size="small" type="danger" effect="plain">负</el-tag>
                          <span v-if="row.points != null && row.points > 0">积分 {{ row.points }}</span>
                          <span v-if="row.scoreText && row.score != null">{{ row.scoreText }}</span>
                        </div>
                        <footer v-if="canEditScoreRow(row) || canWithdrawRow(row) || canSubmitRecord(row)" class="score-card-foot">
                          <template v-if="canEditScoreRow(row)">
                            <el-button type="primary" link size="small" @click="handleEdit(row)">编辑成绩</el-button>
                            <el-button v-if="!row.published" type="danger" link size="small" @click="handleDelete(row)">删除</el-button>
                          </template>
                          <el-button v-if="canWithdrawRow(row)" type="warning" link size="small"
                            @click="withdrawPublication(row)">撤回发布</el-button>
                          <el-button v-if="canSubmitRecord(row)" type="warning" link size="small" @click="submitRecord(row)">提报校纪录</el-button>
                        </footer>
                      </article>
                    </div>
                  </section>
                </div>

                <div v-else class="score-card-grid">
                  <article v-for="row in tableData" :key="row.id" class="score-card"
                    :class="[row.ranking && row.ranking <= 3 ? `is-rank-${row.ranking}` : '', { 'is-unpublished': !row.published }]">
                    <header class="score-card-head">
                      <div class="score-rank-badge">
                        <span v-if="row.ranking === 1">🥇 第 1 名</span>
                        <span v-else-if="row.ranking === 2">🥈 第 2 名</span>
                        <span v-else-if="row.ranking === 3">🥉 第 3 名</span>
                        <span v-else-if="row.ranking != null">第 {{ row.ranking }} 名</span>
                        <span v-else>待排定名次</span>
                      </div>
                      <el-tag size="small" :type="row.published ? 'success' : 'warning'" round>
                        {{ row.published ? '已发布' : '未发布' }}
                      </el-tag>
                    </header>
                    <div class="score-card-main">
                      <div class="score-contestant">
                        <strong>{{ row.teamName || row.userName || '—' }}</strong>
                        <span>
                          <template v-if="row.teamName && row.userName && row.teamName !== row.userName">{{ row.userName }} · </template>
                          {{ row.studentNo || '—' }}
                          <template v-if="row.college"> · {{ row.college }}</template>
                        </span>
                      </div>
                      <div class="score-readout">
                        <span v-if="row.resultStatus && row.resultStatus !== 'NORMAL'" class="score-status-text">
                          {{ statusNames[row.resultStatus] }}
                        </span>
                        <template v-else-if="row.score != null">
                          <strong>{{ row.score }}</strong>
                          <small v-if="row.unit">{{ row.unit }}</small>
                        </template>
                        <span v-else>{{ row.scoreText || '—' }}</span>
                      </div>
                    </div>
                    <div class="score-card-meta">
                      <span class="score-meta-project">{{ row.sportItemName || '—' }}</span>
                      <el-tag v-if="row.isWin === 1" size="small" type="success" effect="plain">胜</el-tag>
                      <el-tag v-else-if="row.isWin === 0" size="small" type="danger" effect="plain">负</el-tag>
                      <span v-if="row.points != null && row.points > 0">积分 {{ row.points }}</span>
                      <span v-if="row.scoreText && row.score != null">{{ row.scoreText }}</span>
                    </div>
                    <footer v-if="canEditScoreRow(row) || canWithdrawRow(row) || canSubmitRecord(row)" class="score-card-foot">
                      <template v-if="canEditScoreRow(row)">
                        <el-button type="primary" link size="small" @click="handleEdit(row)">编辑成绩</el-button>
                        <el-button v-if="!row.published" type="danger" link size="small" @click="handleDelete(row)">删除</el-button>
                      </template>
                      <el-button v-if="canWithdrawRow(row)" type="warning" link size="small"
                        @click="withdrawPublication(row)">撤回发布</el-button>
                      <el-button v-if="canSubmitRecord(row)" type="warning" link size="small" @click="submitRecord(row)">提报校纪录</el-button>
                    </footer>
                  </article>
                </div>
              </template>
              <el-empty v-else-if="!loading" :image-size="68" description="所选项目暂无成绩记录" />
            </div>

            <!-- 数据表格视图 -->
            <el-table v-else :data="tableData" v-loading="loading" class="management-table">
              <el-table-column label="参赛者 / 队伍" min-width="145">
                <template #default="{ row }">
                  <strong>{{ row.teamName || row.userName || '—' }}</strong>
                  <div v-if="row.teamName && row.userName && row.teamName !== row.userName" class="result-row-name">
                    {{ row.userName }}
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="成绩" width="120">
                <template #default="{ row }">
                  <span v-if="row.resultStatus && row.resultStatus !== 'NORMAL'">{{ statusNames[row.resultStatus] }}</span>
                  <strong v-else-if="row.score != null">{{ row.score }}{{ row.unit ? ' ' + row.unit : '' }}</strong>
                  <span v-else>{{ row.scoreText || '—' }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="ranking" label="名次" width="84">
                <template #default="{ row }">
                  <el-tag v-if="row.ranking === 1" type="warning">🥇 第1名</el-tag>
                  <el-tag v-else-if="row.ranking === 2" type="info">🥈 第2名</el-tag>
                  <el-tag v-else-if="row.ranking === 3" type="danger">🥉 第3名</el-tag>
                  <span v-else>{{ row.ranking == null ? '—' : '第' + row.ranking + '名' }}</span>
                </template>
              </el-table-column>
              <el-table-column label="发布状态" width="106">
                <template #default="{ row }">
                  <el-tag :type="row.published ? 'success' : 'warning'">{{ row.published ? '已发布' : '未发布' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column v-if="shouldGroupScores" prop="sportItemName" label="运动项目" min-width="120" />
              <el-table-column v-if="!queryParams.eventId" prop="eventName" label="赛事名称" min-width="140" show-overflow-tooltip />
              <el-table-column prop="scoreText" label="说明 / 比分" min-width="120" show-overflow-tooltip />
              <el-table-column prop="studentNo" label="学号" width="115" />
              <el-table-column v-if="showScoreActionColumn" label="操作"
                :width="userStore.isProjectResponsible ? 185 : 98" fixed="right">
                <template #default="{ row }">
                  <template v-if="canEditScoreRow(row)">
                    <el-button type="primary" link @click="handleEdit(row)">编辑</el-button>
                    <el-button v-if="!row.published" type="danger" link @click="handleDelete(row)">删除</el-button>
                  </template>
                  <el-button v-if="canWithdrawRow(row)" type="warning" link
                    @click="withdrawPublication(row)">撤回发布</el-button>
                  <el-button v-if="canSubmitRecord(row)" type="primary" link @click="submitRecord(row)">提报校纪录</el-button>
                </template>
              </el-table-column>
            </el-table>

            <el-pagination
              v-if="total > queryParams.size"
              class="mt-20"
              v-model:current-page="queryParams.current"
              v-model:page-size="queryParams.size"
              :page-sizes="[10, 20, 50, 100]"
              :total="total"
              layout="total, sizes, prev, pager, next"
              @size-change="loadData"
              @current-change="loadData"
            />
          </div>

          <!-- 同一工作区内的场次比分：仅当前勾选的对抗项目显示，不再做顶层 Tab -->
          <section v-if="selectedMatchProjectIds.length" class="score-inline-match-section">
            <div class="score-board-toolbar">
              <div class="score-toolbar-left">
                <strong>场次比分</strong>
                <span class="score-count-pill">共 {{ matchTotal }} 场</span>
                <span class="score-scope-hint">同一项目下的每一场对阵；录完后可汇总生成最终成绩</span>
              </div>
              <el-button v-if="canSyncSelectedProject" type="primary" size="small" plain
                :loading="syncingMatches" @click="syncFromMatches()">汇总生成最终成绩</el-button>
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
                  <span v-else class="management-meta">{{ row.eventStatus === 2 ? '待赛事开赛' : row.eventStatus === 4 ? '赛事已结束' : row.matchesPublished === false ? '待发布对阵' : isProjectFullyPublished(row.sportItemId) ? '成绩已发布 · 撤回后可修改' : '暂不可修改' }}</span>
                </footer>
              </article>
              </div>
              <el-empty v-else-if="!matchLoading" :image-size="70" description="所选项目暂无对阵场次" />
            </div>
            <el-pagination
              v-if="matchTotal > matchQuery.size"
              class="mt-20"
              v-model:current-page="matchQuery.current"
              v-model:page-size="matchQuery.size"
              :page-sizes="[10, 20, 50, 100]"
              :total="matchTotal"
              layout="total, sizes, prev, pager, next"
              @size-change="loadMatchScores"
              @current-change="loadMatchScores"
            />
          </section>
        </template>
      </EventProjectSplitLayout>
    </template>

    <!-- 嵌入式工作台或对抗场次比分视图 -->
    <el-card v-else shadow="never" :class="isCompactHost ? 'embedded-card' : 'management-panel'">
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

      <div v-if="!isEmbedded && userStore.isCoach && userStore.historicalProjects.length" class="assigned-quick-bar">
        <span class="assigned-quick-label">曾经负责的项目（历史回看）</span>
        <div class="assigned-quick-list">
          <button v-for="project in userStore.historicalProjects" :key="`hist-${project.id}`" type="button"
            class="assigned-quick-chip"
            :class="{ 'is-active': queryParams.eventId === project.eventId && queryParams.sportItemId === project.id }"
            @click="selectAssignedProject(project)">
            <span class="chip-title">{{ project.name }}</span>
            <span class="chip-event">{{ project.eventName }}</span>
            <el-tag size="small" type="info" effect="plain">历史负责</el-tag>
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
            :disabled="!queryParams.eventId" :loading="loadingProjects" clearable filterable @change="search">
            <el-option v-for="item in sportItemOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="userStore.isStaff" label="发布状态">
          <el-select v-model="queryParams.published" class="result-status-filter" placeholder="全部状态" clearable @change="search">
            <el-option label="已发布" :value="true" />
            <el-option label="成绩未发布" :value="false" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button @click="resetQuery">重置</el-button>
        </el-form-item>
      </el-form>

      <!-- 操作按钮 -->
      <div class="mb-10 score-action-bar">
        <div class="score-action-left">
          <el-button v-if="canEditProjectScores" type="primary" :disabled="!managedProjects.length" @click="handleAdd">
            <el-icon><Plus /></el-icon>录入成绩
          </el-button>
          <el-button type="success" @click="handleExport">
            <el-icon><Download /></el-icon>导出成绩
          </el-button>
          <el-button v-if="canEditProjectScores" type="warning" :disabled="!managedProjects.length" @click="handleImport">
            <el-icon><Upload /></el-icon>导入成绩
          </el-button>
          <el-button v-if="canSyncSelectedProject" type="primary" plain :loading="syncingMatches" @click="syncFromMatches()">
            从对抗比分汇总成绩
          </el-button>
          <el-button v-if="canEditProjectScores" type="primary" :disabled="!canPublishSelectedProject"
            :loading="batchPublishLoading" @click="handlePublishAction">发布成绩</el-button>
        </div>
        <el-radio-group v-model="scoreViewMode" size="small" aria-label="成绩展示视图">
          <el-radio-button value="cards">榜单卡片</el-radio-button>
          <el-radio-button value="table">数据表格</el-radio-button>
        </el-radio-group>
      </div>

      <!-- 榜单卡片视图 -->
      <div v-if="scoreViewMode === 'cards'" v-loading="loading" class="score-card-stage">
        <div v-if="tableData.length" class="score-card-grid">
          <article v-for="row in tableData" :key="row.id" class="score-card"
            :class="[row.ranking && row.ranking <= 3 ? `is-rank-${row.ranking}` : '', { 'is-unpublished': !row.published }]">
            <header class="score-card-head">
              <div class="score-rank-badge">
                <span v-if="row.ranking === 1">🥇 第 1 名</span>
                <span v-else-if="row.ranking === 2">🥈 第 2 名</span>
                <span v-else-if="row.ranking === 3">🥉 第 3 名</span>
                <span v-else-if="row.ranking != null">第 {{ row.ranking }} 名</span>
                <span v-else>待排定名次</span>
              </div>
              <el-tag size="small" :type="row.published ? 'success' : 'warning'" round>
                {{ row.published ? '已发布' : '未发布' }}
              </el-tag>
            </header>

            <div class="score-card-main">
              <div class="score-contestant">
                <strong>{{ row.teamName || row.userName || '—' }}</strong>
                <span>
                  <template v-if="row.teamName && row.userName && row.teamName !== row.userName">{{ row.userName }} · </template>
                  {{ row.studentNo || '—' }}
                </span>
              </div>
              <div class="score-readout">
                <span v-if="row.resultStatus && row.resultStatus !== 'NORMAL'" class="score-status-text">
                  {{ statusNames[row.resultStatus] }}
                </span>
                <template v-else-if="row.score != null">
                  <strong>{{ row.score }}</strong>
                  <small v-if="row.unit">{{ row.unit }}</small>
                </template>
                <span v-else>{{ row.scoreText || '—' }}</span>
              </div>
            </div>

            <div class="score-card-meta">
              <span class="score-meta-project">{{ row.sportItemName || '—' }}</span>
              <span v-if="!isEmbedded">{{ row.eventName || '—' }}</span>
              <el-tag v-if="row.isWin === 1" size="small" type="success" effect="plain">胜</el-tag>
              <el-tag v-else-if="row.isWin === 0" size="small" type="danger" effect="plain">负</el-tag>
              <span v-if="row.points != null && row.points > 0">积分 {{ row.points }}</span>
              <span v-if="row.scoreText && row.score != null">{{ row.scoreText }}</span>
            </div>

            <footer v-if="canEditScoreRow(row) || canWithdrawRow(row) || canSubmitRecord(row)" class="score-card-foot">
              <template v-if="canEditScoreRow(row)">
                <el-button type="primary" link size="small" @click="handleEdit(row)">编辑成绩</el-button>
                <el-button v-if="!row.published" type="danger" link size="small" @click="handleDelete(row)">删除</el-button>
              </template>
              <el-button v-if="canWithdrawRow(row)" type="warning" link size="small"
                @click="withdrawPublication(row)">撤回发布</el-button>
              <el-button v-if="canSubmitRecord(row)" type="warning" link size="small" @click="submitRecord(row)">提报校纪录</el-button>
            </footer>
          </article>
        </div>
        <el-empty v-else-if="!loading" description="暂无符合条件的成绩记录" />
      </div>

      <!-- 数据表格 -->
      <el-table v-else :data="tableData" v-loading="loading" class="management-table">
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
        <el-table-column v-if="showScoreActionColumn" label="操作"
          :width="userStore.isProjectResponsible ? 185 : 108" fixed="right">
          <template #default="{ row }">
            <template v-if="canEditScoreRow(row)">
              <el-button type="primary" link @click="handleEdit(row)">编辑</el-button>
              <el-button v-if="!row.published" type="danger" link @click="handleDelete(row)">删除</el-button>
            </template>
            <el-button v-if="canWithdrawRow(row)" type="warning" link
              @click="withdrawPublication(row)">撤回发布</el-button>
            <el-button v-if="canSubmitRecord(row)" type="primary" link @click="submitRecord(row)">提报校纪录</el-button>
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
            <el-select v-model="matchQuery.eventId" class="result-event-filter" placeholder="全部赛事"
              clearable filterable @change="onMatchEventChange">
              <el-option v-for="item in matchEventOptions" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="对抗项目">
            <el-select v-model="matchQuery.sportItemId" class="result-item-filter" placeholder="全部项目"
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
        <div v-if="canEditProjectScores" class="mb-10">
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
                <span v-else class="management-meta">{{ row.eventStatus === 2 ? '待赛事开赛' : row.eventStatus === 4 ? '赛事已结束' : row.matchesPublished === false ? '待发布对阵' : isProjectFullyPublished(row.sportItemId) ? '成绩已发布 · 撤回后可修改' : '暂不可修改' }}</span>
              </footer>
            </article>
          </div>
          <el-empty v-else-if="!matchLoading" :image-size="70" description="暂无对阵场次" />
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
import { ref, reactive, computed, onMounted, onUnmounted, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox, FormInstance, FormRules, UploadInstance } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { get, post, put, del } from '@/utils/request'
import service from '@/utils/request'
import LeaderboardTable, { type LeaderboardRow } from './LeaderboardTable.vue'
import EventProjectSplitLayout, { type SplitEventItem, type SplitProjectItem } from '@/components/EventProjectSplitLayout.vue'
import type { AssignedProject } from '@/types/auth'
import { assignedProjectProgress, scoreModeLabel } from '@/utils/projectStatus'

const props = defineProps<{ embeddedEventId?: number; eventStatus?: number; inCenter?: boolean; active?: boolean }>()
const isEmbedded = computed(() => !!props.embeddedEventId)
const isCompactHost = computed(() => isEmbedded.value || !!props.inCenter)

function isRowEventOngoing(row: any) {
  const status = row?.eventStatus ?? props.eventStatus
  return status == null ? !isEmbedded.value : status === 3
}

function canEditScoreRow(row: any) {
  if (!userStore.managesProject(row.sportItemId)) return false
  const status = row?.eventStatus ?? props.eventStatus
  // 已发布的结果必须先撤回才能修改；进行中或已结束未发布时负责人都可编辑
  return (status === 3 || status === 4) && row.published === false
}

function canWithdrawRow(row: any) {
  return row.published && isRowEventOngoing(row)
    && (userStore.isEventOrganizer || userStore.managesProject(row.sportItemId))
}

const showScoreActionColumn = computed(() => {
  if (isEmbedded.value && props.eventStatus != null && props.eventStatus !== 3) return false
  return userStore.isProjectResponsible || userStore.isEventOrganizer
})

const userStore = useUserStore()
const route = useRoute()
const activeTab = ref<'scores' | 'matches'>('scores')
const scoreViewMode = ref<'cards' | 'table'>('cards')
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
const loadingEvents = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
const eventOptions = ref<any[]>([])
const entryProjects = ref<any[]>([])
const sportItemOptions = ref<any[]>([])
const selectedProjectIds = ref<number[]>([])
const keyword = ref('')
let keywordTimer: number | undefined
const loadingProjects = ref(false)

// 成绩页顶层按职责范围拆分：当前负责 = 本人现负责且赛事未结束；其余（已结束的负责项目 + 历史经手项目）= 历史负责
type ScoreScope = 'current' | 'history'
const scoreScope = ref<ScoreScope>('current')
const rawEntryProjects = ref<any[]>([])
const rawEventOptions = ref<any[]>([])

function isCurrentScoreProject(project: any) {
  return userStore.managesProject(project.id) && project.eventStatus !== 4
}

// 只取当前勾选项目里的对抗项目，用于同一个成绩工作区中的场次比分板块
const selectedMatchProjectIds = computed(() => {
  const ids = new Set(selectedProjectIds.value)
  return entryProjects.value.filter(p => ids.has(p.id) && p.scoreType === 'WIN_LOSS').map(p => p.id)
})
const scoreScopeCounts = computed(() => {
  let current = 0
  let history = 0
  for (const project of rawEntryProjects.value) {
    if (isCurrentScoreProject(project)) current += 1
    else history += 1
  }
  return { current, history }
})

// 可写项目：进行中的负责项目 + 已结束但仍有未发布/未录成绩的负责项目（完成后只读）
const editableAssignedProjectIds = computed(() => new Set(
  userStore.assignedProjects
    .filter(p => p.eventStatus === 3 || (p.eventStatus === 4 && p.approvedCount > 0
      && (p.resultCount === 0 || p.publishedCount < p.resultCount)))
    .map(p => p.id)
))
const canEditProjectScores = computed(() =>
  userStore.isProjectResponsible
  && (isEmbedded.value || scoreScope.value === 'current' || editableAssignedProjectIds.value.size > 0)
)

function applyScoreScopeFilter() {
  if (isEmbedded.value || !userStore.isCoach) {
    entryProjects.value = rawEntryProjects.value
    eventOptions.value = rawEventOptions.value
    return
  }
  entryProjects.value = rawEntryProjects.value.filter(project =>
    (scoreScope.value === 'current') === isCurrentScoreProject(project))
  const eventIds = new Set(entryProjects.value.map(project => project.eventId))
  // 进行中的赛事优先放在最前，默认先进入可录成绩的赛事；同状态按最新赛事排序
  eventOptions.value = rawEventOptions.value
    .filter(event => eventIds.has(event.id))
    .slice()
    .sort((a, b) => Number(b.status === 3) - Number(a.status === 3) || Number(b.id) - Number(a.id))
}

function syncScoreScopeForEvent(eventId: number | null | undefined, sportItemId?: number | null) {
  if (!eventId || isEmbedded.value || !userStore.isCoach) return
  const sameEvent = rawEntryProjects.value.filter(p => p.eventId === eventId)
  const project = (sportItemId ? rawEntryProjects.value.find(p => p.id === sportItemId) : null)
    ?? sameEvent.find(isCurrentScoreProject) ?? sameEvent[0]
  if (!project) return
  const next: ScoreScope = isCurrentScoreProject(project) ? 'current' : 'history'
  if (next !== scoreScope.value) {
    scoreScope.value = next
    applyScoreScopeFilter()
  }
}

const splitEvents = computed<SplitEventItem[]>(() =>
  eventOptions.value.map(ev => ({
    id: ev.id,
    name: ev.name,
    status: ev.status,
    sportItemCount: entryProjects.value.filter(p => p.eventId === ev.id).length
  }))
)

const splitProjects = computed<SplitProjectItem[]>(() =>
  sportItemOptions.value.map(p => ({
    id: p.id,
    name: p.name,
    participationMode: p.participationMode,
    badge: !userStore.isEventOrganizer && userStore.managesProject(p.id) ? '我负责' : undefined
  }))
)

const isAllSplitProjectsSelected = computed(() =>
  sportItemOptions.value.length > 0 && selectedProjectIds.value.length === sportItemOptions.value.length
)

const shouldGroupScores = computed(() => {
  if (isEmbedded.value) return !queryParams.sportItemId
  return !queryParams.eventId || selectedProjectIds.value.length !== 1
})

const groupedScores = computed(() => {
  const map = new Map<string, { key: string; eventId: number; eventName: string; sportItemId: number; sportItemName: string; rows: any[] }>()
  for (const r of tableData.value) {
    const key = `${r.eventId}-${r.sportItemId}`
    let g = map.get(key)
    if (!g) {
      g = {
        key,
        eventId: r.eventId,
        eventName: r.eventName || '—',
        sportItemId: r.sportItemId,
        sportItemName: r.sportItemName || '运动项目',
        rows: []
      }
      map.set(key, g)
    }
    g.rows.push(r)
  }
  return Array.from(map.values())
})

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
const batchPublishLoading = ref(false)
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

const managedProjects = computed(() => entryProjects.value.filter(p =>
  p.eventId === queryParams.eventId
  && userStore.managesProject(p.id) && editableAssignedProjectIds.value.has(p.id)
  && !isProjectFullyPublished(p.id)))
const managedEventOptions = computed(() => Array.from(new Map(managedProjects.value.map(p => [p.eventId, {
  id: p.eventId, name: p.eventName
}])).values()))
// 对抗场次筛选使用当前 scope 内的项目（当前负责 / 历史负责）
const matchEventOptions = computed(() => Array.from(new Map(entryProjects.value.map(p => [p.eventId, {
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
const matchItemOptions = computed(() => entryProjects.value.filter(p =>
  (!matchQuery.eventId || p.eventId === matchQuery.eventId) && p.scoreType === 'WIN_LOSS'
))
const canSyncSelectedProject = computed(() => {
  if (!canEditProjectScores.value || !queryParams.eventId || !queryParams.sportItemId) return false
  if (!userStore.managesProject(queryParams.sportItemId)) return false
  if (isProjectFullyPublished(queryParams.sportItemId)) return false
  if (!editableAssignedProjectIds.value.has(queryParams.sportItemId)) return false
  const project = entryProjects.value.find(p => p.id === queryParams.sportItemId)
  if (!project) return false
  return project.scoreType === 'WIN_LOSS' || project.competitionFormat === 'KNOCKOUT' || project.competitionFormat === 'ROUND_ROBIN'
})
const canPublishSelectedProject = computed(() => {
  if (!canEditProjectScores.value || !queryParams.eventId || !selectedProjectIds.value.length) return false
  // 单选项目：沿用原来的项目发布预览；多选：弹出批量发布确认，可以一次发布多个项目
  return selectedProjectIds.value.some(id => userStore.managesProject(id) && editableAssignedProjectIds.value.has(id))
})

function readRouteId(val: unknown) {
  const n = typeof val === 'string' ? Number(val) : NaN
  return Number.isSafeInteger(n) && n > 0 ? n : null
}

function applyScoreRouteFilters(query: typeof route.query) {
  const eventId = readRouteId(query.eventId)
  const sportItemId = readRouteId(query.sportItemId)
  syncScoreScopeForEvent(eventId, sportItemId)
  if (eventId) {
    queryParams.eventId = eventId
    sportItemOptions.value = entryProjects.value.filter(project => project.eventId === eventId)
    if (sportItemId && sportItemOptions.value.some(p => p.id === sportItemId)) {
      queryParams.sportItemId = sportItemId
      selectedProjectIds.value = [sportItemId]
    } else {
      queryParams.sportItemId = null
      selectedProjectIds.value = sportItemOptions.value.map(p => p.id)
    }
  } else if (!isEmbedded.value && eventOptions.value.length && queryParams.eventId === null) {
    const firstEventId = eventOptions.value[0].id
    queryParams.eventId = firstEventId
    sportItemOptions.value = entryProjects.value.filter(project => project.eventId === firstEventId)
    selectedProjectIds.value = sportItemOptions.value.map(p => p.id)
    queryParams.sportItemId = selectedProjectIds.value.length === 1 ? selectedProjectIds.value[0] : null
  }
}

onUnmounted(() => {
  if (keywordTimer) window.clearTimeout(keywordTimer)
})

onMounted(async () => {
  await loadEventOptions()
  if (isEmbedded.value && props.embeddedEventId) {
    queryParams.eventId = props.embeddedEventId
    sportItemOptions.value = entryProjects.value.filter(project => project.eventId === props.embeddedEventId)
    void loadData()
    return
  }
  applyScoreRouteFilters(route.query)
  void loadData()
  if (selectedMatchProjectIds.value.length) void loadMatchScores()
})

watch(() => props.embeddedEventId, id => {
  if (!id) return
  queryParams.eventId = id
  queryParams.sportItemId = null
  sportItemOptions.value = entryProjects.value.filter(project => project.eventId === id)
  queryParams.current = 1
  void loadData()
})

watch(() => props.active, active => {
  const eventId = props.embeddedEventId
  if (!active || !eventId) return
  void loadData()
  void loadEventOptions().then(() => {
    sportItemOptions.value = entryProjects.value.filter(project => project.eventId === eventId)
  })
})

watch(() => route.query, query => {
  if (isEmbedded.value || route.name !== 'Results' || !userStore.isCoach) return
  if (query.tab === 'published' || query.tab === 'records') return
  if (query.eventId || query.sportItemId) {
    applyScoreRouteFilters(query)
    queryParams.current = 1
    void loadData()
    if (selectedMatchProjectIds.value.length) void loadMatchScores()
  }
})

function handleSplitSelectEvent(eventId: number | null) {
  queryParams.eventId = eventId
  queryParams.current = 1
  if (!eventId) {
    sportItemOptions.value = []
    selectedProjectIds.value = []
    queryParams.sportItemId = null
    void loadData()
    return
  }
  sportItemOptions.value = entryProjects.value.filter(project => project.eventId === eventId)
  selectedProjectIds.value = sportItemOptions.value.map(p => p.id)
  queryParams.sportItemId = selectedProjectIds.value.length === 1 ? selectedProjectIds.value[0] : null
  void loadData()
}

function handleSplitProjectIdsChange(ids: number[]) {
  selectedProjectIds.value = ids
  queryParams.sportItemId = ids.length === 1 ? ids[0] : null
  queryParams.current = 1
  if (queryParams.eventId && sportItemOptions.value.length > 0 && ids.length === 0) {
    tableData.value = []
    total.value = 0
    return
  }
  void loadData()
}

function focusSingleScoreProject(eventId: number, sportItemId: number) {
  queryParams.eventId = eventId
  sportItemOptions.value = entryProjects.value.filter(project => project.eventId === eventId)
  selectedProjectIds.value = [sportItemId]
  queryParams.sportItemId = sportItemId
  queryParams.current = 1
  void loadData()
}

function setPublishedFilter(val: boolean | undefined) {
  if (queryParams.published === val) return
  queryParams.published = val
  search()
}

function onKeywordInput() {
  if (keywordTimer) window.clearTimeout(keywordTimer)
  keywordTimer = window.setTimeout(() => {
    search()
  }, 240)
}

function onKeywordClear() {
  if (keywordTimer) window.clearTimeout(keywordTimer)
  search()
}

function selectEmbeddedProject(sportItemId: number | null) {
  queryParams.sportItemId = sportItemId
  search()
}

watch(() => selectedMatchProjectIds.value.join(','), () => {
  matchQuery.current = 1
  if (!isEmbedded.value && userStore.isCoach && selectedMatchProjectIds.value.length) void loadMatchScores()
})

function selectAssignedProject(project: AssignedProject) {
  activeTab.value = 'scores'
  queryParams.eventId = project.eventId
  sportItemOptions.value = entryProjects.value.filter(item => item.eventId === project.eventId)
  queryParams.sportItemId = project.id
  selectedProjectIds.value = [project.id]
  search()
}

const selectedEventStatus = computed(() => eventOptions.value.find(e => e.id === queryParams.eventId)?.status ?? null)
const showRegistrationHint = computed(() => scoreScope.value === 'current' && selectedEventStatus.value === 2)
// 可导出模板的项目：当前已勾选且仍由本人负责（历史仅查看的项目不允许导出）
const exportScoreProjects = computed(() => {
  const ids = new Set(selectedProjectIds.value)
  return entryProjects.value.filter(p => ids.has(p.id) && userStore.managesProject(p.id))
})

function onScoreScopeChange(name: string | number) {
  const next: ScoreScope = name === 'history' ? 'history' : 'current'
  scoreScope.value = next
  queryParams.eventId = null
  queryParams.sportItemId = null
  queryParams.current = 1
  sportItemOptions.value = []
  selectedProjectIds.value = []
  matchQuery.eventId = null
  matchQuery.sportItemId = null
  matchQuery.scheduleId = null
  matchQuery.current = 1
  applyScoreScopeFilter()
  applyScoreRouteFilters({})
  void loadData()
  if (selectedMatchProjectIds.value.length) void loadMatchScores()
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

function isProjectFullyPublished(sportItemId: number) {
  const project = userStore.assignedProjects.find(p => p.id === sportItemId)
  return !!project && project.resultCount > 0 && project.publishedCount >= project.resultCount
}

function canScoreMatch(row: any) {
  return userStore.managesProject(row.sportItemId) && scoreScope.value === 'current'
    && !isProjectFullyPublished(row.sportItemId)
    && row.status !== 4 && row.matchesPublished !== false && row.eventStatus === 3
}

async function loadMatchScores() {
  matchLoading.value = true
  try {
    const params: Record<string, any> = { ...matchQuery, onlyMine: false }
    if (userStore.isCoach) {
      if (!selectedMatchProjectIds.value.length) {
        matchRows.value = []
        matchTotal.value = 0
        return
      }
      params.sportItemIds = selectedMatchProjectIds.value.join(',')
    }
    const res = await get('/matches', params)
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
  loadingEvents.value = true
  try {
    const res = await get('/results/entry-projects')
    if (res.code === 200) {
      rawEntryProjects.value = res.data || []
      rawEventOptions.value = Array.from(new Map(rawEntryProjects.value.map(project => [project.eventId, {
        id: project.eventId, name: project.eventName, status: project.eventStatus, endDate: project.endDate
      }])).values())
      if (!isEmbedded.value && userStore.isCoach) {
        const hasCurrent = rawEntryProjects.value.some(isCurrentScoreProject)
        const hasHistory = rawEntryProjects.value.some(p => !isCurrentScoreProject(p))
        if (scoreScope.value === 'current' && !hasCurrent && hasHistory) scoreScope.value = 'history'
        else if (scoreScope.value === 'history' && !hasHistory && hasCurrent) scoreScope.value = 'current'
      }
      applyScoreScopeFilter()
    }
  } finally {
    loadingEvents.value = false
  }
}

async function loadData() {
  if (!isEmbedded.value && queryParams.eventId && sportItemOptions.value.length > 0 && selectedProjectIds.value.length === 0) {
    tableData.value = []
    total.value = 0
    return
  }
  const request = ++listRequest
  loading.value = true
  try {
    const params: Record<string, any> = {
      current: queryParams.current,
      size: queryParams.size,
      eventId: queryParams.eventId || undefined,
      published: queryParams.published,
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
    const res = await get('/results', params)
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
  search()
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

// 发布按钮的智能入口：单选一个项目 → 原有预览发布弹窗；多选 → 一次确认、批量发布
async function handlePublishAction() {
  if (selectedProjectIds.value.length > 1) {
    await publishSelectedProjects()
    return
  }
  openPublication()
}

async function publishSelectedProjects() {
  if (batchPublishLoading.value) return
  const selected = entryProjects.value.filter(p => selectedProjectIds.value.includes(p.id) && userStore.managesProject(p.id))
  const statOf = (id: number) => userStore.assignedProjects.find(a => a.id === id)
  const candidates = selected.filter(p => {
    const stat = statOf(p.id)
    return !!stat && stat.resultCount > 0 && stat.publishedCount < stat.resultCount
  })
  if (!candidates.length) {
    ElMessage.info('所选项目暂无未发布成绩，无需重复发布')
    return
  }
  const skipped = selected.filter(p => !candidates.some(c => c.id === p.id))
  const lines = candidates.map(p => {
    const stat = statOf(p.id)
    return `· ${p.name}（已录 ${stat?.resultCount ?? 0} 条，已发布 ${stat?.publishedCount ?? 0} 条）`
  }).join('\n')
  const skipHint = skipped.length ? `\n${skipped.length} 个无待发布成绩的项目将自动跳过。` : ''
  const confirmed = await ElMessageBox.confirm(
    `将一次发布以下 ${candidates.length} 个项目的全部成绩：\n${lines}${skipHint}\n\n发布后学生即可查询；如需修改可先撤回发布。`,
    '批量发布成绩', { type: 'warning', confirmButtonText: '确认发布' }
  ).then(() => true, () => false)
  if (!confirmed) return
  batchPublishLoading.value = true
  let ok = 0
  const failed: string[] = []
  try {
    for (const project of candidates) {
      try {
        await put('/results/publication', null, {
          params: { eventId: queryParams.eventId, sportItemId: project.id, published: true }
        })
        ok++
      } catch {
        failed.push(project.name)
      }
    }
    if (ok) ElMessage.success(`已发布 ${ok} 个项目成绩`)
    if (failed.length) ElMessage.warning(`以下项目发布失败：${failed.join('、')}`)
    await Promise.all([loadData(), userStore.fetchUserInfo()])
  } finally {
    batchPublishLoading.value = false
  }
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
  await Promise.all([loadData(), userStore.fetchUserInfo()])
}

async function handleDelete(row: any) {
  await ElMessageBox.confirm('确定要删除该未发布的成绩记录吗？', '提示', { type: 'warning' })
  await del(`/results/${row.id}`)
  ElMessage.success('删除成功')
  await Promise.all([loadData(), userStore.fetchUserInfo()])
}

function canSubmitRecord(row: { published: boolean; resultStatus: string; score: number; sportItemName: string; eventId: number; sportItemId: number }) {
  void row
  // 校纪录改为成绩发布后系统自动比对更新，不再需要人工点“提报校纪录”
  return false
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

// 以当前选中项目的已通过参赛名单/赛程导出成绩文件（模板）；填完后再用“导入成绩”上传
async function exportBlankScoreTemplate() {
  const eventId = queryParams.eventId
  const projects = exportScoreProjects.value
  if (!eventId || !projects.length) {
    ElMessage.warning('请先选择负责的项目，再导出空白成绩模板')
    return
  }
  if (projects.length === 1) {
    const project = projects[0]
    const fileName = `${project.eventName || '赛事'}-${project.name || '项目'}-空白成绩模板.xlsx`.replace(/[\\/:*?"<>|]/g, '_')
    await downloadFile('/results/template', { eventId, sportItemId: project.id, blank: true }, fileName)
    return
  }
  const fileName = `${projects[0].eventName || '赛事'}-${projects.length}个项目-空白成绩模板.xlsx`.replace(/[\\/:*?"<>|]/g, '_')
  await downloadFile('/results/templates', { eventId, sportItemIds: projects.map(p => p.id).join(','), blank: true }, fileName)
}

function handleScoreEntryCommand(command: string) {
  if (command === 'import') {
    void handleImport()
  } else if (command === 'add') {
    void handleAdd()
  }
}

function handleScoreExportCommand(command: string) {
  if (command === 'blank') {
    void exportBlankScoreTemplate()
  } else if (command === 'scores') {
    void handleExport()
  }
}

async function handleExport() {
  if (!queryParams.eventId) {
    ElMessage.warning('请先选择赛事')
    return
  }
  const params: Record<string, any> = { eventId: queryParams.eventId }
  if (selectedProjectIds.value.length) params.sportItemIds = selectedProjectIds.value.join(',')
  await downloadFile('/results/export', params, '已录成绩明细.xlsx')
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
  background: #f8f9f7;
}

.assigned-quick-label {
  font-size: 13px;
  font-weight: 600;
  color: #1f2a30;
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
    border-color: #0f766e;
    background: #e9f6f3;
  }
}

.chip-title {
  font-size: 13px;
  font-weight: 600;
  color: #1f2a30;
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
  background: #f8f9f7;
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
  border: 1px solid var(--management-border, #dde3e1);
  border-radius: 12px;
  background: #fff;
}

.vs-match-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  strong { font-size: 14px; color: var(--management-ink, #1f2a30); margin-right: 6px; }
}

.vs-board {
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--management-soft, #f8f9f7);
}

.vs-side {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: 14px;
  color: var(--management-ink, #1f2a30);
  &.is-right { justify-content: flex-end; text-align: right; }
  &.is-winner .vs-name { font-weight: 700; color: #0f766e; }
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
  border: 1px solid var(--management-border, #dde3e1);
  font-variant-numeric: tabular-nums;
  strong { font-size: 16px; color: var(--management-ink, #1f2a30); }
}

.vs-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 12px;
  font-size: 12px;
  color: var(--management-muted, #5f7078);
}

.vs-footer {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: auto;
  padding-top: 8px;
  border-top: 1px solid var(--management-border, #dde3e1);
}
</style>

<style lang="scss" scoped>
.form-tip {
  margin-left: 10px;
  color: #94a3b8;
  font-size: 12px;
}

.score-kpi-strip {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(165px, 1fr));
  gap: 12px;
  margin-bottom: 18px;
}

.score-kpi-card {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  padding: 13px 16px;
  border: 1px solid #e3eded;
  border-radius: 12px;
  background: #fbfdfd;
  text-align: left;
  font: inherit;
  cursor: pointer;
  transition: border-color .16s, transform .16s, box-shadow .16s;
  &:hover { border-color: #9ecfc2; transform: translateY(-1px); box-shadow: 0 4px 14px rgb(20 68 62 / 6%); }
  &.is-active { border-color: #0f766e; background: #eef7f3; }
  &.is-success .kpi-value { color: #28765d; }
  &.is-warning .kpi-value { color: #b7802c; }
  &.is-gold .kpi-value { color: #a1701e; }
  .kpi-label { font-size: 12px; color: #6c828a; }
  .kpi-value { font-size: 24px; line-height: 1.2; font-weight: 700; color: #1f2a30; }
  .kpi-sub { font-size: 12px; color: #8c9fa6; }
}

.score-action-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.score-action-left {
  display: flex;
  flex-wrap: wrap;
  gap: 9px;
}

.score-card-stage {
  min-height: 120px;
}

.score-card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(290px, 1fr));
  gap: 14px;
}

.score-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 16px;
  border: 1px solid #e3eded;
  border-radius: 12px;
  background: #fff;
  transition: border-color .16s, box-shadow .16s;
  &:hover { border-color: #9ecfc2; box-shadow: 0 6px 18px rgb(20 68 62 / 6%); }
  &.is-rank-1 { border-top: 3px solid #d49a2a; background: linear-gradient(180deg, #fffcf2 0%, #fff 40%); }
  &.is-rank-2 { border-top: 3px solid #8a9ba8; }
  &.is-rank-3 { border-top: 3px solid #c97d5d; }
  &.is-unpublished { border-left: 3px solid #d49a3a; }
}

.score-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.score-rank-badge {
  font-size: 13px;
  font-weight: 700;
  color: #36505a;
}

.score-card-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.score-contestant {
  min-width: 0;
  strong { display: block; font-size: 16px; color: #1f2a30; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  span { display: block; font-size: 12px; color: #7e939b; margin-top: 2px; }
}

.score-readout {
  display: inline-flex;
  align-items: baseline;
  gap: 3px;
  padding: 6px 10px;
  border-radius: 8px;
  background: #f1f8f6;
  border: 1px solid #d7ebe5;
  font-variant-numeric: tabular-nums;
  flex: none;
  strong { font-size: 20px; font-weight: 800; color: #167b70; }
  small { font-size: 12px; color: #567d76; font-weight: 600; }
}

.score-status-text {
  font-size: 13px;
  font-weight: 600;
  color: #b0565c;
}

.score-card-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 10px;
  font-size: 12px;
  color: #748b94;
}

.score-meta-project {
  font-weight: 600;
  color: #3b5863;
}

.score-card-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  margin-top: auto;
  padding-top: 8px;
  border-top: 1px solid #edf3f3;
}

.result-role-tabs-wrap {
  margin-bottom: 12px;
  padding: 0 16px;
  border: 1px solid #dde3e1;
  border-radius: 12px;
  background: #fff;
}

.result-role-tabs :deep(.el-tabs__header) {
  margin-bottom: 0;
}

.score-split-board {
  border: 1px solid #dde3e1;
  border-radius: 14px;
  background: #fff;
  padding: 16px;
  box-shadow: 0 3px 14px rgb(24 55 61 / 3%);
}

.score-board-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px 14px;
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px solid #eef1f0;
}

.score-toolbar-left {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  strong { font-size: 15px; color: #1f2a30; }
}

.score-count-pill {
  padding: 2px 9px;
  border-radius: 999px;
  background: #eef7f3;
  color: #0f766e;
  font-size: 12px;
  font-weight: 600;
}

.score-scope-hint {
  font-size: 12px;
  color: #6d848c;
}

.score-toolbar-right {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.score-pub-pills {
  display: inline-flex;
  padding: 2px;
  border-radius: 8px;
  background: #f2f7f6;
  border: 1px solid #dfeae8;
}

.score-pub-pill {
  padding: 3px 10px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: #567078;
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  &.is-active {
    background: #0f766e;
    color: #fff;
    font-weight: 600;
  }
}

.score-search-input {
  width: 210px;
}

.score-action-bar-split {
  margin-bottom: 14px;
}

.score-groups {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.score-group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
  padding-bottom: 6px;
  border-bottom: 1px dashed #e2eeec;
}

.score-group-title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  strong { font-size: 14px; color: #1f2a30; }
}

.score-group-event { font-size: 12px; color: #6f868e; }
.score-group-count {
  padding: 1px 7px;
  border-radius: 999px;
  background: #eef5f4;
  color: #4e6972;
  font-size: 12px;
}

.score-drill-btn {
  border: 0;
  background: transparent;
  color: #0f766e;
  font: inherit;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  &:hover { text-decoration: underline; }
}

@media (max-width: 820px) {
  .score-search-input { width: 165px; }
}
</style>
