<template>
  <el-container class="layout-container">
    <!-- 侧边栏 -->
    <button v-if="isCompact && mobileOpen" class="nav-backdrop" aria-label="关闭导航" @click="mobileOpen = false"></button>
    <el-aside :width="isCompact ? '232px' : isCollapse ? '72px' : '232px'" class="layout-aside"
      :class="{ 'is-mobile-open': mobileOpen, 'is-collapsed': isCollapse && !isCompact }"
      :inert="isCompact && !mobileOpen">
      <div class="logo">
        <img :src="logo" alt="logo" class="logo-img" />
        <div v-show="!isCollapse || isCompact" class="logo-text">校园体育<span>赛事管理平台</span></div>
      </div>
      <div v-if="isCompact && identityBadges.length" class="aside-identity">
        <span class="aside-user-name">{{ userStore.userInfo?.realName || userStore.userInfo?.username }}</span>
        <div class="aside-badges">
          <span v-for="badge in identityBadges" :key="badge.text" class="aside-role-pill">{{ badge.text }}</span>
        </div>
      </div>
      <div v-show="!isCollapse || isCompact" class="nav-label">工作空间</div>
      <el-menu
        :default-active="activeMenu"
        :default-openeds="defaultOpenMenus"
        :collapse="isCollapse && !isCompact"
        :collapse-transition="false"
        router
      >
        <template v-for="item in navItems" :key="item.index">
          <el-sub-menu v-if="item.children && item.children.length" :index="item.index" popper-class="aside-submenu-popper">
            <template #title>
              <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
              <span>{{ item.title }}</span>
            </template>
            <el-menu-item v-for="child in item.children" :key="child.index" :index="child.index" :route="child.to">
              <span class="submenu-dot" aria-hidden="true"></span>
              <template #title>{{ child.title }}</template>
            </el-menu-item>
          </el-sub-menu>
          <el-menu-item v-else :index="item.index" :route="item.to">
            <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
            <template #title>{{ item.title }}</template>
          </el-menu-item>
        </template>
      </el-menu>
      <div class="aside-footer"><span class="brand-dot"></span><span v-show="!isCollapse || isCompact">热爱运动 · 共赴赛场</span></div>
    </el-aside>

    <el-container class="layout-workspace">
      <!-- 头部 -->
      <el-header class="layout-header">
        <div class="header-left">
          <button class="collapse-btn" :aria-label="(isCompact ? mobileOpen : !isCollapse) ? '收起导航' : '展开导航'"
            :aria-expanded="isCompact ? mobileOpen : !isCollapse" @click="toggleCollapse">
            <el-icon><Fold v-if="isCompact ? mobileOpen : !isCollapse" /><Expand v-else /></el-icon>
          </button>
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
            <el-breadcrumb-item v-if="userStore.isStudent && currentRoute.name === 'EventDetail'" :to="{ name: 'Events' }">
              赛事中心
            </el-breadcrumb-item>
            <el-breadcrumb-item v-if="parentBreadcrumb">
              {{ parentBreadcrumb }}
            </el-breadcrumb-item>
            <el-breadcrumb-item v-if="currentRoute.path !== '/dashboard' && currentRoute.meta?.title">
              {{ pageTitle }}
            </el-breadcrumb-item>
          </el-breadcrumb>
          <el-button v-if="returnLabel && currentRoute.name !== 'StudentResults'" :icon="ArrowLeft" size="small"
            class="shortcut-return" @click="returnToSource">{{ returnLabel }}</el-button>
        </div>
        <div class="header-right">
          <div class="header-badges">
            <template v-for="badge in identityBadges" :key="badge.text">
              <el-popover v-if="badge.isProjectBadge" trigger="click" :width="340" placement="bottom-end">
                <template #reference>
                  <button type="button" class="header-role is-clickable" :class="`is-${badge.type}`">
                    {{ badge.text }}
                    <el-icon><ArrowDown /></el-icon>
                  </button>
                </template>
                <div class="assigned-popover">
                  <div class="assigned-popover-title">我负责的运动项目</div>
                  <div v-if="!userStore.assignedProjects.length" class="assigned-popover-empty">暂无进行中负责项目</div>
                  <button v-for="project in userStore.assignedProjects" :key="project.id" type="button"
                    class="assigned-popover-item" @click="goToAssignedProject(project)">
                    <div class="assigned-popover-main">
                      <strong>{{ project.name }}</strong>
                      <span>{{ project.eventName }}</span>
                    </div>
                    <el-tag size="small" :type="assignedProjectProgress(project).type">
                      {{ assignedProjectProgress(project).label }}
                    </el-tag>
                  </button>
                </div>
              </el-popover>
              <span v-else class="header-role" :class="`is-${badge.type}`">
                {{ badge.text }}
              </span>
            </template>
          </div>
          <el-dropdown @command="handleCommand">
            <span class="user-info" tabindex="0" role="button" aria-label="账号菜单">
              <el-avatar :size="32" :src="userStore.userInfo?.avatar">
                {{ userStore.userInfo?.realName?.charAt(0) }}
              </el-avatar>
              <span class="username">{{ userStore.userInfo?.realName }}</span>
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item disabled class="account-dropdown-identity">
                  {{ userStore.userInfo?.realName || userStore.userInfo?.username }} · {{ identityBadges.map(b => b.text).join(' / ') || roleLabel }}
                </el-dropdown-item>
                <el-dropdown-item divided command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item command="password">修改密码</el-dropdown-item>
                <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <!-- 主内容区 -->
      <el-main class="layout-main">
        <div v-if="pageDescription" class="page-intro">
          <div><span class="page-eyebrow">校园体育 / {{ roleLabel }}<template v-if="parentBreadcrumb"> · {{ parentBreadcrumb }}</template></span><h1>{{ pageTitle }}</h1><p>{{ pageDescription }}</p></div>
          <span class="page-intro-mark" aria-hidden="true"><el-icon><component :is="currentRoute.meta?.icon || 'Trophy'" /></el-icon></span>
        </div>
        <router-view v-slot="{ Component }">
          <transition name="fade" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted, watch } from 'vue'
