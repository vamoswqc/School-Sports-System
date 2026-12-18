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

export function managementStatusType(statusOrEvent: number | EventLike) {
  const status = typeof statusOrEvent === 'number' ? statusOrEvent : statusOrEvent?.status
  if (typeof statusOrEvent !== 'number' && isPendingSchedule(statusOrEvent)) {
    return 'warning'
  }
  const types = { 2: 'primary', 3: 'success', 4: 'info', 5: 'danger' } as const
  return types[status as keyof typeof types] ?? 'info'
}
