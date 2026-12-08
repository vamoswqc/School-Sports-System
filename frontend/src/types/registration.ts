export interface ProjectRegistrationSummary {
  deadline?: string
  maxPerCollege: number
  team: boolean
  pending: number
  approved: number
  colleges: { college: string; pending: number; approved: number }[]
}