import logo from '@/assets/logo.svg'
import { useRoute, useRouter } from 'vue-router'
import type { RouteLocationRaw, RouteMeta, RouteRecordRaw } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { ElMessageBox } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'
import { useStudentShortcuts } from '@/router/studentShortcuts'
import type { AssignedProject } from '@/types/auth'
import { assignedProjectProgress } from '@/utils/projectStatus'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const { shortcut, returnLabel, returnToSource } = useStudentShortcuts()

const isCollapse = ref(false)
const isCompact = ref(window.matchMedia('(max-width: 760px)').matches)
const mobileOpen = ref(false)
const compactMedia = window.matchMedia('(max-width: 760px)')
function updateCompact() { isCompact.value = compactMedia.matches; mobileOpen.value = false }
onMounted(() => compactMedia.addEventListener('change', updateCompact))
onUnmounted(() => compactMedia.removeEventListener('change', updateCompact))
watch(() => route.fullPath, () => { mobileOpen.value = false })
const roleLabel = computed(() => ({ ADMIN: '系统管理员', EVENT_ADMIN: '赛事组织者', TEACHER: '教师', STUDENT: '学生' }[userStore.userInfo?.role || ''] || '校园体育'))
const teacherRegistrationView = computed<'public' | 'college' | 'project'>(() => {
  const raw = String(route.query.view || '').toLowerCase()
  if (raw === 'college' && userStore.canAccessCollegeReview) return 'college'
  if (raw === 'project' && userStore.canAccessResultManagement) return 'project'
  if (raw === 'public') return 'public'
  if (userStore.canAccessCollegeReview) return 'college'
  if (userStore.canAccessResultManagement) return 'project'
  return 'public'
})
const organizerRegistrationView = computed<'all' | 'public'>(() =>
  String(route.query.view || '').toLowerCase() === 'public' ? 'public' : 'all'
)
const teacherResultTab = computed<'manage' | 'published' | 'records'>(() => {
  const raw = String(route.query.tab || '').toLowerCase()
  if (raw === 'published') return 'published'
  if (raw === 'records') return 'records'
  if (raw === 'manage' && userStore.canAccessResultManagement) return 'manage'
  if (userStore.canAccessResultManagement) return 'manage'
  return 'published'
})
const studentResultTab = computed<'mine' | 'published' | 'records'>(() => {
  const raw = String(route.query.tab || '').toLowerCase()
  if (raw === 'published') return 'published'
  if (raw === 'records') return 'records'
  return 'mine'
})
const parentBreadcrumb = computed(() => {
  if (route.name === 'Registrations' || route.name === 'MyRegistrations') return '报名中心'
  if (route.name === 'Results' || route.name === 'StudentResults' || route.name === 'SchoolRecordManagement') {
    return '成绩中心'
  }
  return ''
})
const pageTitle = computed(() => {
  if (route.name === 'Registrations') {
    if (userStore.isStudent || userStore.isSystemAdmin) return '参赛名单公示'
    if (userStore.isEventOrganizer) {
      return organizerRegistrationView.value === 'public' ? '参赛名单公示' : '全校报名审核'
    }
    if (userStore.isCoach) {
      return {
        public: '参赛名单公示',
        college: userStore.isCollegeResponsible ? '本院报名审核' : '学院审核记录',
        project: '负责项目报名'
      }[teacherRegistrationView.value]
    }
  }
  if (route.name === 'Results' && userStore.isCoach) {
    return {
      manage: '负责项目成绩',
      published: '全校公示成绩',
      records: '校纪录'
    }[teacherResultTab.value]
  }
  if (route.name === 'StudentResults') {
    if (userStore.isStudent) {
      return {
        mine: '我的成绩',
        published: '全校公示成绩',
        records: '校纪录'
      }[studentResultTab.value]
    }
    return route.query.tab === 'records' ? '校纪录' : '全校公示成绩'
  }
  if (route.name === 'SchoolRecordManagement') return '校纪录管理'
  return String(displayTitle(currentRoute.value.meta, currentRoute.value.name) || '')
})
const pageDescription = computed(() => ({
  News: userStore.isSystemAdmin
    ? '发布和维护全平台系统公告，及时同步校园体育运行通知。'
    : userStore.isEventOrganizer
      ? '发布赛事动态与比赛通知，让校园体育信息及时传达。'
      : '了解赛事动态，及时获取校园体育新闻与通知。',
  Registrations: userStore.isEventOrganizer
    ? (organizerRegistrationView.value === 'public'
      ? '浏览各赛事已确认的正式参赛名单。'
      : '处理全校公开赛报名审核，跟进学院代表赛审核进度。')
    : userStore.isCoach
      ? (teacherRegistrationView.value === 'college'
        ? (userStore.isCollegeResponsible
          ? '审核本院代表赛报名申请，跟进本院参赛名单。'
          : '查看曾负责处理过的学院报名审核记录。')
        : teacherRegistrationView.value === 'project'
          ? '查看负责运动项目的报名情况与参赛名单。'
          : '浏览各赛事已确认的正式参赛名单。')
      : '浏览各赛事已确认的正式参赛名单。',
  MyRegistrations: '查看我的参赛项目，掌握每一份报名的审核进度。',
  Results: userStore.isEventOrganizer
    ? '跨赛事查看各项目成绩与发布进度，协同项目负责人完成成绩公示。'
    : teacherResultTab.value === 'manage'
      ? (userStore.isProjectResponsible
        ? '管理当前负责项目的成绩录入与发布，并可回看历史负责项目成绩。'
        : '回看并导出曾经负责过的运动项目成绩记录。')
      : teacherResultTab.value === 'records'
        ? '查看全校各项目最新校纪录与历史突破成绩。'
        : '浏览全校已公示的赛事成绩榜单。',
  SchoolRecordManagement: userStore.isEventOrganizer
    ? '核验项目负责人提报的新校纪录申请，维护全校官方校纪录榜。'
    : '查看全校校纪录提报与审核状态。',
  StudentResults: userStore.isStudent
    ? (studentResultTab.value === 'mine'
      ? '查看个人与团队比赛成绩及排名，见证每一次进步。'
      : studentResultTab.value === 'records'
        ? '查看全校各项目最新校纪录与历史突破成绩。'
        : '浏览全校已公示的赛事成绩榜单。')
    : (route.query.tab === 'records'
      ? '查看全校各项目最新校纪录与历史突破成绩。'
      : '浏览全校已公示的赛事成绩榜单。'),
  Users: '管理平台账号与学院信息，协同开展校园赛事。',
  Statistics: '从赛事到参与情况，通过数据了解校园体育。',
  Profile: '管理个人资料与账号信息。'
} as Record<string, string>)[String(route.name)] || '')

