import React from 'react'
import { Route, Routes } from 'react-router-dom'
import { useSelector } from 'react-redux'
import type { RootState } from '../store'
import { AppLayout } from '../components/layout/AppLayout'
import { LoginPage } from '../features/auth/LoginPage'
import { RegisterPage } from '../features/auth/RegisterPage'
import { ForgotPasswordPage } from '../features/auth/ForgotPasswordPage'
import { ResetPasswordPage } from '../features/auth/ResetPasswordPage'
import { VerifyEmailPage } from '../features/auth/VerifyEmailPage'
import { GoogleCallbackPage } from '../features/auth/GoogleCallbackPage'
import { ProfileSettingsPage } from '../features/auth/ProfileSettingsPage'
import { InviteAcceptPage } from '../features/auth/InviteAcceptPage'
import { NotificationsPage } from '../features/notifications/NotificationsPage'
import { WorkspaceDashboardPage } from '../features/workspace/WorkspaceDashboardPage'
import { MyTasksPage } from '../features/workspace/MyTasksPage'
import { ContactsPage } from '../features/workspace/ContactsPage'
import { KanbanBoardPage } from '../features/board/KanbanBoardPage'
import { ProjectSettingsPage } from '../features/board/ProjectSettingsPage'
import { AdminDashboardPage } from '../features/admin/AdminDashboardPage'
import { NotFoundPage } from '../features/errors/NotFoundPage'
import { ForbiddenPage } from '../features/errors/ForbiddenPage'

function AppShell({ children }: { children: React.ReactNode }) {
  return <AppLayout>{children}</AppLayout>
}

function AdminGuard({ children }: { children: React.ReactNode }) {
  const user = useSelector((s: RootState) => s.auth.user)
  if (user?.systemRole !== 'SYSTEM_ADMIN') {
    return (
      <AppLayout>
        <ForbiddenPage />
      </AppLayout>
    )
  }
  return <AppLayout>{children}</AppLayout>
}

export function AppRouter() {
  return (
    <Routes>
      {/* Auth & Onboarding */}
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />
      <Route path="/verify-email" element={<VerifyEmailPage />} />
      <Route path="/auth/google/callback" element={<GoogleCallbackPage />} />
      <Route path="/invite/:token" element={<InviteAcceptPage />} />

      {/* Workspace & Personal */}
      <Route
        path="/"
        element={
          <AppShell>
            <WorkspaceDashboardPage />
          </AppShell>
        }
      />
      <Route
        path="/workspace"
        element={
          <AppShell>
            <WorkspaceDashboardPage />
          </AppShell>
        }
      />
      <Route
        path="/my-tasks"
        element={
          <AppShell>
            <MyTasksPage />
          </AppShell>
        }
      />
      <Route
        path="/contacts"
        element={
          <AppShell>
            <ContactsPage />
          </AppShell>
        }
      />
      <Route
        path="/profile"
        element={
          <AppShell>
            <ProfileSettingsPage />
          </AppShell>
        }
      />
      <Route
        path="/notifications"
        element={
          <AppShell>
            <NotificationsPage />
          </AppShell>
        }
      />

      {/* Project Board & Settings */}
      <Route
        path="/projects/:projectId/board"
        element={
          <AppShell>
            <KanbanBoardPage />
          </AppShell>
        }
      />
      <Route
        path="/projects/:projectId/settings"
        element={
          <AppShell>
            <ProjectSettingsPage />
          </AppShell>
        }
      />

      {/* System Admin */}
      <Route
        path="/admin"
        element={
          <AdminGuard>
            <AdminDashboardPage />
          </AdminGuard>
        }
      />

      <Route path="/403" element={<ForbiddenPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}
