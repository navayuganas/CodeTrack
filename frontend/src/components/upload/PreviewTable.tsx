import { AlertTriangle, CheckCircle2, Search, XCircle } from 'lucide-react'
import { useMemo, useState } from 'react'
import type {
  ParsedStudentRow,
  RowIssue,
  SpreadsheetField,
  UploadSummary,
} from '../../api/students.ts'

type FilterMode = 'ALL' | 'VALID' | 'WARNING' | 'ERROR' | 'MISSING_USERNAME'

type PreviewTableProps = {
  rows: ParsedStudentRow[]
  summary: UploadSummary
}

function issueForField(issues: RowIssue[], field: SpreadsheetField): RowIssue | undefined {
  return (
    issues.find((issue) => issue.field === field && issue.severity === 'ERROR') ??
    issues.find((issue) => issue.field === field)
  )
}

function hasMissingUsername(row: ParsedStudentRow): boolean {
  return !row.leetcodeUsername || !row.codechefUsername || !row.codeforcesUsername
}

export function PreviewTable({ rows, summary }: PreviewTableProps) {
  const [filter, setFilter] = useState<FilterMode>('ALL')
  const [query, setQuery] = useState('')

  const filteredRows = useMemo(() => {
    const q = query.trim().toLowerCase()
    return rows.filter((row) => {
      if (filter === 'VALID' && row.status !== 'VALID') {
        return false
      }
      if (filter === 'WARNING' && row.status !== 'WARNING') {
        return false
      }
      if (filter === 'ERROR' && row.status !== 'ERROR') {
        return false
      }
      if (filter === 'MISSING_USERNAME' && !hasMissingUsername(row)) {
        return false
      }
      if (!q) {
        return true
      }
      return (
        (row.rollNumber ?? '').toLowerCase().includes(q) ||
        (row.studentName ?? '').toLowerCase().includes(q) ||
        (row.email ?? '').toLowerCase().includes(q) ||
        (row.leetcodeUsername ?? '').toLowerCase().includes(q) ||
        (row.codechefUsername ?? '').toLowerCase().includes(q) ||
        (row.codeforcesUsername ?? '').toLowerCase().includes(q)
      )
    })
  }, [rows, filter, query])

  const filters: Array<{ key: FilterMode; label: string; count: number }> = [
    { key: 'ALL', label: 'All rows', count: summary.totalRows },
    { key: 'VALID', label: 'Valid', count: summary.validRows },
    { key: 'WARNING', label: 'Warnings', count: summary.warningRows },
    { key: 'ERROR', label: 'Errors', count: summary.errorRows },
    { key: 'MISSING_USERNAME', label: 'Missing handles', count: summary.missingUsernameRows },
  ]

  return (
    <section className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
      <div className="grid grid-cols-2 gap-3 border-b border-slate-100 p-5 sm:grid-cols-3 lg:grid-cols-6">
        <Metric label="Total rows" value={summary.totalRows} tone="slate" />
        <Metric label="Valid" value={summary.validRows} tone="teal" />
        <Metric label="Warnings" value={summary.warningRows} tone="amber" />
        <Metric label="Errors" value={summary.errorRows} tone={summary.errorRows > 0 ? 'rose' : 'slate'} />
        <Metric
          label="Duplicates"
          value={summary.duplicateRollNumbers}
          tone={summary.duplicateRollNumbers > 0 ? 'rose' : 'slate'}
        />
        <Metric
          label="Missing handles"
          value={summary.missingUsernameRows}
          tone={summary.missingUsernameRows > 0 ? 'amber' : 'slate'}
        />
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-3.5">
        <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Filter preview rows">
          {filters.map((item) => {
            const active = filter === item.key
            return (
              <button
                key={item.key}
                type="button"
                onClick={() => setFilter(item.key)}
                className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold transition focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 ${
                  active
                    ? 'bg-slate-900 text-white'
                    : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                }`}
              >
                {item.label}
                <span className={active ? 'text-slate-300' : 'text-slate-400'}>{item.count}</span>
              </button>
            )
          })}
        </div>

        <label className="relative flex w-full items-center sm:w-64">
          <Search className="pointer-events-none absolute left-3 size-3.5 text-slate-400" aria-hidden="true" />
          <input
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Search name, roll, handle…"
            className="w-full rounded-xl border border-slate-200 bg-slate-50 py-1.5 pr-3 pl-8 text-xs text-slate-900 outline-none transition placeholder:text-slate-400 focus:border-teal-600 focus:bg-white focus:ring-2 focus:ring-teal-600/20"
          />
        </label>
      </div>

      <div className="max-h-[32rem] overflow-auto">
        <table className="w-full min-w-[920px] border-collapse text-left text-xs">
          <thead className="sticky top-0 z-10 border-b border-slate-200 bg-slate-50 text-[11px] font-semibold tracking-wide text-slate-500 uppercase">
            <tr>
              <th className="w-12 px-4 py-3">Row</th>
              <th className="w-24 px-3 py-3">Status</th>
              <th className="px-3 py-3">Roll Number</th>
              <th className="px-3 py-3">Student Name</th>
              <th className="px-3 py-3">Email</th>
              <th className="px-3 py-3">LeetCode</th>
              <th className="px-3 py-3">CodeChef</th>
              <th className="px-3 py-3">Codeforces</th>
              <th className="min-w-[200px] px-4 py-3">Issues</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {filteredRows.length === 0 ? (
              <tr>
                <td colSpan={9} className="px-4 py-10 text-center text-sm text-slate-500">
                  {rows.length === 0
                    ? 'No student rows found in this spreadsheet.'
                    : 'No rows match the selected filter or search query.'}
                </td>
              </tr>
            ) : (
              filteredRows.map((row) => {
                const rollIssue = issueForField(row.issues, 'ROLL_NUMBER')
                const nameIssue = issueForField(row.issues, 'STUDENT_NAME')
                const emailIssue = issueForField(row.issues, 'EMAIL')
                const lcIssue = issueForField(row.issues, 'LEETCODE_USERNAME')
                const ccIssue = issueForField(row.issues, 'CODECHEF_USERNAME')
                const cfIssue = issueForField(row.issues, 'CODEFORCES_USERNAME')

                const rowTint =
                  row.status === 'ERROR'
                    ? 'bg-rose-50/70 shadow-[inset_3px_0_0_#e11d48]'
                    : row.status === 'WARNING'
                      ? 'bg-amber-50/40 shadow-[inset_3px_0_0_#d97706]'
                      : 'bg-white hover:bg-slate-50/70'

                return (
                  <tr key={row.rowNumber} className={rowTint}>
                    <td className="px-4 py-3 font-mono text-slate-500">{row.rowNumber}</td>
                    <td className="px-3 py-3">
                      <StatusBadge status={row.status} />
                    </td>
                    <td className="px-3 py-3">
                      <CellText value={row.rollNumber} issue={rollIssue} emptyLabel="Missing" requiredEmpty />
                    </td>
                    <td className="px-3 py-3">
                      <CellText value={row.studentName} issue={nameIssue} emptyLabel="Missing" requiredEmpty />
                    </td>
                    <td className="px-3 py-3">
                      <CellText value={row.email} issue={emailIssue} emptyLabel="—" />
                    </td>
                    <td className="px-3 py-3">
                      <HandleCell value={row.leetcodeUsername} issue={lcIssue} />
                    </td>
                    <td className="px-3 py-3">
                      <HandleCell value={row.codechefUsername} issue={ccIssue} />
                    </td>
                    <td className="px-3 py-3">
                      <HandleCell value={row.codeforcesUsername} issue={cfIssue} />
                    </td>
                    <td className="px-4 py-3">
                      {row.issues.length === 0 ? (
                        <span className="text-slate-400">None</span>
                      ) : (
                        <ul className="space-y-1">
                          {row.issues.map((issue, idx) => (
                            <li
                              key={`${issue.code}-${idx}`}
                              className={
                                issue.severity === 'ERROR'
                                  ? 'font-medium text-rose-700'
                                  : 'text-amber-800'
                              }
                            >
                              {issue.message}
                            </li>
                          ))}
                        </ul>
                      )}
                    </td>
                  </tr>
                )
              })
            )}
          </tbody>
        </table>
      </div>
    </section>
  )
}

function Metric({
  label,
  value,
  tone,
}: {
  label: string
  value: number
  tone: 'slate' | 'teal' | 'amber' | 'rose'
}) {
  const styles: Record<typeof tone, string> = {
    slate: 'bg-slate-50 text-slate-900',
    teal: 'bg-teal-50 text-teal-900',
    amber: 'bg-amber-50 text-amber-900',
    rose: 'bg-rose-50 text-rose-900',
  }
  return (
    <div className={`rounded-xl px-3.5 py-2.5 ${styles[tone]}`}>
      <p className="text-[11px] font-medium opacity-75">{label}</p>
      <p className="mt-0.5 text-xl font-semibold tabular-nums">{value}</p>
    </div>
  )
}

function StatusBadge({ status }: { status: ParsedStudentRow['status'] }) {
  if (status === 'ERROR') {
    return (
      <span className="inline-flex items-center gap-1 rounded-full bg-rose-100 px-2 py-0.5 text-[11px] font-semibold text-rose-800">
        <XCircle className="size-3" aria-hidden="true" />
        Error
      </span>
    )
  }
  if (status === 'WARNING') {
    return (
      <span className="inline-flex items-center gap-1 rounded-full bg-amber-100 px-2 py-0.5 text-[11px] font-semibold text-amber-900">
        <AlertTriangle className="size-3" aria-hidden="true" />
        Warning
      </span>
    )
  }
  return (
    <span className="inline-flex items-center gap-1 rounded-full bg-teal-100 px-2 py-0.5 text-[11px] font-semibold text-teal-900">
      <CheckCircle2 className="size-3" aria-hidden="true" />
      Valid
    </span>
  )
}

function CellText({
  value,
  issue,
  emptyLabel,
  requiredEmpty = false,
}: {
  value: string | null
  issue?: RowIssue
  emptyLabel: string
  requiredEmpty?: boolean
}) {
  if (!value) {
    return (
      <span
        className={
          requiredEmpty
            ? 'inline-flex rounded-md bg-rose-100 px-1.5 py-0.5 font-semibold text-rose-700'
            : 'text-slate-400'
        }
      >
        {emptyLabel}
      </span>
    )
  }
  const color =
    issue?.severity === 'ERROR'
      ? 'font-semibold text-rose-700 underline decoration-rose-400 decoration-wavy underline-offset-2'
      : issue?.severity === 'WARNING'
        ? 'font-medium text-amber-900'
        : 'font-medium text-slate-900'
  return <span className={color}>{value}</span>
}

function HandleCell({ value, issue }: { value: string | null; issue?: RowIssue }) {
  if (!value) {
    return (
      <span className="inline-flex rounded-md bg-amber-100/80 px-1.5 py-0.5 text-[11px] font-medium text-amber-900">
        Missing
      </span>
    )
  }
  if (issue?.severity === 'WARNING') {
    return (
      <span
        title={issue.message}
        className="inline-flex rounded-md bg-amber-100 px-1.5 py-0.5 font-mono text-[11px] font-medium text-amber-900"
      >
        {value}
      </span>
    )
  }
  return <span className="font-mono text-[11px] text-slate-700">{value}</span>
}