const activeMenu = computed(() => {
  if (userStore.isEventOrganizer) {
    if (route.name === 'SportItems' && route.query.fromSchedule === '1') return 'schedules'
    if (route.name === 'Registrations') return `registrations:${organizerRegistrationView.value}`
    if (route.name === 'Results') return 'results:overview'
    if (route.name === 'StudentResults') return 'results:published'
    if (route.name === 'SchoolRecordManagement') return 'results:records-manage'
  }
  if (userStore.isCoach) {
    if (route.name === 'Registrations') return `registrations:${teacherRegistrationView.value}`
    if (route.name === 'Results') return `results:${teacherResultTab.value}`
    if (route.name === 'SchoolRecordManagement') {
      return userStore.canAccessResultManagement ? 'results:manage' : 'results:records'
    }
    if (route.name === 'StudentResults') {
      return route.query.tab === 'records' ? 'results:records' : 'results:published'
    }
  }
  if (userStore.isStudent) {
    if (route.name === 'MyRegistrations') return 'registrations:mine'
    if (route.name === 'Registrations') return 'registrations:public'
    if (route.name === 'StudentResults') return `results:${studentResultTab.value}`
  }
  if (userStore.isSystemAdmin) {
    if (route.name === 'Registrations') return 'registrations:public'
    if (route.name === 'StudentResults') {
      return route.query.tab === 'records' ? 'results:records' : 'results:published'
    }
    if (route.name === 'SchoolRecordManagement') return 'results:records'
  }
  return String(route.meta.activeMenu || route.path.slice(1))
})
const defaultOpenMenus = computed(() => {
  const opened: string[] = []
  if (route.name === 'Registrations' || route.name === 'MyRegistrations') opened.push('registrations')
  if (route.name === 'Results' || route.name === 'StudentResults' || route.name === 'SchoolRecordManagement') {
    opened.push('results')
  }
  return opened
})
const currentRoute = computed(() => route)
const identityBadges = computed(() => {
  const badges: { text: string; type: 'info' | 'primary' | 'success' | 'warning'; isProjectBadge?: boolean }[] = []
  if (userStore.isSystemAdmin) {
    badges.push({ text: '系统管理员', type: 'warning' })
  } else if (userStore.isEventOrganizer) {
    badges.push({ text: '赛事组织者', type: 'primary' })
  } else if (userStore.isCoach) {
    if (userStore.isCollegeResponsible) {
      badges.push({ text: userStore.userInfo?.college ? `${userStore.userInfo.college}负责人` : '学院负责人', type: 'success' })
    }
    if (userStore.isProjectResponsible) {
      badges.push({ text: `项目负责人 (${userStore.assignedProjectCount})`, type: 'primary', isProjectBadge: true })
    }
    if (!badges.length) badges.push({ text: '教师', type: 'info' })
  } else if (userStore.isStudent) {
    badges.push({ text: '学生', type: 'info' })
  }
  return badges
})
function goToAssignedProject(project: AssignedProject) {
  void router.push({
    name: 'Results',
    query: { tab: 'manage', eventId: String(project.eventId), sportItemId: String(project.id) }
  })
}
function displayTitle(meta?: RouteMeta, routeName?: unknown) {
  if (routeName === 'Events') return '赛事中心'
  if (routeName === 'Registrations') return '报名中心'
  if (routeName === 'Schedules') return '赛程中心'
  if (routeName === 'Results') return '成绩中心'
  if (routeName === 'StudentResults') return '成绩中心'
  if (routeName === 'News') return '资讯公告'
  if (routeName === 'Statistics') return '数据分析'
  return meta?.title
}
// 顶栏仅保留跨页快捷返回（成绩查询页内由榜单头部统一承接返回）

