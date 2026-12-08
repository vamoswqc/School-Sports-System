import dayjs from 'dayjs'

export function registrationStatus(event: { status?: number; regStartDate?: string | null; regEndDate?: string | null }) {
  if (event.status !== 2) return undefined
  if (!event.regStartDate || !event.regEndDate) return '报名时间待定'
  const today = dayjs().format('YYYY-MM-DD')
  if (today < event.regStartDate) return '报名未开始'
  if (today > event.regEndDate) return '报名已截止'
  return '报名中'
}

export function managementStatusType(status: number) {
  const types = { 2: 'warning', 3: 'primary', 4: 'success', 5: 'danger' } as const
  return types[status as keyof typeof types] ?? 'info'
}
