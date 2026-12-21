import { Menu } from 'lucide-react'
import { useState } from 'react'
import { Outlet, useLocation } from 'react-router-dom'
import { Sidebar } from './Sidebar.tsx'

const titles: Record<string, string> = {
  '/dashboard': 'Overview',
  '/dashboard/students': 'Students',
  '/dashboard/collection': 'Collection',
  '/dashboard/performance': 'Performance',
  '/dashboard/reports': 'Reports',
}

export function DashboardLayout() {
  const [open, setOpen] = useState(false)
  const { pathname } = useLocation()
  const title = titles[pathname] ?? 'Dashboard'

  return (
    <div className="min-h-svh bg-slate-100 text-slate-900">
      <Sidebar open={open} onNavigate={() => setOpen(false)} />
      {open ? (
        <button
          type="button"
          aria-label="Close navigation"
          className="fixed inset-0 z-30 bg-slate-950/40 lg:hidden"
          onClick={() => setOpen(false)}
        />
      ) : null}
      <div className="lg:pl-64">
        <header className="sticky top-0 z-20 flex items-center gap-3 border-b border-slate-200 bg-white/90 px-4 py-3 backdrop-blur sm:px-6">
          <button
            type="button"
            className="rounded-lg p-2 text-slate-700 hover:bg-slate-100 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 lg:hidden"
            aria-label="Open navigation"
            aria-expanded={open}
            onClick={() => setOpen(true)}
          >
            <Menu className="size-5" aria-hidden="true" />
          </button>
          <div>
            <p className="text-xs font-medium tracking-wide text-slate-500 uppercase">CodeTrack</p>
            <h1 className="text-lg font-semibold text-slate-950">{title}</h1>
          </div>
        </header>
        <main className="px-4 py-6 sm:px-6 lg:px-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
