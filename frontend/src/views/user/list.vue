<template>
  <div class="page-container management-page">
    <el-card shadow="never" class="management-panel">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="全部账号" name="accounts">
          <!-- 搜索表单 -->
          <el-form :inline="true" class="search-form">
            <el-form-item :label="teacherFilter ? '工号' : '学号 / 工号'">
              <el-input v-model="queryParams.studentNo" :placeholder="teacherFilter ? '输入工号' : '输入学号或工号'" clearable />
            </el-form-item>
            <el-form-item label="姓名">
              <el-input v-model="queryParams.realName" placeholder="请输入姓名" clearable />
            </el-form-item>
            <el-form-item label="角色">
              <el-select v-model="queryParams.role" aria-label="按角色筛选" placeholder="全部角色" clearable style="width: 146px">
                <el-option v-for="role in filterRoles" :key="role" :label="roleLabel(role)" :value="role" />
              </el-select>
            </el-form-item>
            <el-form-item label="学院">
              <el-select v-model="queryParams.collegeId" clearable filterable placeholder="全部学院" style="width: 160px">
                <el-option v-for="college in colleges" :key="college.id" :label="college.name" :value="college.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="状态">
              <el-select v-model="queryParams.status" placeholder="全部状态" clearable style="width: 120px">
                <el-option label="正常" :value="1" />
                <el-option label="禁用" :value="0" />
              </el-select>
            </el-form-item>
            <el-form-item>
              <el-button type="primary" @click="searchUsers">查询</el-button>
              <el-button @click="resetQuery">重置</el-button>
            </el-form-item>
          </el-form>

          <!-- 操作按钮 -->
          <div v-if="userStore.isSystemAdmin" class="mb-10">
            <el-button v-if="queryParams.role === 'COLLEGE_RESPONSIBLE'" type="primary" @click="activeTab = 'colleges'">
              指定学院负责人
            </el-button>
            <el-button v-else type="primary" @click="handleAdd()">
              <el-icon><Plus /></el-icon>{{ queryParams.role === 'TEACHER' ? '新增教师账号' : '新增用户' }}
            </el-button>
          </div>

          <!-- 数据表格 -->
          <el-table :data="tableData" v-loading="loading" class="management-table">
            <el-table-column prop="realName" label="姓名" width="100" />
            <el-table-column prop="roleName" label="角色" width="112">
              <template #default="{ row }">
                <el-tag v-if="isAssignedTeacher(row)"
                  :type="row.status === 1 ? 'success' : 'info'">学院负责人</el-tag>
                <el-tag v-else :type="getRoleType(row.role)">{{ roleLabel(row.role) || row.roleName }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="80">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'danger'">
                  {{ row.status === 1 ? '正常' : '禁用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="studentNo" :label="teacherFilter ? '工号' : '学号 / 工号'" width="120" />
            <el-table-column prop="college" label="学院" min-width="128" show-overflow-tooltip />
            <el-table-column prop="phone" label="电话" width="120" />
            <el-table-column prop="email" label="邮箱" min-width="150" show-overflow-tooltip />
            <el-table-column prop="createTime" label="创建时间" width="160" />
            <el-table-column v-if="userStore.isSystemAdmin" label="操作" width="200" fixed="right">
              <template #default="{ row }">
                <el-button type="primary" link @click="handleEdit(row)">编辑</el-button>
                <el-button type="warning" link @click="handleResetPassword(row)">重置密码</el-button>
                <el-button
                  :type="row.status === 1 ? 'danger' : 'success'"
                  link
                  @click="handleToggleStatus(row)"
                >
                  {{ row.status === 1 ? '禁用' : '启用' }}
                </el-button>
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
        </el-tab-pane>

        <el-tab-pane label="学院与负责人" name="colleges" lazy>
          <div class="college-toolbar">
            <el-input v-model="collegeSearch" clearable aria-label="查找学院或负责人"
              placeholder="搜索学院、负责人或工号" />
            <el-button v-if="userStore.isSystemAdmin" type="primary" :disabled="collegeSaving || managedCollegesLoading" @click="editCollege()">
              <el-icon><Plus /></el-icon>新增学院
            </el-button>
          </div>
          <el-table v-loading="managedCollegesLoading" :data="visibleColleges" class="management-table"
            :empty-text="collegeSearch.trim() ? '没有匹配的学院或负责人' : '暂无学院'">
            <el-table-column prop="name" label="学院名称" min-width="145" show-overflow-tooltip />
            <el-table-column label="负责人姓名" min-width="115">
              <template #default="{ row }">{{ row.responsibleTeacher?.realName || '—' }}</template>
            </el-table-column>
            <el-table-column label="负责人状态" width="108">
              <template #default="{ row }">
                <el-tag v-if="row.responsibleTeacher" :type="row.responsibleTeacher.active ? 'success' : 'danger'">
                  {{ row.responsibleTeacher.active ? '正常' : '已禁用' }}
                </el-tag>
                <el-tag v-else type="info">待指定</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="工号" min-width="95" show-overflow-tooltip>
              <template #default="{ row }">{{ row.responsibleTeacher?.workNumber || '—' }}</template>
            </el-table-column>
            <el-table-column v-if="userStore.isSystemAdmin" label="操作" width="178">
              <template #default="{ row }">
                <div class="college-actions">
                  <el-button type="primary" link :disabled="collegeSaving || responsibleSaving" @click="showResponsiblePicker(row)">
                    {{ row.responsibleTeacher ? '更换负责人' : '指定负责人' }}
                  </el-button>
                  <el-dropdown trigger="click" :disabled="collegeSaving || responsibleSaving"
                    @command="command => handleCollegeAction(row, command)">
                    <el-button link type="primary" :disabled="collegeSaving || responsibleSaving">
                      更多操作<el-icon class="el-icon--right"><ArrowDown /></el-icon>
                    </el-button>
                    <template #dropdown>
                      <el-dropdown-menu>
                        <el-dropdown-item command="rename">修改学院名称</el-dropdown-item>
                        <template v-if="row.responsibleTeacher">
                          <el-dropdown-item command="edit" divided>编辑负责人账号</el-dropdown-item>
                          <el-dropdown-item command="password">重置密码</el-dropdown-item>
                          <el-dropdown-item command="status">{{ row.responsibleTeacher.active ? '禁用账号' : '启用账号' }}</el-dropdown-item>
                          <el-dropdown-item command="clear" divided>解除负责人</el-dropdown-item>
                        </template>
                      </el-dropdown-menu>
                    </template>
                  </el-dropdown>
                </div>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="min(600px, 92vw)"
      append-to-body destroy-on-close :show-close="!submitLoading"
      :close-on-click-modal="!submitLoading" :close-on-press-escape="!submitLoading">
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="100px">
        <el-form-item v-if="createForCollege?.responsibleTeacher" label="当前负责人">
          创建后将接替 {{ createForCollege.responsibleTeacher.realName }} 担任学院负责人
        </el-form-item>
        <el-form-item v-if="formData.role !== 'TEACHER' || (editingId && !teacherWorkNumberLocked)" label="登录账号" prop="username">
          <el-input v-model="formData.username" placeholder="请输入登录账号" :disabled="!!editingId" />
        </el-form-item>
        <el-form-item label="密码" prop="password" v-if="!editingId">
          <el-input v-model="formData.password" type="password" show-password placeholder="请输入密码" />
        </el-form-item>
        <el-form-item label="姓名" prop="realName">
          <el-input v-model="formData.realName" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="角色" prop="role">
          <el-tag v-if="createForCollege || editingCollegeAccount" type="success">学院负责人</el-tag>
          <div v-else class="account-role-field">
            <el-select v-model="formData.role" placeholder="请选择">
              <el-option v-for="role in accountRoles" :key="role" :label="roleLabel(role)" :value="role" />
            </el-select>
            <div class="account-role-hint">请在「学院与负责人」中指定。</div>
          </div>
        </el-form-item>
        <el-form-item v-if="formData.role === 'STUDENT' || formData.role === 'TEACHER'"
          :label="formData.role === 'TEACHER' ? '工号' : '学号'" prop="studentNo" :required="formData.role === 'TEACHER' && !editingId">
          <el-input v-model="formData.studentNo" :placeholder="formData.role === 'TEACHER' ? '请输入工号' : '请输入学号'"
            :disabled="teacherWorkNumberLocked" maxlength="20" />
          <span v-if="formData.role === 'TEACHER' && (!editingId || teacherWorkNumberLocked)" class="responsible-status">工号用于登录</span>
        </el-form-item>
        <el-form-item label="学院" prop="collegeId" :required="formData.role === 'TEACHER'">
          <el-select v-model="formData.collegeId" filterable placeholder="请选择学院" :disabled="!!createForCollege || editingCollegeAccount">
            <el-option v-for="college in colleges" :key="college.id" :label="college.name" :value="college.id" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="!createForCollege && !editingCollegeAccount" label="班级" prop="className">
          <el-input v-model="formData.className" placeholder="请输入班级" />
        </el-form-item>
        <el-form-item label="电话" prop="phone">
          <el-input v-model="formData.phone" placeholder="请输入电话" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="formData.email" placeholder="请输入邮箱" />
        </el-form-item>
        <el-form-item label="性别" prop="gender">
          <el-radio-group v-model="formData.gender">
            <el-radio value="M">男</el-radio>
            <el-radio value="F">女</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="submitLoading" @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitLoading" @click="handleSubmit">
          {{ createForCollege ? '创建并指定负责人' : '确定' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="responsibleDialogVisible" :title="responsibleCollege?.responsibleTeacher ? '更换负责人' : '指定负责人'"
      width="min(480px, 92vw)" append-to-body :show-close="!responsibleSaving"
      :close-on-click-modal="!responsibleSaving" :close-on-press-escape="!responsibleSaving">
      <el-form v-if="responsibleCollege" v-loading="eligibleTeachersLoading" label-width="72px">
        <el-form-item label="学院">{{ responsibleCollege.name }}</el-form-item>
        <el-form-item v-if="responsibleCollege.responsibleTeacher" label="当前负责人">
          {{ responsibleCollege.responsibleTeacher.realName }}
        </el-form-item>
        <el-form-item label="教师账号">
          <el-select v-model="selectedTeacherId" filterable placeholder="按姓名或工号选择教师"
            :disabled="responsibleSaving" no-data-text="本学院暂无可选教师账号">
            <el-option v-for="teacher in eligibleTeachers" :key="teacher.id"
              :label="teacher.workNumber ? teacher.realName + ' · ' + teacher.workNumber : teacher.realName" :value="teacher.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="responsibleSaving" @click="startResponsibleAccount">新建教师账号</el-button>
        <el-button type="primary" :disabled="eligibleTeachersLoading || !selectedTeacherId" :loading="responsibleSaving"
          @click="assignResponsibleTeacher">确认指定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { useUserStore } from "@/stores/user"
import { computed, ref, reactive, onMounted, watch } from 'vue'
import { ArrowDown } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, FormInstance, FormRules } from 'element-plus'
import { del, get, post, put } from '@/utils/request'

const loading = ref(false)
const tableData = ref<any[]>([])
const total = ref(0)
type College = { id: number; name: string }
type CollegeTeacher = { id: number; realName: string; workNumber?: string; active: boolean }
type ManagedCollege = College & { responsibleTeacher: CollegeTeacher | null }
type AccountActionTarget = { id: number; realName?: string; username?: string; status: number }
type EditableAccount = AccountActionTarget & {
  username: string
  realName: string
  role: string
  studentNo?: string
  collegeId?: number
  className?: string
  phone?: string
  email?: string
  gender?: string
  collegeResponsibleTeacherId?: number
}
const colleges = ref<College[]>([])
const activeTab = ref('accounts')
const collegeSearch = ref('')
const managedColleges = ref<ManagedCollege[]>([])
const visibleColleges = computed(() => {
  const keyword = collegeSearch.value.trim().toLowerCase()
  if (!keyword) return managedColleges.value
  return managedColleges.value.filter(college =>
    [college.name, college.responsibleTeacher?.realName, college.responsibleTeacher?.workNumber]
      .some(value => value?.toLowerCase().includes(keyword))
  )
})
const collegeSaving = ref(false)
const managedCollegesLoading = ref(false)
const responsibleDialogVisible = ref(false)
const responsibleCollege = ref<ManagedCollege | null>(null)
const eligibleTeachers = ref<CollegeTeacher[]>([])
const selectedTeacherId = ref<number>()
const eligibleTeachersLoading = ref(false)
const responsibleSaving = ref(false)
const createForCollege = ref<ManagedCollege | null>(null)
const editingCollegeAccount = ref(false)
const accountRoles = ['ADMIN', 'EVENT_ADMIN', 'TEACHER', 'STUDENT'] as const
const userStore = useUserStore()
const filterRoles = ['ADMIN', 'EVENT_ADMIN', 'COLLEGE_RESPONSIBLE', 'TEACHER', 'STUDENT'] as const
const roleLabels: Record<string, string> = {
  ADMIN: '系统管理员',
  EVENT_ADMIN: '赛事组织者',
  COLLEGE_RESPONSIBLE: '学院负责人',
  TEACHER: '教师',
  STUDENT: '学生'
}

const queryParams = reactive({
  current: 1,
  size: 10,
  studentNo: '' as string | undefined,
  realName: '',
  role: '',
  collegeId: undefined as number | undefined,
  status: null as number | null
})
const teacherFilter = computed(() => ['TEACHER', 'COLLEGE_RESPONSIBLE'].includes(queryParams.role))
let userListRequest = 0

const dialogVisible = ref(false)
const dialogTitle = ref('')
const submitLoading = ref(false)
const formRef = ref<FormInstance>()
const editingId = ref<number | null>(null)
const teacherWorkNumberLocked = ref(false)

const formData = reactive({
  username: '',
  password: '',
  realName: '',
  role: 'STUDENT',
  studentNo: '',
  collegeId: undefined as number | undefined,
  className: '',
  phone: '',
  email: '',
  gender: 'M'
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入登录账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  realName: [{ required: true, message: '请输入姓名', trigger: 'blur' }],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }]
}

onMounted(() => {
  loadData()
  void loadColleges()
})

watch(activeTab, tab => {
  if (tab === 'colleges') void loadManagedColleges()
})

async function loadColleges() {
  try {
    colleges.value = (await get<College[]>('/colleges')).data
  } catch {
    // 请求错误由全局提示处理
  }
}

async function loadManagedColleges() {
  managedCollegesLoading.value = true
  try {
    managedColleges.value = (await get<ManagedCollege[]>('/colleges/management')).data
    return managedColleges.value
  } catch {
    return undefined
  } finally {
    managedCollegesLoading.value = false
  }
}

async function showResponsiblePicker(college: ManagedCollege) {
  if (eligibleTeachersLoading.value) return
  responsibleCollege.value = college
  selectedTeacherId.value = undefined
  eligibleTeachers.value = []
  responsibleDialogVisible.value = true
  eligibleTeachersLoading.value = true
  try {
    const response = await get<CollegeTeacher[]>(`/colleges/${college.id}/eligible-teachers`)
    eligibleTeachers.value = response.data.filter(teacher => teacher.id !== college.responsibleTeacher?.id)
  } catch {
    responsibleDialogVisible.value = false
  } finally {
    eligibleTeachersLoading.value = false
  }
}

function startResponsibleAccount() {
  const college = responsibleCollege.value
  if (!college) return
  responsibleDialogVisible.value = false
  handleAdd(college)
}

async function assignResponsibleTeacher() {
  const college = responsibleCollege.value
  const teacherId = selectedTeacherId.value
  if (!college || !teacherId || responsibleSaving.value) return
  responsibleSaving.value = true
  try {
    await put(`/colleges/${college.id}/responsible-teacher`, { teacherId })
    responsibleDialogVisible.value = false
    ElMessage.success('已设置学院负责人')
    await Promise.all([loadManagedColleges(), loadData()])
  } catch {
    // 请求错误由全局提示处理
  } finally {
    responsibleSaving.value = false
  }
}

async function clearResponsibleTeacher(college: ManagedCollege) {
  const teacher = college.responsibleTeacher
  if (!teacher || responsibleSaving.value) return
  responsibleSaving.value = true
  try {
    const confirmed = await ElMessageBox.confirm(
      `解除${teacher.realName}的${college.name}负责人职责？`, '解除负责人', { type: 'warning' }
    ).then(() => true, () => false)
    if (!confirmed) return
    await del(`/colleges/${college.id}/responsible-teacher/${teacher.id}`)
    ElMessage.success('已解除学院负责人')
    await Promise.all([loadManagedColleges(), loadData()])
  } catch {
    // 请求错误由全局提示处理
  } finally {
    responsibleSaving.value = false
  }
}

async function handleCollegeAction(college: ManagedCollege, command: string | number | object) {
  if (command === 'rename') {
    await editCollege(college)
    return
  }
  const teacher = college.responsibleTeacher
  if (!teacher || responsibleSaving.value) return
  const account = { id: teacher.id, realName: teacher.realName, status: teacher.active ? 1 : 0 }
  try {
    switch (command) {
      case 'edit': {
        const { data } = await get<EditableAccount>(`/users/${teacher.id}`)
        if (data.collegeResponsibleTeacherId !== teacher.id || data.collegeId !== college.id) {
          ElMessage.warning('该学院的负责人已变更，请重新选择')
          await loadManagedColleges()
          return
        }
        handleEdit(data, true)
        break
      }
      case 'password':
        await handleResetPassword(account)
        break
      case 'status':
        await handleToggleStatus(account, true)
        break
      case 'clear':
        await clearResponsibleTeacher(college)
        break
    }
  } catch {
    // 请求错误由全局提示处理
  }
}

async function editCollege(college?: College) {
  if (collegeSaving.value) return
  collegeSaving.value = true
  try {
    const entry = await ElMessageBox.prompt('请输入学院名称', college ? '修改学院名称' : '新增学院', {
      inputValue: college?.name || '',
      inputValidator: (value: string) => (value.trim().length > 0 && value.trim().length <= 100) || '请输入 1 至 100 个字符'
    }).catch(() => null)
    if (!entry) return
    const name = entry.value.trim()
    if (college) await put(`/colleges/${college.id}`, { name })
    else await post('/colleges', { name })
    ElMessage.success('已保存学院')
    const [updatedColleges] = await Promise.all([loadManagedColleges(), loadColleges(), loadData()])
    if (!college && activeTab.value === 'colleges') {
      collegeSearch.value = ''
      const created = updatedColleges?.find(row => row.name === name)
      if (created) void showResponsiblePicker(created)
    }
  } catch {
    // 请求错误由全局提示处理
  } finally {
    collegeSaving.value = false
  }
}

async function loadData() {
  const request = ++userListRequest
  const { role, ...filters } = queryParams
  const collegeResponsible = role === 'COLLEGE_RESPONSIBLE' ? true : role === 'TEACHER' ? false : undefined
  loading.value = true
  try {
    const res = await get('/users', {
      ...filters,
      role: collegeResponsible === undefined ? role : undefined,
      collegeResponsible
    })
    if (request === userListRequest) {
      tableData.value = res.data.records
      total.value = res.data.total
    }
  } finally {
    if (request === userListRequest) loading.value = false
  }
}

function searchUsers() {
  queryParams.current = 1
  void loadData()
}

function resetQuery() {
  queryParams.studentNo = ''
  queryParams.realName = ''
  queryParams.role = ''
  queryParams.collegeId = undefined
  queryParams.status = null
  searchUsers()
}

function roleLabel(role: string) {
  return roleLabels[role]
}

function isAssignedTeacher(row: Pick<EditableAccount, 'id' | 'role' | 'collegeResponsibleTeacherId'>) {
  return row.role === 'TEACHER' && row.collegeResponsibleTeacherId === row.id
}

function getRoleType(role: string): any {
  const map: Record<string, string> = {
    ADMIN: 'danger',
    TEACHER: 'warning',
    STUDENT: 'primary'
  }
  return map[role] || 'info'
}

function handleAdd(college?: ManagedCollege) {
  editingId.value = null
  editingCollegeAccount.value = false
  createForCollege.value = college ?? null
  teacherWorkNumberLocked.value = false
  const teacher = !!college || queryParams.role === 'TEACHER'
    dialogTitle.value = college ? '新建学院负责人账号' : teacher ? '新增教师账号' : '新增用户'
  Object.assign(formData, {
    username: '', password: '', realName: '', role: teacher ? 'TEACHER' : 'STUDENT',
    studentNo: '', collegeId: college?.id ?? queryParams.collegeId, className: '', phone: '', email: '', gender: 'M'
  })
  dialogVisible.value = true
}

function handleEdit(row: EditableAccount, fromCollege = false) {
  createForCollege.value = null
  editingCollegeAccount.value = fromCollege || isAssignedTeacher(row)
  editingId.value = row.id
    dialogTitle.value = editingCollegeAccount.value ? '编辑学院负责人账号' : row.role === 'TEACHER' ? '编辑教师账号' : '编辑用户'
  teacherWorkNumberLocked.value = row.role === 'TEACHER' && !!row.studentNo && row.studentNo === row.username
  Object.assign(formData, {
    username: row.username, password: '', realName: row.realName, role: row.role,
    studentNo: row.studentNo ?? undefined, collegeId: row.collegeId ?? undefined, className: row.className ?? '',
    phone: row.phone ?? '', email: row.email ?? '', gender: row.gender ?? ''
  })
  dialogVisible.value = true
}

async function handleSubmit() {
  if (!formRef.value || submitLoading.value) return
  if (formData.role === 'TEACHER' && !formData.collegeId) {
    ElMessage.warning('请选择教师所属学院')
    return
  }
  if (!editingId.value && formData.role === 'TEACHER' && (formData.studentNo ?? '').trim().length < 4) {
    ElMessage.warning('请输入 4 至 20 位工号作为登录账号')
    return
  }
  submitLoading.value = true
  try {
    if (!await formRef.value.validate().catch(() => false)) return
    const college = createForCollege.value
    if (editingId.value) {
      await put(`/users/${editingId.value}`, { ...formData, college: undefined })
      ElMessage.success('更新成功')
    } else {
      const teacher = formData.role === 'TEACHER'
      const path = college ? `/colleges/${college.id}/responsible-teacher` : '/users'
      await post(path, { ...formData, username: teacher ? undefined : formData.username, college: undefined })
    ElMessage.success(college ? '教师账号已创建并设为学院负责人' : teacher ? '教师账号已创建，可使用工号登录' : '创建成功')
    }
    dialogVisible.value = false
    await Promise.all([loadData(), activeTab.value === 'colleges' ? loadManagedColleges() : undefined])
  } catch {
    // 请求错误由全局提示处理
  } finally {
    submitLoading.value = false
  }
}

async function handleResetPassword(row: AccountActionTarget) {
  const result = await ElMessageBox.prompt('为 ' + (row.realName || row.username) + ' 设置临时密码', '重置密码', {
    inputType: 'password',
    inputValidator: (value: string) => value.trim().length >= 6 && value.length <= 20
      ? true : '请输入 6 至 20 个字符',
    confirmButtonText: '重置'
  }).catch(() => null)
  if (!result || !result.value) return
  await post('/users/' + row.id + '/reset-password', { password: result.value })
  ElMessage.success('密码已重置，原登录已失效')
}

async function handleToggleStatus(row: AccountActionTarget, fromCollege = false) {
  const action = row.status === 1 ? '禁用' : '启用'
  const question = `确定要${action} ${row.realName || row.username} 的账号吗？`
  const confirmed = await ElMessageBox.confirm(
    fromCollege && row.status === 1 ? question + ' 禁用期间该账号无法审核本学院报名。' : question,
    `${action}账号`, { type: 'warning' }
  ).then(() => true, () => false)
  if (!confirmed) return
  await post(`/users/${row.id}/toggle-status`)
  ElMessage.success(`${action}成功`)
  await Promise.all([loadData(), activeTab.value === 'colleges' ? loadManagedColleges() : undefined])
}
</script>

<style scoped>
.account-role-field {
  width: 100%;
}

.account-role-hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
  line-height: 20px;
  margin-top: 4px;
}

.college-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.college-toolbar .el-input { width: min(280px, 100%); }
.college-actions { display: flex; align-items: center; gap: 12px; }
.college-actions .el-button { margin-left: 0; }
.responsible-status { color: var(--el-text-color-secondary); font-size: 12px; margin-left: 8px; }
</style>
