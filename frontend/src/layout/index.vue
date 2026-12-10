<template>
  <el-container class="layout-container">
    <!-- 侧边栏 -->
    <el-aside :width="isCollapse ? '64px' : '220px'" class="layout-aside">
      <div class="logo">
        <img :src="logo" alt="logo" class="logo-img" />
        <span v-show="!isCollapse" class="logo-text">体育赛事管理</span>
      </div>
      <el-menu
        :default-active="activeMenu"
        :collapse="isCollapse"
        :collapse-transition="false"
        router
        background-color="#304156"
        text-color="#bfcbd9"
        active-text-color="#409eff"
      >
        <template v-for="route in menuRoutes" :key="route.path">
          <el-menu-item v-if="!route.meta?.hidden" :index="route.path" :route="menuTarget(route)">
            <el-icon><component :is="route.meta?.icon" /></el-icon>
            <template #title>{{ displayTitle(route.meta, route.name) }}</template>
          </el-menu-item>
        </template>
      </el-menu>
    </el-aside>

    <el-container>
      <!-- 头部 -->
      <el-header class="layout-header">
        <div class="header-left">
          <el-icon class="collapse-btn" @click="toggleCollapse">
            <Fold v-if="!isCollapse" />
            <Expand v-else />
          </el-icon>
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/' }">首页</el-breadcrumb-item>
            <el-breadcrumb-item v-if="userStore.isStudent && currentRoute.name === 'EventDetail'" :to="{ name: 'Events' }">
              赛事浏览
            </el-breadcrumb-item>
            <el-breadcrumb-item v-if="currentRoute.path !== '/dashboard' && currentRoute.meta?.title">
              {{ displayTitle(currentRoute.meta, currentRoute.name) }}
            </el-breadcrumb-item>
          </el-breadcrumb>
          <el-button v-if="returnLabel" :icon="ArrowLeft" size="small" class="shortcut-return"
            @click="returnToSource">{{ returnLabel }}</el-button>
          <el-button v-else-if="showHomeReturn" :icon="ArrowLeft" size="small" class="shortcut-return"
            @click="router.replace({ name: 'Dashboard' })">返回首页</el-button>
        </div>
        <div class="header-right">
          <el-dropdown @command="handleCommand">
            <span class="user-info">
              <el-avatar :size="32" :src="userStore.userInfo?.avatar">
                {{ userStore.userInfo?.realName?.charAt(0) }}
              </el-avatar>
              <span class="username">{{ userStore.userInfo?.realName }}</span>
              <el-tag v-for="badge in identityBadges" :key="badge.text" size="small" :type="badge.type" effect="plain" class="identity-badge">
                {{ badge.text }}
              </el-tag>
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                <el-dropdown-item command="password">修改密码</el-dropdown-item>
                <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <!-- 主内容区 -->
      <el-main class="layout-main">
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
import { ref, computed } from 'vue'
import logo from '@/assets/logo.svg'
import { useRoute, useRouter } from 'vue-router'
import type { RouteMeta, RouteRecordRaw } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { ElMessageBox } from 'element-plus'
import { ArrowLeft } from '@element-plus/icons-vue'
import { useStudentShortcuts } from '@/router/studentShortcuts'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const { shortcut, returnLabel, returnToSource } = useStudentShortcuts()

const isCollapse = ref(false)

