import dayjs from 'dayjs'

type EventLike = { status?: number; regStartDate?: string | null; regEndDate?: string | null }

export function isPendingSchedule(event?: EventLike | null) {
  if (!event || event.status !== 2 || !event.regEndDate) return false
  return dayjs().format('YYYY-MM-DD') > event.regEndDate
}

export function isRegistrationClosed(event?: EventLike | null) {
  if (!event) return false
  if (event.status && event.status >= 3) return true
  return isPendingSchedule(event)
}

export function registrationStatus(event: EventLike, forManagement = false) {
  if (event.status !== 2) return undefined
  if (!event.regStartDate || !event.regEndDate) return '报名时间待定'
  const today = dayjs().format('YYYY-MM-DD')
  if (today < event.regStartDate) return '报名未开始'
  if (today > event.regEndDate) return forManagement ? '待排程' : '报名已截止'
  return '报名中'
}

const eventStatusTones = { 1: 'info', 2: 'primary', 3: 'success', 4: 'info', 5: 'danger' } as const

/** One semantic color per event status, shared by cards, tags and charts. */
export const eventStatusChartColors: Record<number, string> = {
  1: '#64748b',
  2: '#0f766e',
  3: '#2c7a5a',
  4: '#566a73',
  5: '#b42318'
}

export function eventStatusTone(status: number) {
  return eventStatusTones[status as keyof typeof eventStatusTones] ?? 'info'
}

export function managementStatusType(statusOrEvent: number | EventLike) {
  const status = typeof statusOrEvent === 'number' ? statusOrEvent : statusOrEvent?.status
  if (typeof statusOrEvent !== 'number' && isPendingSchedule(statusOrEvent)) {
    return 'warning'
  }
  return eventStatusTone(Number(status))
}