// 根据角色过滤菜单
interface NavChild {
  index: string
  title: string
  to: RouteLocationRaw
}
interface NavItem {
  index: string
  title: string
  icon?: string
  to?: RouteLocationRaw
  children?: NavChild[]
}

const menuRoutes = computed(() => {
  const routes = router.options.routes.find(r => r.path === '/')?.children || []
  const userRole = userStore.userInfo?.role

  return routes.filter(r => {
    if (r.meta?.hidden) return false
    const sidebarRoles = r.meta?.sidebarRoles as string[] | undefined
    if (sidebarRoles && sidebarRoles.length > 0 && (!userRole || !sidebarRoles.includes(userRole))) return false
    const roles = r.meta?.roles as string[] | undefined
    if (!roles || roles.length === 0) return true
    return userRole && roles.includes(userRole)
  })
})

const navItems = computed<NavItem[]>(() => {
  return menuRoutes.value.map(item => {
    const title = String(displayTitle(item.meta, item.name) || '')
    const icon = item.meta?.icon ? String(item.meta.icon) : undefined

    if (userStore.isEventOrganizer && item.name === 'Registrations') {
      return {
        index: 'registrations',
        title: '报名中心',
        icon: 'Document',
        children: [
          { index: 'registrations:all', title: '全校报名审核', to: { name: 'Registrations', query: { view: 'all' } } },
          { index: 'registrations:public', title: '参赛名单公示', to: { name: 'Registrations', query: { view: 'public' } } }
        ]
      }
    }

    if (userStore.isEventOrganizer && item.name === 'Results') {
      return {
        index: 'results',
        title: '成绩中心',
        icon: 'Medal',
        children: [
          { index: 'results:overview', title: '成绩总览', to: { name: 'Results' } },
          { index: 'results:published', title: '全校公示成绩', to: { name: 'StudentResults', query: { tab: 'published' } } },
          { index: 'results:records-manage', title: '校纪录管理', to: { name: 'SchoolRecordManagement' } }
        ]
      }
    }

    if (userStore.isCoach && item.name === 'Registrations') {
      const children: NavChild[] = [
        { index: 'registrations:public', title: '参赛名单公示', to: { name: 'Registrations', query: { view: 'public' } } }
      ]
      if (userStore.canAccessCollegeReview) {
        children.push({
          index: 'registrations:college',
          title: userStore.isCollegeResponsible ? '本院报名审核' : '学院审核记录',
          to: { name: 'Registrations', query: { view: 'college' } }
        })
      }
      if (userStore.canAccessResultManagement) {
        children.push({ index: 'registrations:project', title: '负责项目报名', to: { name: 'Registrations', query: { view: 'project' } } })
      }
      if (children.length >= 2) {
        return { index: 'registrations', title: '报名中心', icon, children }
      }
      return { index: children[0].index, title: '报名中心', icon, to: children[0].to }
    }

    if (userStore.isCoach && item.name === 'Results') {
      const children: NavChild[] = [
        { index: 'results:published', title: '全校公示成绩', to: { name: 'Results', query: { tab: 'published' } } },
        { index: 'results:records', title: '校纪录', to: { name: 'Results', query: { tab: 'records' } } }
      ]
      if (userStore.canAccessResultManagement) {
        children.unshift({ index: 'results:manage', title: '负责项目成绩', to: { name: 'Results', query: { tab: 'manage' } } })
      }
      return { index: 'results', title: '成绩中心', icon, children }
    }

    if (userStore.isStudent && item.name === 'MyRegistrations') {
      return {
        index: 'registrations',
        title: '报名中心',
        icon: 'Document',
        children: [
          { index: 'registrations:mine', title: '我的报名', to: { name: 'MyRegistrations' } },
          { index: 'registrations:public', title: '参赛名单公示', to: { name: 'Registrations', query: { view: 'public' } } }
        ]
      }
    }

    if (userStore.isStudent && item.name === 'StudentResults') {
      return {
        index: 'results',
        title: '成绩中心',
        icon: 'Medal',
        children: [
          { index: 'results:mine', title: '我的成绩', to: { name: 'StudentResults', query: { tab: 'mine' } } },
          { index: 'results:published', title: '全校公示成绩', to: { name: 'StudentResults', query: { tab: 'published' } } },
          { index: 'results:records', title: '校纪录', to: { name: 'StudentResults', query: { tab: 'records' } } }
        ]
      }
    }

    if (userStore.isSystemAdmin && item.name === 'Registrations') {
      return {
        index: 'registrations:public',
        title: '报名中心',
        icon: 'Document',
        to: { name: 'Registrations', query: { view: 'public' } }
      }
    }

    if (userStore.isSystemAdmin && item.name === 'StudentResults') {
      return {
        index: 'results',
        title: '成绩中心',
        icon: 'Medal',
        children: [
          { index: 'results:published', title: '全校公示成绩', to: { name: 'StudentResults', query: { tab: 'published' } } },
          { index: 'results:records', title: '校纪录', to: { name: 'StudentResults', query: { tab: 'records' } } }
        ]
      }
    }

    return { index: item.path, title, icon, to: menuTarget(item) }
  })
})

