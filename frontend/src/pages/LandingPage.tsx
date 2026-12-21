import { ArrowRight, FileBarChart, LineChart, Users } from 'lucide-react'
import { Link } from 'react-router-dom'
import { Brand } from '../components/Brand.tsx'

const highlights = [
  {
    title: 'Follow coding activity',
    description: 'Keep a clear view of how each student practices over time.',
    icon: Users,
  },
  {
    title: 'Read performance trends',
    description: 'Turn coding work into trends that are easy to scan and compare.',
    icon: LineChart,
  },
  {
    title: 'Prepare reports',
    description: 'Give instructors a starting point for progress reports.',
    icon: FileBarChart,
  },
]

export function LandingPage() {
  return (
    <div className="min-h-svh bg-[#f4f7fb] text-slate-900">
      <header className="mx-auto flex max-w-6xl items-center justify-between px-5 py-5 sm:px-8">
        <Brand />
        <Link
          to="/dashboard"
          className="rounded-xl bg-teal-700 px-4 py-2 text-sm font-semibold text-white shadow-sm transition hover:bg-teal-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700"
        >
          Get Started
        </Link>
      </header>

      <main className="mx-auto grid max-w-6xl items-center gap-12 px-5 py-10 sm:px-8 lg:grid-cols-[1.1fr_0.9fr] lg:py-16">
        <section>
          <p className="text-sm font-semibold tracking-wide text-teal-800 uppercase">
            Student coding performance
          </p>
          <h1 className="mt-3 max-w-xl text-4xl font-semibold tracking-tight text-slate-950 sm:text-5xl">
            CodeTrack
          </h1>
          <p className="mt-4 max-w-xl text-lg leading-8 text-slate-600">
            A monitoring and report workspace for student coding performance. Track progress, review trends, and
            prepare reports from one place.
          </p>
          <div className="mt-8 flex flex-wrap items-center gap-4">
            <Link
              to="/dashboard"
              className="inline-flex items-center gap-2 rounded-xl bg-slate-950 px-5 py-3 text-sm font-semibold text-white shadow-sm transition hover:bg-slate-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-950"
            >
              Get Started
              <ArrowRight className="size-4" aria-hidden="true" />
            </Link>
            <p className="text-sm text-slate-500">Opens the dashboard shell. No account required.</p>
          </div>
        </section>

        <aside className="rounded-3xl border border-slate-200 bg-white p-6 shadow-sm">
          <p className="text-xs font-semibold tracking-wide text-slate-500 uppercase">This phase</p>
          <h2 className="mt-2 text-2xl font-semibold tracking-tight text-slate-950">Project foundation</h2>
          <ul className="mt-6 space-y-4">
            <li className="flex gap-3">
              <span className="mt-1 size-2 shrink-0 rounded-full bg-teal-600" />
              <p className="text-sm leading-6 text-slate-600">React dashboard shell with sidebar navigation.</p>
            </li>
            <li className="flex gap-3">
              <span className="mt-1 size-2 shrink-0 rounded-full bg-teal-600" />
              <p className="text-sm leading-6 text-slate-600">Spring Boot API with a health check and CORS for the Vite app.</p>
            </li>
            <li className="flex gap-3">
              <span className="mt-1 size-2 shrink-0 rounded-full bg-teal-600" />
              <p className="text-sm leading-6 text-slate-600">No database or sign-in yet, so later modules can plug in cleanly.</p>
            </li>
          </ul>
        </aside>
      </main>

      <section className="mx-auto grid max-w-6xl gap-4 px-5 pb-16 sm:px-8 md:grid-cols-3">
        {highlights.map((item) => {
          const Icon = item.icon
          return (
            <article key={item.title} className="rounded-2xl border border-slate-200 bg-white p-5">
              <span className="grid size-10 place-items-center rounded-xl bg-teal-50 text-teal-800">
                <Icon className="size-5" aria-hidden="true" />
              </span>
              <h2 className="mt-4 text-base font-semibold text-slate-950">{item.title}</h2>
              <p className="mt-2 text-sm leading-6 text-slate-600">{item.description}</p>
            </article>
          )
        })}
      </section>
    </div>
  )
}
