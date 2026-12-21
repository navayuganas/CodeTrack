import { CloudDownload, FileText, LayoutDashboard, LineChart, Users } from 'lucide-react'
import { NavLink } from 'react-router-dom'
import { Brand } from '../Brand.tsx'

const items = [
  { to: '/dashboard', label: 'Overview', icon: LayoutDashboard, end: true },
  { to: '/dashboard/students', label: 'Students', icon: Users, end: false },
  { to: '/dashboard/collection', label: 'Collection', icon: CloudDownload, end: false },
  { to: '/dashboard/performance', label: 'Performance', icon: LineChart, end: false },
  { to: '/dashboard/reports', label: 'Reports', icon: FileText, end: false },
]

type SidebarProps = {
  open: boolean
  onNavigate: () => void
}

export function Sidebar({ open, onNavigate }: SidebarProps) {
  return (
    <aside
      className={`fixed inset-y-0 left-0 z-40 flex w-64 flex-col border-r border-white/5 bg-slate-950 text-slate-200 transition-transform duration-200 lg:translate-x-0 ${
        open ? 'translate-x-0' : '-translate-x-full'
      }`}
    >
      <div className="px-5 py-5">
        <Brand tone="light" />
      </div>
      <nav aria-label="Dashboard" className="flex flex-1 flex-col gap-1 px-3">
        {items.map((item) => {
          const Icon = item.icon
          return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              onClick={onNavigate}
              className={({ isActive }) =>
                `flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm font-medium transition focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-400 ${
                  isActive
                    ? 'bg-white/10 text-white'
                    : 'text-slate-300 hover:bg-white/5 hover:text-white'
                }`
              }
            >
              <Icon className="size-4 shrink-0" aria-hidden="true" />
              {item.label}
            </NavLink>
          )
        })}
      </nav>
      <p className="px-5 py-5 text-xs leading-5 text-slate-500">
        Student coding performance monitoring
      </p>
    </aside>
  )
}