function toggleCollapse() {
  if (isCompact.value) mobileOpen.value = !mobileOpen.value
  else isCollapse.value = !isCollapse.value
}

function menuTarget(item: RouteRecordRaw) {
  return { path: '/' + item.path }
}

function handleCommand(command: string) {
  switch (command) {
    case 'profile':
      router.push(route.name === 'Profile' ? { name: 'Profile' } : shortcut({ name: 'Profile' }))
      break
    case 'password':
      if (route.name === 'Profile') router.replace({ name: 'Profile', query: { tab: 'password' } })
      else router.push(shortcut({ name: 'Profile', query: { tab: 'password' } }))
      break
    case 'logout':
      ElMessageBox.confirm('确定要退出登录吗？', '提示', {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning'
      }).then(async () => {
        await router.push('/login')
        userStore.logout()
      }).catch(() => {})
      break
  }
}
</script>

<style lang="scss" scoped>
.layout-container { height: 100%; }
.layout-workspace { min-width: 0; }
.layout-aside {
  display: flex; flex-direction: column; flex-shrink: 0; background: #142e37; transition: width .22s; overflow: hidden;
  .logo { min-height: 98px; display: flex; gap: 12px; align-items: center; padding: 0 26px; }
  .logo-img { width: 36px; height: 36px; flex: none; }
  .logo-text { font-size: 19px; color: #f2f8f6; font-weight: 650; white-space: nowrap; letter-spacing: 1px;
    span { display: block; margin-top: 5px; color: #8ca6ad; font-size: 11px; font-weight: 400; letter-spacing: 3px; }
  }
  .aside-identity { padding: 0 22px 14px; display: flex; flex-direction: column; gap: 6px;
    .aside-user-name { font-size: 13px; font-weight: 600; color: #e4f3ee; }
    .aside-badges { display: flex; flex-wrap: wrap; gap: 6px; }
    .aside-role-pill { padding: 2px 8px; border-radius: 5px; font-size: 11px; color: #bfe8da; background: #21454d; border: 1px solid #305d67; }
  }
  .nav-label { padding: 5px 30px 16px; color: #758f98; font-size: 11px; letter-spacing: 2px; }
  .el-menu { --el-menu-bg-color: transparent; --el-menu-text-color: #a4bac1; --el-menu-active-color: #b5ebd9; --el-menu-hover-bg-color: #203e47; border: 0; flex: 1; overflow: auto; padding: 0 14px; }
  :deep(.el-menu-item) { height: 48px; line-height: 48px; border-radius: 9px; margin-bottom: 7px; padding: 0 16px !important; font-size: 14px;
    .el-icon { font-size: 19px; margin-right: 12px; }
    &.is-active { background: #275148; color: #c9f2df; font-weight: 600; box-shadow: inset 3px 0 #76cbaa; }
  }
  :deep(.el-sub-menu) { margin-bottom: 7px;
    > .el-sub-menu__title { height: 48px; line-height: 48px; border-radius: 9px; padding: 0 16px !important; font-size: 14px; color: #a4bac1;
      .el-icon { font-size: 19px; margin-right: 12px; }
      &:hover { background: #203e47; color: #d8ece6; }
    }
    &.is-active > .el-sub-menu__title { color: #d7f2e7; font-weight: 600; }
    .el-menu { background: transparent; padding: 4px 0 2px; }
    .el-menu-item { height: 40px; line-height: 40px; margin-bottom: 4px; padding: 0 14px 0 38px !important; font-size: 13px; color: #92adb5;
      &:last-child { margin-bottom: 0; }
      .submenu-dot { width: 5px; height: 5px; border-radius: 50%; background: currentColor; opacity: .55; margin-right: 10px; flex: none; }
      &.is-active { background: #275148; color: #c9f2df; font-weight: 600; box-shadow: inset 3px 0 #76cbaa;
        .submenu-dot { opacity: 1; background: #76cbaa; }
      }
    }
  }
  .aside-footer { display: flex; align-items: center; gap: 9px; min-height: 70px; padding: 16px 28px; border-top: 1px solid #29424a; color: #819da5; font-size: 11px; white-space: nowrap; }
  .brand-dot { width: 6px; height: 6px; border-radius: 50%; background: #79bfa7; flex: none; }
  &.is-collapsed { .logo { padding: 0 18px; } .el-menu { padding: 0 10px; } :deep(.el-menu-item), :deep(.el-sub-menu > .el-sub-menu__title) { padding: 0 14px !important; .el-icon { margin: 0; } } .aside-footer { justify-content: center; padding: 16px; } }
}
.layout-header { min-height: 72px; height: auto; padding: 12px 30px; background: #fff; border-bottom: 1px solid #e5eded; display: flex; align-items: center; justify-content: space-between; gap: 16px; }
.header-left { display: flex; flex-wrap: wrap; align-items: center; gap: 16px; min-width: 0; .el-breadcrumb { line-height: 1.6; font-size: 13px; } }
.collapse-btn { width: 34px; height: 34px; flex: none; display: grid; place-items: center; border: 1px solid #e8eeee; border-radius: 9px; color: #687f88; background: #fff; cursor: pointer; .el-icon { font-size: 18px; } &:hover { color: #168578; background: #f2f8f6; } }
.header-right { display: flex; align-items: center; gap: 17px; flex: none; }
.header-badges { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.header-role {
  padding: 4px 10px; color: #668178; background: #f1f7f4; border: 1px solid #e4eee8; border-radius: 5px; font-size: 11px; white-space: nowrap;
  &.is-primary { color: #167b70; background: #eaf4f2; border-color: #cfe4df; }
  &.is-success { color: #28765d; background: #edf5f1; border-color: #c9e1d5; }
  &.is-warning { color: #926622; background: #faf5eb; border-color: #ead9c0; }
  &.is-info { color: #63707b; background: #f3f5f7; border-color: #dce2e6; }
  &.is-clickable {
    display: inline-flex; align-items: center; gap: 4px; cursor: pointer; font-family: inherit;
    &:hover { filter: brightness(0.96); }
  }
}
.assigned-popover-title { font-size: 13px; font-weight: 600; color: #243b48; margin-bottom: 10px; }
.assigned-popover-empty { font-size: 12px; color: #819198; padding: 8px 0; }
.assigned-popover-item {
  width: 100%; display: flex; align-items: center; justify-content: space-between; gap: 10px;
  padding: 9px 10px; border: 1px solid #e6efef; border-radius: 8px; background: #fafcfb;
  cursor: pointer; text-align: left; margin-bottom: 6px; font-family: inherit;
  &:last-child { margin-bottom: 0; }
  &:hover { border-color: #9ecfc2; background: #f1f8f6; }
}
.assigned-popover-main {
  min-width: 0;
  strong { display: block; font-size: 13px; color: #243b48; }
  span { display: block; font-size: 11px; color: #7a8e96; margin-top: 2px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
}
.user-info { display: flex; align-items: center; gap: 9px; cursor: pointer; .username { color: #3a525c; font-size: 13px; } .el-icon { color: #95a6ad; font-size: 12px; } }
.layout-main { padding: 28px 30px; background: var(--app-canvas); }
.page-intro { display: flex; justify-content: space-between; align-items: center; gap: 16px; margin-bottom: 24px;
  .page-eyebrow { font-size: 11px; color: #7d9798; letter-spacing: 1px; }
  h1 { margin: 8px 0; font-size: 26px; color: #243b48; font-weight: 650; letter-spacing: .5px; }
  p { margin: 0; color: #819198; font-size: 13px; line-height: 1.7; }
  .page-intro-mark { width: 50px; height: 50px; flex: none; border-radius: 15px; display: grid; place-items: center; color: #7aa698; background: #e7f0eb; font-size: 24px; }
}
.fade-enter-active, .fade-leave-active { transition: opacity .15s ease; }
.fade-enter-from, .fade-leave-to { opacity: 0; }
.nav-backdrop { position: fixed; inset: 0; z-index: 1999; background: rgb(14 34 42 / 35%); border: 0; }
@media (max-width: 1100px) { .layout-main { padding: 22px; } .layout-header { padding: 12px 22px; } }
@media (max-width: 760px) {
  .layout-aside { position: fixed; top: 0; bottom: 0; left: 0; z-index: 2000; transform: translateX(-100%); transition: transform .22s; &.is-mobile-open { transform: translateX(0); } }
  .layout-header { min-height: 64px; padding: 10px 16px; gap: 10px; }
  .header-left { gap: 8px 12px; .shortcut-return { margin: 0; } }
  .header-right { gap: 8px; }
  .header-badges, .header-role { display: none; }
  .user-info .username { display: none; }
  .layout-main { padding: 18px 14px; }
  .page-intro { margin-bottom: 18px; h1 { font-size: 23px; } .page-intro-mark { display: none; } }
}
</style>

<style lang="scss">
.aside-submenu-popper {
  border: 1px solid #254852 !important;
  background: #142e37 !important;
  border-radius: 10px !important;
  .el-menu--popup {
    background: #142e37 !important;
    min-width: 160px;
    padding: 6px !important;
  }
  .el-menu-item {
    height: 38px !important;
    line-height: 38px !important;
    border-radius: 7px;
    color: #a4bac1 !important;
    font-size: 13px;
    .submenu-dot {
      width: 5px;
      height: 5px;
      border-radius: 50%;
      background: currentColor;
      opacity: .55;
      margin-right: 10px;
      flex: none;
    }
    &:hover {
      background: #203e47 !important;
      color: #d8ece6 !important;
    }
    &.is-active {
      background: #275148 !important;
      color: #c9f2df !important;
      font-weight: 600;
      .submenu-dot { opacity: 1; background: #76cbaa; }
    }
  }
}
</style>
