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
      // 赛事管理
      {
        path: 'events',
        name: 'Events',
        component: () => import('@/views/event/list.vue'),
        meta: { title: '赛事管理', adminTitle: '赛事总览', viewerTitle: '赛事查看', studentTitle: '赛事浏览', icon: 'Trophy' }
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
      // 报名管理
      {
        path: 'registrations',
        name: 'Registrations',
        component: () => import('@/views/registration/list.vue'),
        meta: { title: '报名管理', organizerTitle: '报名审核', coachTitle: '本院报名审核', icon: 'Document', roles: ['EVENT_ADMIN', 'TEACHER'], collegeReview: true }
      },
      {
        path: 'my-registrations',
        name: 'MyRegistrations',
        component: () => import('@/views/registration/my.vue'),
        meta: { title: '我的报名', icon: 'Tickets', roles: ['STUDENT'] }
      },
      // 赛程管理
      {
        path: 'schedules',
        name: 'Schedules',
        component: () => import('@/views/schedule/list.vue'),
        meta: { title: '赛程安排', organizerTitle: '赛程总览', viewerTitle: '赛程查看', studentTitle: '赛程查看', icon: 'Calendar', roles: ['EVENT_ADMIN', 'TEACHER', 'STUDENT'] }
      },
      // 对阵管理（收归至单赛事工作台，保留直接路由兼容）
      {
        path: 'matches',
        name: 'Matches',
        component: () => import('@/views/match/list.vue'),
        meta: { title: '对阵编排', hidden: true, activeMenu: 'events', roles: ['EVENT_ADMIN'] }
      },
      // 成绩管理（含项目总成绩与体育项目负责人对抗场次比分录入）
      {
        path: 'results',
        name: 'Results',
        component: () => import('@/views/result/list.vue'),
        meta: { title: '成绩管理', organizerTitle: '成绩总览', viewerTitle: '成绩查看', icon: 'Medal', roles: ['EVENT_ADMIN', 'TEACHER'] }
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
        meta: { title: '成绩查询', icon: 'DataLine', roles: ['STUDENT'] }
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
      // 新闻公告
      {
        path: 'news',
        name: 'News',
        component: () => import('@/views/news/list.vue'),
        meta: { title: '新闻公告', adminTitle: '系统公告', organizerTitle: '赛事资讯', icon: 'Bell' }
      },
      // 用户管理（仅系统管理员）
      {
        path: 'users',
        name: 'Users',
        component: () => import('@/views/user/list.vue'),
        meta: { title: '用户管理', icon: 'User', roles: ['ADMIN'] }
      },
      // 统计分析
      {
        path: 'statistics',
        name: 'Statistics',
        component: () => import('@/views/statistics/index.vue'),
        meta: { title: '统计分析', icon: 'DataAnalysis', roles: ['ADMIN', 'EVENT_ADMIN', 'TEACHER'] }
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

  if (to.meta.collegeReview && userStore.isCoach && !userStore.isCollegeResponsible) {
    ElMessage.warning('仅学院负责人可审核本学院代表赛报名')
    next({ path: '/dashboard' })
    return
  }

  const metaTitle = (() => {
    const meta = to.meta
    if (to.name === 'Registrations' && userStore.isCoach) {
      return '本院报名审核'
    }
    if (to.name === 'Schedules' && userStore.isCoach) {
      return '赛程查看'
    }
    if (to.name === 'Results' && userStore.isCoach) {
      return userStore.isProjectResponsible ? '成绩管理' : '成绩查看'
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
