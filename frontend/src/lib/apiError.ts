import type { ApiError, ApiResponse, FieldErrorDetail } from '../types/api.ts'

export interface ParsedApiError {
  status: number
  code: string
  message: string
  fieldErrors: FieldErrorDetail[]
  fieldErrorMap: Record<string, string>
  traceId?: string
}

interface ErrorResponseLike {
  response?: {
    status?: number
    data?: Partial<ApiResponse<unknown>> & { error?: Partial<ApiError> }
  }
  message?: string
}

export function extractApiError(error: unknown): ParsedApiError {
  const err = error as ErrorResponseLike | null | undefined
  const status = err?.response?.status ?? 0
  const apiError = err?.response?.data?.error

  if (apiError && typeof apiError === 'object') {
    const fieldErrors = Array.isArray(apiError.fieldErrors) ? apiError.fieldErrors : []
    const fieldErrorMap: Record<string, string> = {}
    for (const item of fieldErrors) {
      if (item.field && item.message && !(item.field in fieldErrorMap)) {
        fieldErrorMap[item.field] = item.message
      }
    }
    return {
      status,
      code: apiError.code || 'API_ERROR',
      message: apiError.message || 'Yêu cầu không thành công.',
      fieldErrors,
      fieldErrorMap,
      traceId: apiError.traceId,
    }
  }

  if (status === 0) {
    return {
      status: 0,
      code: 'NETWORK_ERROR',
      message: 'Không thể kết nối tới máy chủ. Vui lòng kiểm tra mạng.',
      fieldErrors: [],
      fieldErrorMap: {},
    }
  }

  return {
    status,
    code: `HTTP_${status}`,
    message: err?.response?.data?.message || 'Đã xảy ra lỗi khi xử lý yêu cầu.',
    fieldErrors: [],
    fieldErrorMap: {},
  }
}
