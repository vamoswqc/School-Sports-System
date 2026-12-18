import type { AssignedProject } from '@/types/auth'

export type ProjectProgressTag = {
  label: string
  type: 'success' | 'warning' | 'primary' | 'info'
}

export function assignedProjectProgress(project: AssignedProject): ProjectProgressTag {
  if (project.publishedCount > 0 && project.publishedCount >= project.resultCount) {
    return { label: '已发布', type: 'success' }
  }
  if (project.resultCount > 0) {
    const scope = project.approvedCount > 0 ? ` (${project.resultCount}/${project.approvedCount})` : ''
    return { label: `成绩未发布${scope}`, type: 'warning' }
  }
  if (project.eventStatus === 2) {
    return { label: `报名中 (${project.approvedCount}人/队)`, type: 'info' }
  }
  return { label: `待录入成绩 (${project.approvedCount}人/队)`, type: 'primary' }
}

export function scoreModeLabel(scoreType?: string, scoreUnit?: string): string {
  const unit = scoreUnit?.trim()
  switch ((scoreType || '').toUpperCase()) {
    case 'TIME':
      return `计时${unit ? ' · ' + unit : ''}`
    case 'DISTANCE':
      return `计距${unit ? ' · ' + unit : ''}`
    case 'WIN_LOSS':
      return '胜负对抗'
    case 'SCORE':
    default:
      return `计分${unit ? ' · ' + unit : ''}`
  }
}
