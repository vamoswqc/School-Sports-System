import { onMounted, shallowRef } from 'vue'
import { useUserStore } from '@/stores/user'
import { get } from '@/utils/request'

type ProjectKey = { eventId: number; sportItemId: number }
export type PublicationState = 'loading' | 'published' | 'unpublished' | 'unavailable'

export function useProjectPublication() {
  const userStore = useUserStore()
  const published = shallowRef<Set<string>>()
  const loadFailed = shallowRef(false)
  const key = (project: ProjectKey) => `${project.eventId}:${project.sportItemId}`

  onMounted(async () => {
    if (!userStore.isStudent) return
    try {
      const response = await get<ProjectKey[]>('/results/published/projects')
      published.value = new Set(response.data.map(key))
    } catch {
      loadFailed.value = true
    }
  })

  return (project: ProjectKey): PublicationState => {
    if (loadFailed.value) return 'unavailable'
    if (!published.value) return 'loading'
    return published.value.has(key(project)) ? 'published' : 'unpublished'
  }
}
