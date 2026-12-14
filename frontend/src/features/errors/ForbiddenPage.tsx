import { ShieldAlert } from 'lucide-react'
import { WoodyErrorPage } from './WoodyErrorPage'

export function ForbiddenPage() {
  return (
    <WoodyErrorPage
      code="403"
      badge="ACCESS DENIED"
      title="Bạn không có quyền truy cập"
      description="Tài khoản hiện tại không có quyền mở tài nguyên hoặc khu vực quản trị này. Hãy kiểm tra lại vai trò của bạn hoặc liên hệ Project Owner / System Admin."
      icon={ShieldAlert}
      accentClass="bg-[#B91C1C]"
    />
  )
}
