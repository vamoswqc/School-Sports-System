export interface PlanningEvent {
  id: number
  name: string
  status: number
  statusName: string
  typeName?: string
  participationScope?: 'OPEN' | 'COLLEGE'
  startDate?: string
  endDate?: string
  regStartDate?: string
  regEndDate?: string
  location?: string
}

export function eventDateText(event: PlanningEvent) {
  if (event.startDate && event.endDate && event.startDate !== event.endDate) {
    return event.startDate + ' 至 ' + event.endDate
  }
  return event.startDate || event.endDate || '日期待定'
}
