import { useEffect, useState } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { KanbanSquare, ShieldCheck, Sparkles } from 'lucide-react'
import { api } from '../lib/api'

function HomePage() {
  const [backendStatus, setBackendStatus] = useState<string>('Checking...')

  useEffect(() => {
    api
      .get('/health')
      .then((res) => setBackendStatus(res.data?.status ?? 'UP'))
      .catch(() => setBackendStatus('Offline (Start Spring Boot on :8080)'))
  }, [])

  return (
    <div className="min-h-screen flex items-center justify-center bg-slate-50 p-6">
      <div className="max-w-xl w-full rounded-2xl bg-white p-8 shadow-sm border border-slate-200">
        <div className="flex items-center gap-3 mb-4">
          <div className="p-2.5 rounded-xl bg-indigo-600 text-white">
            <KanbanSquare className="w-6 h-6" />
          </div>
          <div>
            <h1 className="text-2xl font-bold text-slate-900">Kancrew</h1>
            <p className="text-sm text-slate-500">Team Kanban Board with AI &amp; Agentic Features</p>
          </div>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 my-6">
          <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200 flex items-start gap-2.5">
            <ShieldCheck className="w-5 h-5 text-indigo-600 shrink-0 mt-0.5" />
            <div>
              <p className="text-sm font-semibold text-slate-800">Dual-Scope RBAC</p>
              <p className="text-xs text-slate-500">System Admin &amp; Project Owner/Member/Viewer</p>
            </div>
          </div>
          <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200 flex items-start gap-2.5">
            <Sparkles className="w-5 h-5 text-indigo-600 shrink-0 mt-0.5" />
            <div>
              <p className="text-sm font-semibold text-slate-800">LLM + JSON AI</p>
              <p className="text-xs text-slate-500">Story Breakdown &amp; Weekly Progress Alerts</p>
            </div>
          </div>
        </div>

        <div className="flex items-center justify-between text-xs text-slate-600 pt-4 border-t border-slate-100">
          <span>Frontend: React + TS + Tailwind + Redux + Router</span>
          <span className="font-medium text-indigo-600">API: {backendStatus}</span>
        </div>
      </div>
    </div>
  )
}

export function AppRouter() {
  return (
    <Routes>
      <Route path="/" element={<HomePage />} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
