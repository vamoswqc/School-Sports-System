import { createRouter, createWebHistory, RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { title: '登录', public: true }
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('@/views/login/register.vue'),
    meta: { title: '注册', public: true }
  },
  {
    path: '/',
    component: () => import('@/layout/index.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: { title: '首页', icon: 'HomeFilled' }
      },
      // 赛事中心
      {
        path: 'events',
        name: 'Events',
        component: () => import('@/views/event/list.vue'),
        meta: { title: '赛事中心', icon: 'Trophy' }
      },
      {
        path: 'events/:id',
        name: 'EventDetail',
        component: () => import('@/views/event/detail.vue'),
        meta: { title: '赛事详情', hidden: true, activeMenu: 'events' }
      },
      // 运动项目（收归至单赛事工作台，保留直接路由兼容）
      {
        path: 'sport-items',
        name: 'SportItems',
        component: () => import('@/views/sportitem/list.vue'),
        meta: { title: '赛事项目安排', hidden: true, activeMenu: 'events', roles: ['EVENT_ADMIN'] }
      },
      // 报名中心
      {
        path: 'registrations',
        name: 'Registrations',
        component: () => import('@/views/registration/list.vue'),
        meta: { title: '报名中心', icon: 'Document', roles: ['ADMIN', 'EVENT_ADMIN', 'TEACHER', 'STUDENT'], sidebarRoles: ['ADMIN', 'EVENT_ADMIN', 'TEACHER'] }
      },
      {
        path: 'my-registrations',
        name: 'MyRegistrations',
        component: () => import('@/views/registration/my.vue'),
        meta: { title: '我的报名', icon: 'Document', roles: ['STUDENT'] }
      },
      // 赛程中心
      {
        path: 'schedules',
        name: 'Schedules',
        component: () => import('@/views/schedule/list.vue'),
        meta: { title: '赛程中心', icon: 'Calendar', roles: ['ADMIN', 'EVENT_ADMIN', 'TEACHER', 'STUDENT'] }
      },
      // 对阵管理（收归至单赛事工作台，保留直接路由兼容）
      {
        path: 'matches',
        name: 'Matches',
        component: () => import('@/views/match/list.vue'),
        meta: { title: '对阵编排', hidden: true, activeMenu: 'events', roles: ['EVENT_ADMIN'] }
      },
      // 成绩中心（教师侧统一入口：公示成绩/校纪录，项目负责人额外展示负责项目成绩管理）
      {
        path: 'results',
        name: 'Results',
        component: () => import('@/views/result/center.vue'),
        meta: { title: '成绩管理', organizerTitle: '成绩总览', coachTitle: '成绩中心', icon: 'Medal', roles: ['EVENT_ADMIN', 'TEACHER'] }
      },
      {
        path: 'results/school-records',
        name: 'SchoolRecordManagement',
        component: () => import('@/views/result/SchoolRecords.vue'),
        props: { manage: true },
        meta: { title: '校纪录管理', hidden: true, activeMenu: 'results', roles: ['ADMIN', 'EVENT_ADMIN', 'TEACHER'] }
      },
      {
        path: 'result-query',
        name: 'StudentResults',
        component: () => import('@/views/result/query.vue'),
        meta: { title: '成绩中心', viewerTitle: '成绩中心', organizerTitle: '全校公示成绩', adminTitle: '成绩中心', icon: 'Medal', roles: ['STUDENT', 'TEACHER', 'EVENT_ADMIN', 'ADMIN'], sidebarRoles: ['STUDENT', 'ADMIN'] }
      },
      {
        path: 'my-results',
        redirect: { name: 'StudentResults' },
        meta: { hidden: true }
      },
      {
        path: 'published-results',
        redirect: to => ({ name: 'StudentResults', query: { ...to.query, tab: 'published' } }),
        meta: { hidden: true }
      },
      // 资讯公告
      {
        path: 'news',
        name: 'News',
        component: () => import('@/views/news/list.vue'),
        meta: { title: '资讯公告', icon: 'Bell' }
      },
      // 数据分析
      {
        path: 'statistics',
        name: 'Statistics',
        component: () => import('@/views/statistics/index.vue'),
        meta: { title: '数据分析', icon: 'DataAnalysis', roles: ['ADMIN', 'EVENT_ADMIN', 'TEACHER', 'STUDENT'] }
      },
      // 用户管理（仅系统管理员）
      {
        path: 'users',
        name: 'Users',
        component: () => import('@/views/user/list.vue'),
        meta: { title: '用户管理', icon: 'User', roles: ['ADMIN'] }
      },
      // 个人中心
      {
        path: 'profile',
        name: 'Profile',
        component: () => import('@/views/profile/index.vue'),
        meta: { title: '个人中心', icon: 'UserFilled', hidden: true }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/error/404.vue'),
    meta: { title: '404', public: true }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 路由守卫
router.beforeEach(async (to, _from, next) => {
  // 设置页面标题
  document.title = `${to.meta.title || '校园体育赛事管理系统'} - 校园体育赛事管理系统`

  const userStore = useUserStore()
  const token = userStore.token

  // 公开页面直接放行
  if (to.meta.public) {
    next()
    return
  }

  // 未登录跳转登录页
  if (!token) {
    next({ path: '/login', query: { redirect: to.fullPath } })
    return
  }

  if (!userStore.userInfo || (userStore.isCoach && !to.meta.public)) {
    try {
      await userStore.fetchUserInfo()
    } catch {
      next({ path: '/login', query: { redirect: to.fullPath } })
      return
    }
  }

  if (to.name === 'Registrations') {
    const view = String(to.query.view || '').toLowerCase()
    if (userStore.isStudent || userStore.isSystemAdmin) {
      if (view !== 'public') {
        next({ name: 'Registrations', query: { ...to.query, view: 'public' }, replace: true })
        return
      }
    } else if (userStore.isCoach) {
      if (view === 'college' && !userStore.canAccessCollegeReview) {
        ElMessage.warning('仅学院负责人及有历史审核记录的教师可查看此页面，已为你切换至参赛名单公示')
        next({ name: 'Registrations', query: { view: 'public' }, replace: true })
        return
      }
      if (view === 'project' && !userStore.canAccessResultManagement) {
        next({ name: 'Registrations', query: { view: 'public' }, replace: true })
        return
      }
    }
  }

  if (to.name === 'StudentResults' && userStore.isCoach) {
    next({
      name: 'Results',
      query: { ...to.query, tab: to.query.tab === 'records' ? 'records' : 'published' },
      replace: true
    })
    return
  }

  const metaTitle = (() => {
    const meta = to.meta
    if (to.name === 'Registrations') {
      const view = String(to.query.view || '').toLowerCase()
      if (userStore.isStudent || userStore.isSystemAdmin || view === 'public') return '参赛名单公示'
      if (userStore.isEventOrganizer) return '全校报名审核'
      if (userStore.isCoach) {
        const collegeLabel = userStore.isCollegeResponsible ? '本院报名审核' : '学院审核记录'
        if (view === 'college' && userStore.canAccessCollegeReview) return collegeLabel
        if (view === 'project' && userStore.canAccessResultManagement) return '负责项目报名'
        if (userStore.canAccessCollegeReview) return collegeLabel
        if (userStore.canAccessResultManagement) return '负责项目报名'
        return '参赛名单公示'
      }
    }
    if (to.name === 'Schedules') {
      return '赛程中心'
    }
    if (to.name === 'Events') {
      return '赛事中心'
    }
    if (to.name === 'News') {
      return '资讯公告'
    }
    if (to.name === 'Statistics') {
      return '数据分析'
    }
    if (to.name === 'StudentResults') {
      const tab = String(to.query.tab || '').toLowerCase()
      if (userStore.isStudent) {
        if (tab === 'published') return '全校公示成绩'
        if (tab === 'records') return '校纪录'
        return '我的成绩'
      }
      if (tab === 'records') return '校纪录'
      return '全校公示成绩'
    }
    if (to.name === 'Results' && userStore.isCoach) {
      const tab = String(to.query.tab || '').toLowerCase()
      if (tab === 'published') return '全校公示成绩'
      if (tab === 'records') return '校纪录'
      if (userStore.canAccessResultManagement) return '负责项目成绩'
      return '全校公示成绩'
    }
    if (userStore.isSystemAdmin && meta.adminTitle) return String(meta.adminTitle)
    if (userStore.isEventOrganizer && meta.organizerTitle) return String(meta.organizerTitle)
    if (userStore.isCoach && meta.coachTitle) return String(meta.coachTitle)
    if (userStore.isStudent && meta.studentTitle) return String(meta.studentTitle)
    if (userStore.isCoach && meta.viewerTitle) return String(meta.viewerTitle)
    return String(meta.title || '校园体育赛事管理系统')
  })()
  document.title = `${metaTitle} - 校园体育赛事管理系统`

  // 检查角色权限
  const roles = to.meta.roles as string[] | undefined
  if (roles && roles.length > 0) {
    const userRole = userStore.userInfo?.role
    if (!userRole || !roles.includes(userRole)) {
      ElMessage.warning('当前角色没有权限访问此页面')
      next({ path: '/dashboard' })
      return
    }
  }

  next()
})

export default router
