import React from 'react'
import { AlertOctagon, Home, RotateCcw } from 'lucide-react'
import { WoodyButton } from './WoodyPrimitives'

interface ErrorBoundaryProps {
  children: React.ReactNode
  fallback?: React.ReactNode
  onReset?: () => void
}

interface ErrorBoundaryState {
  hasError: boolean
}

export class ErrorBoundary extends React.Component<ErrorBoundaryProps, ErrorBoundaryState> {
  state: ErrorBoundaryState = { hasError: false }

  static getDerivedStateFromError(): ErrorBoundaryState {
    return { hasError: true }
  }

  componentDidCatch(error: Error, info: React.ErrorInfo): void {
    if (import.meta.env.DEV) {
      console.error('ErrorBoundary caught render error:', error, info.componentStack)
    }
  }

  private handleReset = (): void => {
    this.setState({ hasError: false })
    this.props.onReset?.()
  }

  render(): React.ReactNode {
    if (!this.state.hasError) {
      return this.props.children
    }

    if (this.props.fallback) {
      return this.props.fallback
    }

    return (
      <main className="min-h-screen bg-wood-board flex items-center justify-center p-6">
        <section
          role="alert"
          className="w-full max-w-lg wood-panel rounded-2xl overflow-hidden border-[#CBB697]"
        >
          <div className="wood-topbar px-6 py-4 flex items-center gap-3">
            <div className="w-9 h-9 rounded-lg bg-[#B91C1C] flex items-center justify-center text-white">
              <AlertOctagon className="w-5 h-5" aria-hidden={true} />
            </div>
            <div>
              <p className="text-xs uppercase tracking-wider text-[#DFD0B8] font-semibold">
                Kancrew Recovery
              </p>
              <h1 className="text-base font-bold text-[#FDF8F0]">Đã xảy ra lỗi hiển thị</h1>
            </div>
          </div>

          <div className="p-6 space-y-4">
            <p className="text-sm text-[#2C1E16] leading-relaxed">
              Một thành phần trên màn hình gặp sự cố ngoài ý muốn. Dữ liệu đã lưu của bạn vẫn an toàn.
            </p>
            <p className="text-xs text-[#6B5848]">
              Bạn có thể thử khôi phục lại giao diện hiện tại hoặc quay về trang Workspace chính.
            </p>

            <div className="flex flex-wrap items-center gap-2.5 pt-2">
              <WoodyButton variant="primary" onClick={this.handleReset}>
                <RotateCcw className="w-4 h-4" aria-hidden={true} />
                Thử tải lại
              </WoodyButton>
              <a
                href="/workspace"
                className="inline-flex items-center justify-center gap-2 px-3.5 py-2 text-sm font-medium rounded-lg bg-[#FFFDF8] hover:bg-[#FAF5EB] text-[#2C1E16] border border-[#CBB697] transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#D97706]"
              >
                <Home className="w-4 h-4" aria-hidden={true} />
                Về Workspace
              </a>
            </div>
          </div>
        </section>
      </main>
    )
  }
}
