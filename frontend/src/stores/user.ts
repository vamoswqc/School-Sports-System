import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { login, getUserInfo, register } from '@/api/auth'
import type { LoginDTO, RegisterDTO, LoginVO } from '@/types/auth'

export const useUserStore = defineStore('user', () => {
  const token = ref<string>(localStorage.getItem('token') || '')
  const userInfo = ref<LoginVO | null>(null)

  const isLoggedIn = computed(() => !!token.value)
  const isSystemAdmin = computed(() => userInfo.value?.role === 'ADMIN')
  const isEventOrganizer = computed(() => userInfo.value?.role === 'EVENT_ADMIN')
  const isAdmin = computed(() => isSystemAdmin.value || isEventOrganizer.value)
  const isCoach = computed(() => userInfo.value?.role === 'TEACHER')
  // 体育学院/体育部教师才有‘负责项目报名’入口；其余教师只到本院报名审核为止
  const isSportsTeacher = computed(() =>
    isCoach.value && ['体育学院', '体育部'].includes((userInfo.value?.college || userInfo.value?.department || '').trim())
  )
  const isCollegeResponsible = computed(() => isCoach.value && userInfo.value?.collegeResponsible === true)
  // 所有教师都可以进入本院报名审核（非现任负责人只读），审核动作仍由 isCollegeResponsible 控制
  const canAccessCollegeReview = computed(() => isEventOrganizer.value || isCoach.value)
  const isProjectResponsible = computed(() => isCoach.value && userInfo.value?.projectResponsible === true)
  const assignedProjectCount = computed(() => userInfo.value?.assignedProjectCount ?? 0)
  const assignedProjects = computed(() => userInfo.value?.assignedProjects || [])
  const historicalProjects = computed(() => userInfo.value?.historicalProjects || [])
  // 只有仍被指派为项目负责人的教师（含负责项目已结束、仍在负责名单中的）才有“负责项目成绩”入口；
  // 仅靠历史录分记录（hasResultManagementAccess）不再显示负责项目成绩入口。
  const canAccessResultManagement = computed(() =>
    isEventOrganizer.value || isProjectResponsible.value
  )
  const isStaff = computed(() => isAdmin.value || isCoach.value)
  const managesProject = (id?: number | null) => isCoach.value && !!id && (userInfo.value?.assignedProjectIds || []).includes(id)
  const isStudent = computed(() => userInfo.value?.role === 'STUDENT')

  // 登录
  async function doLogin(loginDTO: LoginDTO) {
    const res = await login(loginDTO)
    if (res.code === 200 && res.data) {
      token.value = res.data.token
      userInfo.value = res.data
      localStorage.setItem('token', res.data.token)
      return res.data
    }
    throw new Error(res.message || '登录失败')
  }

  // 注册
  async function doRegister(registerDTO: RegisterDTO) {
    const res = await register(registerDTO)
    if (res.code === 200) {
      return res.data
    }
    throw new Error(res.message || '注册失败')
  }

  // 获取用户信息
  async function fetchUserInfo() {
    if (!token.value) return null
    const res = await getUserInfo()
    if (res.code === 200 && res.data) {
      userInfo.value = res.data
      return res.data
    }
    return null
  }

  // 设置用户信息
  function setUserInfo(info: LoginVO | null) {
    userInfo.value = info
  }

  // 登出
  function logout() {
    token.value = ''
    userInfo.value = null
    localStorage.removeItem('token')
  }

  return {
    token,
    userInfo,
    isLoggedIn,
    isSystemAdmin,
    isEventOrganizer,
    isAdmin,
    isCoach,
    isSportsTeacher,
    isCollegeResponsible,
    canAccessCollegeReview,
    isProjectResponsible,
    assignedProjectCount,
    assignedProjects,
    historicalProjects,
    canAccessResultManagement,
    isStaff,
    managesProject,
    isStudent,
    doLogin,
    doRegister,
    fetchUserInfo,
    setUserInfo,
    logout
  }
})
