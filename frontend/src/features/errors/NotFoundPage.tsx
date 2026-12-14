import { Compass } from 'lucide-react'
import { WoodyErrorPage } from './WoodyErrorPage'

export function NotFoundPage() {
  return (
    <WoodyErrorPage
      code="404"
      badge="NOT FOUND"
      title="Không tìm thấy trang bạn yêu cầu"
      description="Đường dẫn có thể không tồn tại, dự án đã được lưu trữ hoặc liên kết mời không còn hiệu lực. Hãy kiểm tra lại địa chỉ hoặc quay về Workspace."
      icon={Compass}
      accentClass="bg-[#D97706]"
    />
  )
}
