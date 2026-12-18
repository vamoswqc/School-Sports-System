import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { HistoryState, RouteLocationNamedRaw } from 'vue-router'
import { useUserStore } from '@/stores/user'

export function useStudentShortcuts() {
  const route = useRoute()
  const router = useRouter()
  const userStore = useUserStore()
  const history = router.options.history

  function shortcut(to: RouteLocationNamedRaw): RouteLocationNamedRaw {
    if (!userStore.isStudent) return to
    return { ...to, state: { ...to.state, studentShortcutFrom: route.fullPath } }
  }

  const returnLabel = computed(() => {
    const current = route.fullPath
    const back = history.state.back
    if (!userStore.isStudent || typeof back !== 'string' || back !== history.state.studentShortcutFrom
      || back === current) return ''
    const source = router.resolve(back)
    switch (source.name) {
      case 'Dashboard': return '返回首页'
      case 'Events': return '返回赛事浏览'
      case 'EventDetail': return '返回赛事详情'
      case 'MyRegistrations': return '返回我的报名'
      case 'Registrations': return '返回参赛名单公示'
      case 'Schedules': return '返回赛程'
      case 'News': return '返回新闻公告'
      case 'Profile': return '返回个人中心'
      case 'StudentResults':
        if (source.query.tab === 'records') return '返回校纪录'
        if (source.query.tab === 'published') {
          return source.query.sportItemId ? '返回项目榜单' : '返回已发布成绩'
        }
        return '返回我的成绩'
      default: return ''
    }
  })

  function returnToSource() {
    if (returnLabel.value) router.back()
  }

  function remember(key: string, view: HistoryState) {
    // During browser back/forward, the history entry already points at the destination.
    if (userStore.isStudent && history.location === route.fullPath) {
      history.replace(route.fullPath, { [key]: view })
    }
  }

  function restore<T>(key: string): T | undefined {
    const view = history.state[key]
    return userStore.isStudent && view && typeof view === 'object' ? view as T : undefined
  }

  return { shortcut, returnLabel, returnToSource, remember, restore }
}