const activeMenu = computed(() => {
  if (userStore.isEventOrganizer && route.name === 'SportItems' && route.query.fromSchedule === '1') return 'schedules'
  return String(route.meta.activeMenu || route.path.slice(1))
})
const currentRoute = computed(() => route)
const identityBadges = computed(() => {
  const badges: { text: string; type: 'info' | 'primary' | 'success' | 'warning' }[] = []
  if (userStore.isSystemAdmin) {
    badges.push({ text: '系统管理员', type: 'warning' })
  } else if (userStore.isEventOrganizer) {
    badges.push({ text: '赛事组织者', type: 'primary' })
  } else if (userStore.isCoach) {
    if (userStore.isCollegeResponsible) {
      badges.push({ text: userStore.userInfo?.college ? `${userStore.userInfo.college}负责人` : '学院负责人', type: 'success' })
    }
    if (userStore.isProjectResponsible) {
      badges.push({ text: `项目裁判 (${userStore.assignedProjectCount})`, type: 'primary' })
    }
    if (!badges.length) badges.push({ text: '教师', type: 'info' })
  } else if (userStore.isStudent) {
    badges.push({ text: '学生', type: 'info' })
  }
  return badges
})
function displayTitle(meta?: RouteMeta, routeName?: unknown) {
  if (routeName === 'Schedules') return userStore.isProjectResponsible ? '赛程安排' : '赛程查看'
  if (userStore.isSystemAdmin && meta?.adminTitle) return meta.adminTitle
  if (userStore.isEventOrganizer && meta?.organizerTitle) return meta.organizerTitle
  if (userStore.isCoach && meta?.coachTitle) return meta.coachTitle
  if (userStore.isStudent && meta?.studentTitle) return meta.studentTitle
  if (userStore.isCoach && meta?.viewerTitle) return meta.viewerTitle
  return meta?.title
}
const showHomeReturn = computed(() => userStore.isStudent && route.name !== 'Dashboard' && route.name !== 'EventDetail'
  && !(route.name === 'StudentResults' && route.query.tab === 'published' && route.query.sportItemId))

// 根据角色过滤菜单
const menuRoutes = computed(() => {
  const routes = router.options.routes.find(r => r.path === '/')?.children || []
  const userRole = userStore.userInfo?.role

  return routes.filter(r => {
    if (r.meta?.hidden) return false
    if (r.meta?.collegeReview && userStore.isCoach && !userStore.isCollegeResponsible) return false
    if (r.meta?.projectReferee && userStore.isCoach && !userStore.isProjectResponsible) return false
    const roles = r.meta?.roles as string[] | undefined
    if (!roles || roles.length === 0) return true
    return userRole && roles.includes(userRole)
  })
})

function toggleCollapse() {
  isCollapse.value = !isCollapse.value
}

function menuTarget(item: RouteRecordRaw) {
  if (!item.name || item.name === 'Dashboard' || item.path === activeMenu.value) return { path: '/' + item.path }
  return shortcut({ name: item.name })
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
      }).then(() => {
        userStore.logout()
        router.push('/login')
      }).catch(() => {})
      break
  }
}
</script>

<style lang="scss" scoped>
.layout-container {
  height: 100%;
}

.layout-aside {
  background-color: #304156;
  transition: width 0.3s;
  overflow: hidden;

  .logo {
    height: 60px;
    display: flex;
    align-items: center;
    justify-content: center;
    background-color: #263445;

    .logo-img {
      width: 32px;
      height: 32px;
    }

    .logo-text {
      margin-left: 10px;
      color: #fff;
      font-size: 16px;
      font-weight: bold;
      white-space: nowrap;
    }
  }

  .el-menu {
    border-right: none;
  }
}

.layout-header {
  background-color: #fff;
  box-shadow: 0 1px 4px rgba(0, 21, 41, 0.08);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 20px;

  .header-left {
    display: flex;
    align-items: center;

    .shortcut-return {
      margin-left: 12px;
    }

    .collapse-btn {
      font-size: 20px;
      cursor: pointer;
      margin-right: 20px;

      &:hover {
        color: #409eff;
      }
    }
  }

  .header-right {
    .user-info {
      display: flex;
      align-items: center;
      cursor: pointer;

      .username {
        margin: 0 8px;
      }

      .identity-badge {
        margin-right: 6px;
      }
    }
  }
}

.layout-main {
  background-color: #f5f7fa;
  padding: 20px;
}

.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.3s ease;
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>
