import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  Loader2,
  Play,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
  Users,
} from 'lucide-react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  fetchCurrentStats,
  fetchPlatforms,
  fetchSingleLookup,
  isFailedStatus,
  isRetryableStatus,
  lookupForPlatform,
  type LookupStatus,
  type PlatformId,
  type PlatformInfo,
  type PlatformLookup,
  type UnifiedStudentStats,
} from '../api/platforms.ts'

const PLATFORM_ORDER: PlatformId[] = ['CODEFORCES', 'LEETCODE', 'CODECHEF']

function cellKey(rollNumber: string, platform: PlatformId): string {
  return `${rollNumber}::${platform}`
}

export function CollectionPage() {
  const [platforms, setPlatforms] = useState<PlatformInfo[]>([])
  const [students, setStudents] = useState<UnifiedStudentStats[]>([])
  const [loadingInitial, setLoadingInitial] = useState(true)
  const [inFlight, setInFlight] = useState<Set<string>>(new Set())
  const [runningBatch, setRunningBatch] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const cancelRef = useRef(false)

  useEffect(() => {
    cancelRef.current = false
    const controller = new AbortController()
    Promise.all([fetchPlatforms(controller.signal), fetchCurrentStats(controller.signal)])
      .then(([platformList, statsList]) => {
        setPlatforms(platformList)
        setStudents(statsList)
      })
      .catch((err: unknown) => {
        if (controller.signal.aborted) {
          return
        }
        setError(err instanceof Error ? err.message : 'Unable to load platform status.')
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setLoadingInitial(false)
        }
      })

    return () => {
      cancelRef.current = true
      controller.abort()
    }
  }, [])

  const platformMap = useMemo(() => {
    const map = new Map<PlatformId, PlatformInfo>()
    for (const info of platforms) {
      map.set(info.platform, info)
    }
    return map
  }, [platforms])

  const orderedPlatforms = useMemo(() => {
    return PLATFORM_ORDER.map((id) => platformMap.get(id)).filter((item): item is PlatformInfo => Boolean(item))
  }, [platformMap])

  const markInFlight = (key: string, active: boolean) => {
    setInFlight((prev) => {
      const next = new Set(prev)
      if (active) {
        next.add(key)
      } else {
        next.delete(key)
      }
      return next
    })
  }

  const updateStudentRow = (updated: UnifiedStudentStats) => {
    setStudents((prev) => prev.map((row) => (row.rollNumber === updated.rollNumber ? updated : row)))
  }

  const runSingle = async (rollNumber: string, platform: PlatformId, forceRefresh: boolean) => {
    const key = cellKey(rollNumber, platform)
    markInFlight(key, true)
    setError(null)
    try {
      const updated = await fetchSingleLookup(rollNumber, platform, forceRefresh)
      updateStudentRow(updated)
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : `Failed to query ${platform} for ${rollNumber}.`)
    } finally {
      markInFlight(key, false)
    }
  }

  const runBatch = async (targets: Array<{ rollNumber: string; platform: PlatformId; forceRefresh: boolean }>) => {
    if (targets.length === 0 || runningBatch) {
      return
    }
    cancelRef.current = false
    setRunningBatch(true)
    setError(null)
    try {
      for (const target of targets) {
        if (cancelRef.current) {
          break
        }
        await runSingle(target.rollNumber, target.platform, target.forceRefresh)
      }
    } finally {
      setRunningBatch(false)
    }
  }

  const handleCollectAll = () => {
    const targets: Array<{ rollNumber: string; platform: PlatformId; forceRefresh: boolean }> = []
    for (const student of students) {
      for (const platform of PLATFORM_ORDER) {
        const lookup = lookupForPlatform(student, platform)
        if (lookup.status === 'NOT_PROVIDED') {
          continue
        }
        targets.push({ rollNumber: student.rollNumber, platform, forceRefresh: false })
      }
    }
    void runBatch(targets)
  }

  const handleRetryAllFailed = () => {
    const targets: Array<{ rollNumber: string; platform: PlatformId; forceRefresh: boolean }> = []
    for (const student of students) {
      for (const platform of PLATFORM_ORDER) {
        const info = platformMap.get(platform)
        if (!info?.supported) {
          continue
        }
        const lookup = lookupForPlatform(student, platform)
        if (lookup.status !== 'NOT_PROVIDED' && isRetryableStatus(lookup.status)) {
          targets.push({ rollNumber: student.rollNumber, platform, forceRefresh: true })
        }
      }
    }
    void runBatch(targets)
  }

  const failedSupportedCount = useMemo(() => {
    let count = 0
    for (const student of students) {
      for (const platform of PLATFORM_ORDER) {
        const info = platformMap.get(platform)
        if (!info?.supported) {
          continue
        }
        const lookup = lookupForPlatform(student, platform)
        if (lookup.status !== 'NOT_PROVIDED' && isFailedStatus(lookup.status)) {
          count++
        }
      }
    }
    return count
  }, [students, platformMap])

  return (
    <div className="mx-auto grid max-w-6xl gap-5">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="max-w-2xl">
          <h2 className="text-xl font-semibold text-slate-950">Platform data collection</h2>
          <p className="mt-1 text-sm leading-6 text-slate-600">
            Fetch real public statistics for confirmed students using permitted platform APIs only. Unavailable fields
            stay <code className="rounded bg-slate-200/70 px-1 py-0.5 text-xs">null</code> (shown as —), never
            fabricated zeros.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleRetryAllFailed}
            disabled={runningBatch || students.length === 0 || failedSupportedCount === 0}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <RefreshCw className="size-3.5" aria-hidden="true" />
            Retry failed ({failedSupportedCount})
          </button>
          <button
            type="button"
            onClick={handleCollectAll}
            disabled={runningBatch || students.length === 0}
            className="inline-flex items-center gap-2 rounded-xl bg-teal-700 px-4 py-2 text-xs font-semibold text-white transition hover:bg-teal-800 disabled:cursor-not-allowed disabled:bg-slate-300"
          >
            {runningBatch ? (
              <>
                <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                Collecting…
              </>
            ) : (
              <>
                <Play className="size-3.5" aria-hidden="true" />
                Collect platform data
              </>
            )}
          </button>
        </div>
      </div>

      {error ? (
        <div
          className="flex items-start gap-3 rounded-2xl border border-rose-200 bg-rose-50 px-5 py-4 text-sm text-rose-800"
          role="alert"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-600" aria-hidden="true" />
          <p>{error}</p>
        </div>
      ) : null}

      <section className="grid gap-4 md:grid-cols-3" aria-label="Platform integration status">
        {orderedPlatforms.map((info) => {
          const counts = summarizePlatform(students, info.platform, inFlight)
          return (
            <article
              key={info.platform}
              className="flex flex-col rounded-2xl border border-slate-200 bg-white p-5 shadow-sm"
            >
              <div className="flex items-start justify-between gap-3">
                <div className="flex items-center gap-2.5">
                  <span
                    className={`grid size-9 place-items-center rounded-xl ${
                      info.supported ? 'bg-teal-50 text-teal-700' : 'bg-amber-50 text-amber-700'
                    }`}
                  >
                    {info.supported ? (
                      <ShieldCheck className="size-4" aria-hidden="true" />
                    ) : (
                      <ShieldAlert className="size-4" aria-hidden="true" />
                    )}
                  </span>
                  <div>
                    <h3 className="text-sm font-semibold text-slate-950">{info.name}</h3>
                    <p className="text-[11px] font-medium text-slate-500">
                      {info.supported ? 'Official public API' : 'No permitted public API'}
                    </p>
                  </div>
                </div>
                <span
                  className={`rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                    counts.loading > 0
                      ? 'bg-sky-50 text-sky-700'
                      : info.supported
                        ? 'bg-teal-50 text-teal-800'
                        : 'bg-amber-50 text-amber-800'
                  }`}
                >
                  {counts.loading > 0 ? `Fetching (${counts.loading})` : info.supported ? 'Active' : 'Unavailable'}
                </span>
              </div>

              <p className="mt-3 text-xs leading-5 text-slate-600">{info.note}</p>

              <dl className="mt-4 grid grid-cols-3 gap-2 text-center text-xs">
                <MiniStat label="Success" value={counts.success} tone="teal" />
                {info.supported ? (
                  <MiniStat label="Failed" value={counts.failed} tone={counts.failed > 0 ? 'rose' : 'slate'} />
                ) : (
                  <MiniStat label="Unavailable" value={counts.unavailable} tone={counts.unavailable > 0 ? 'amber' : 'slate'} />
                )}
                <MiniStat label="Pending" value={counts.pending} tone="slate" />
              </dl>

              <p className="mt-3 border-t border-slate-100 pt-3 text-[11px] text-slate-500">
                Rate limit: <span className="font-medium text-slate-700">{info.rateLimitPolicy}</span>
              </p>
            </article>
          )
        })}
      </section>

      {loadingInitial ? (
        <div className="flex items-center gap-3 rounded-2xl border border-slate-200 bg-white px-5 py-6 text-sm text-slate-600 shadow-sm">
          <Loader2 className="size-4 animate-spin text-teal-700" aria-hidden="true" />
          Loading platform status and confirmed roster…
        </div>
      ) : students.length === 0 ? (
        <section className="flex flex-col items-center rounded-2xl border border-slate-200 bg-white px-6 py-12 text-center shadow-sm">
          <span className="grid size-12 place-items-center rounded-2xl bg-slate-100 text-slate-500">
            <Users className="size-6" aria-hidden="true" />
          </span>
          <h3 className="mt-4 text-sm font-semibold text-slate-950">No students loaded in memory yet</h3>
          <p className="mt-1 max-w-md text-xs leading-5 text-slate-600">
            Upload and confirm a student spreadsheet first so CodeTrack knows which platform usernames to query.
          </p>
          <Link
            to="/dashboard/students"
            className="mt-4 rounded-xl bg-teal-700 px-4 py-2 text-xs font-semibold text-white transition hover:bg-teal-800"
          >
            Go to Students Upload
          </Link>
        </section>
      ) : (
        <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="w-full min-w-[960px] border-collapse text-left text-xs">
              <thead className="border-b border-slate-200 bg-slate-50 text-[11px] font-semibold tracking-wide text-slate-500 uppercase">
                <tr>
                  <th className="px-4 py-3">Student</th>
                  <th className="px-4 py-3">Codeforces</th>
                  <th className="px-4 py-3">LeetCode</th>
                  <th className="px-4 py-3">CodeChef</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {students.map((student) => (
                  <tr key={student.rollNumber} className="align-top hover:bg-slate-50/50">
                    <td className="px-4 py-4">
                      <p className="font-semibold text-slate-950">{student.studentName}</p>
                      <p className="mt-0.5 font-mono text-[11px] text-slate-500">{student.rollNumber}</p>
                    </td>
                    {PLATFORM_ORDER.map((platform) => {
                      const lookup = lookupForPlatform(student, platform)
                      const supported = platformMap.get(platform)?.supported ?? false
                      const loading = inFlight.has(cellKey(student.rollNumber, platform))
                      return (
                        <td key={platform} className="px-4 py-4">
                          <LookupCell
                            lookup={lookup}
                            supported={supported}
                            loading={loading}
                            disabled={runningBatch && !loading}
                            onRetry={() => {
                              void runSingle(student.rollNumber, platform, true)
                            }}
                          />
                        </td>
                      )
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}
    </div>
  )
}

function LookupCell({
  lookup,
  supported,
  loading,
  disabled,
  onRetry,
}: {
  lookup: PlatformLookup
  supported: boolean
  loading: boolean
  disabled: boolean
  onRetry: () => void
}) {
  if (lookup.status === 'NOT_PROVIDED') {
    return <span className="text-[11px] text-slate-400">No username provided</span>
  }

  return (
    <div className="space-y-1.5">
      <div className="flex flex-wrap items-center gap-2">
        <span className="font-mono text-[11px] font-medium text-slate-800">{lookup.username ?? '—'}</span>
        {loading ? (
          <span className="inline-flex items-center gap-1 rounded-full bg-sky-50 px-2 py-0.5 text-[10px] font-semibold text-sky-700">
            <Loader2 className="size-3 animate-spin" aria-hidden="true" />
            Fetching
          </span>
        ) : (
          <StatusBadge status={lookup.status} />
        )}
        {lookup.cached && !loading ? (
          <span className="rounded-full bg-slate-100 px-1.5 py-0.5 text-[10px] font-medium text-slate-500">
            Cached
          </span>
        ) : null}
      </div>

      {lookup.status === 'SUCCESS' || lookup.status === 'PARTIAL' ? (
        <div className="grid grid-cols-3 gap-1.5 rounded-lg bg-slate-50 p-2 text-[11px]">
          <div>
            <span className="block text-[10px] text-slate-500">Solved</span>
            <span className="font-semibold text-slate-900">
              {lookup.stats.totalSolved === null ? '—' : lookup.stats.totalSolved}
            </span>
          </div>
          <div>
            <span className="block text-[10px] text-slate-500">Rating</span>
            <span className="font-semibold text-slate-900">
              {lookup.stats.currentRating === null ? '—' : lookup.stats.currentRating}
            </span>
          </div>
          <div>
            <span className="block text-[10px] text-slate-500">Contests</span>
            <span className="font-semibold text-slate-900">
              {lookup.stats.contestParticipation === null ? '—' : lookup.stats.contestParticipation}
            </span>
          </div>
          {lookup.codeforces?.rankTitle ? (
            <div className="col-span-3 border-t border-slate-200/70 pt-1 text-[10px] text-slate-600">
              Rank: <span className="font-medium capitalize text-slate-800">{lookup.codeforces.rankTitle}</span>
              {lookup.codeforces.maxRating !== null ? ` · Max ${lookup.codeforces.maxRating}` : ''}
            </div>
          ) : null}
        </div>
      ) : null}

      {lookup.detail ? (
        <p
          className={`text-[11px] leading-4 ${
            lookup.status === 'UNAVAILABLE'
              ? 'text-amber-800'
              : isFailedStatus(lookup.status)
                ? 'text-rose-700'
                : 'text-slate-500'
          }`}
        >
          {lookup.detail}
        </p>
      ) : null}

      {supported && !loading && (isFailedStatus(lookup.status) || lookup.status === 'NOT_FETCHED' || lookup.status === 'SUCCESS') ? (
        <button
          type="button"
          onClick={onRetry}
          disabled={disabled}
          className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2 py-1 text-[11px] font-semibold text-slate-700 transition hover:bg-slate-100 disabled:opacity-50"
        >
          <RefreshCw className="size-3" aria-hidden="true" />
          {lookup.status === 'NOT_FETCHED' ? 'Fetch' : lookup.status === 'SUCCESS' ? 'Refresh' : 'Retry'}
        </button>
      ) : null}
    </div>
  )
}

function StatusBadge({ status }: { status: LookupStatus }) {
  if (status === 'SUCCESS') {
    return (
      <span className="inline-flex items-center gap-1 rounded-full bg-teal-50 px-2 py-0.5 text-[10px] font-semibold text-teal-800">
        <CheckCircle2 className="size-3" aria-hidden="true" />
        Success
      </span>
    )
  }
  if (status === 'PARTIAL') {
    return (
      <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-2 py-0.5 text-[10px] font-semibold text-amber-900">
        <AlertTriangle className="size-3" aria-hidden="true" />
        Partial
      </span>
    )
  }
  if (status === 'UNAVAILABLE') {
    return (
      <span className="rounded-full bg-amber-50 px-2 py-0.5 text-[10px] font-semibold text-amber-800">
        Unavailable
      </span>
    )
  }
  if (status === 'NOT_FETCHED') {
    return (
      <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-semibold text-slate-600">
        Pending
      </span>
    )
  }
  const label =
    status === 'RATE_LIMITED'
      ? 'Rate limited'
      : status === 'NOT_FOUND'
        ? 'Not found'
        : status === 'INVALID_USERNAME'
          ? 'Invalid handle'
          : 'Failed'
  return (
    <span className="inline-flex items-center gap-1 rounded-full bg-rose-50 px-2 py-0.5 text-[10px] font-semibold text-rose-700">
      <AlertCircle className="size-3" aria-hidden="true" />
      {label}
    </span>
  )
}

function MiniStat({
  label,
  value,
  tone,
}: {
  label: string
  value: number
  tone: 'slate' | 'teal' | 'amber' | 'rose'
}) {
  const styles: Record<typeof tone, string> = {
    slate: 'bg-slate-50 text-slate-800',
    teal: 'bg-teal-50 text-teal-900',
    amber: 'bg-amber-50 text-amber-900',
    rose: 'bg-rose-50 text-rose-900',
  }
  return (
    <div className={`rounded-lg px-2 py-1.5 ${styles[tone]}`}>
      <dt className="text-[10px] opacity-75">{label}</dt>
      <dd className="text-sm font-semibold tabular-nums">{value}</dd>
    </div>
  )
}

function summarizePlatform(students: UnifiedStudentStats[], platform: PlatformId, inFlight: Set<string>) {
  let success = 0
  let failed = 0
  let unavailable = 0
  let pending = 0
  let loading = 0
  for (const student of students) {
    if (inFlight.has(cellKey(student.rollNumber, platform))) {
      loading++
      continue
    }
    const status = lookupForPlatform(student, platform).status
    if (status === 'NOT_PROVIDED') {
      continue
    }
    if (status === 'SUCCESS') {
      success++
    } else if (status === 'NOT_FETCHED') {
      pending++
    } else if (status === 'UNAVAILABLE') {
      unavailable++
    } else {
      failed++
    }
  }
  return { success, failed, unavailable, pending, loading }
}
