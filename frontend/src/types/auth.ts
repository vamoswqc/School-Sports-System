// 登录请求
export interface LoginDTO {
  username: string
  password: string
}

// 注册请求
export interface RegisterDTO {
  username: string
  password: string
  confirmPassword: string
  realName: string
  studentNo?: string
  college?: string
  collegeId?: number
  className?: string
  phone?: string
  email?: string
  gender?: string
}

export interface AssignedProject {
  id: number
  eventId: number
  eventName: string
  name: string
  scoreType: string
  scoreUnit?: string
  participationMode?: string
  competitionFormat?: string
  eventStatus: number
  participationScope?: string
  approvedCount: number
  resultCount: number
  publishedCount: number
}

// 登录响应
export interface LoginVO {
  token: string
  tokenType: string
  expiresIn: number
  userId: number
  username: string
  realName: string
  role: string
  roleName: string
  avatar?: string
  collegeId?: number
  assignedProjectIds?: number[]
  assignedProjects?: AssignedProject[]
  historicalProjects?: AssignedProject[]
  collegeResponsible?: boolean
  hasCollegeReviewAccess?: boolean
  projectResponsible?: boolean
  hasResultManagementAccess?: boolean
  assignedProjectCount?: number
  studentNo?: string
  college?: string
  className?: string
  department?: string
  phone?: string
  email?: string
  gender?: string
  createTime?: string
}

// 通用响应
export interface Result<T = any> {
  code: number
  message: string
  data: T
  timestamp: number
}

// 分页结果
export interface PageResult<T = any> {
  current: number
  size: number
  total: number
  pages: number
  records: T[]
}
