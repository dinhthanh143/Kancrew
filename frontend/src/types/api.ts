export interface FieldErrorDetail {
  field: string
  message: string
  code?: string
}

export interface ApiError {
  code: string
  message: string
  fieldErrors: FieldErrorDetail[]
  traceId: string
  timestamp: string
}

export interface ApiResponse<T> {
  success: boolean
  data?: T
  message?: string
  error?: ApiError
  timestamp: string
}

export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  first: boolean
  last: boolean
  hasNext: boolean
  hasPrevious: boolean
}
