import { useEffect, useState } from 'react'
import { fetchHealth, type HealthStatus } from '../../api/health.ts'

type HealthState =
  | { kind: 'loading' }
  | { kind: 'ready'; health: HealthStatus }
  | { kind: 'error'; message: string }

export function HealthCard() {
  const [state, setState] = useState<HealthState>({ kind: 'loading' })

  useEffect(() => {
    const controller = new AbortController()

    fetchHealth(controller.signal)
      .then((health) => {
        setState({ kind: 'ready', health })
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) {
          return
        }
        const message = error instanceof Error ? error.message : 'Unable to reach the API'
        setState({ kind: 'error', message })
      })

    return () => controller.abort()
  }, [])

  return (
    <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-start justify-between gap-4">
        <div>
          <h2 className="text-base font-semibold text-slate-950">API connection</h2>
          <p className="mt-1 text-sm leading-6 text-slate-600">
            The dashboard calls <code className="rounded bg-slate-100 px-1.5 py-0.5 text-xs">GET /api/health</code> on
            the Spring Boot service.
          </p>
        </div>
        <StatusPill state={state} />
      </div>
      <dl className="mt-5 grid gap-3 text-sm sm:grid-cols-3">
        <Detail label="Status" value={state.kind === 'ready' ? state.health.status : '—'} />
        <Detail label="Service" value={state.kind === 'ready' ? state.health.service : '—'} />
        <Detail
          label="Checked"
          value={state.kind === 'ready' ? formatTimestamp(state.health.timestamp) : '—'}
        />
      </dl>
      {state.kind === 'error' ? (
        <p className="mt-4 text-sm text-rose-700" role="alert">
          {state.message}. Start the backend on port 8080 and refresh this page.
        </p>
      ) : null}
    </section>
  )
}

function StatusPill({ state }: { state: HealthState }) {
  const label = state.kind === 'loading' ? 'Checking' : state.kind === 'ready' ? 'Connected' : 'Offline'
  const tone =
    state.kind === 'ready'
      ? 'bg-teal-50 text-teal-800'
      : state.kind === 'error'
        ? 'bg-rose-50 text-rose-700'
        : 'bg-slate-100 text-slate-600'

  return <span className={`rounded-full px-3 py-1 text-xs font-semibold ${tone}`}>{label}</span>
}

function Detail({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-xl bg-slate-50 px-3 py-3">
      <dt className="text-xs font-medium tracking-wide text-slate-500 uppercase">{label}</dt>
      <dd className="mt-1 font-medium text-slate-900">{value}</dd>
    </div>
  )
}

function formatTimestamp(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return value
  }
  return date.toLocaleString()
}
