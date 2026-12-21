import { CheckCircle2, Layers, Sparkles, Table2 } from 'lucide-react'
import { useState } from 'react'
import type { SpreadsheetPreviewResponse, TableCandidate } from '../../api/students.ts'

type TableSelectorProps = {
  preview: SpreadsheetPreviewResponse
  busy: boolean
  onSelectCandidate: (candidate: TableCandidate) => void
  onSelectManual: (sheetIndex: number, headerRow: number) => void
}

export function TableSelector({
  preview,
  busy,
  onSelectCandidate,
  onSelectManual,
}: TableSelectorProps) {
  const [showManual, setShowManual] = useState(preview.detectionStatus === 'MANUAL_REQUIRED')
  const [manualSheet, setManualSheet] = useState(preview.selectedSheetIndex ?? 0)
  const [manualHeaderRow, setManualHeaderRow] = useState(preview.selectedHeaderRowNumber ?? 1)

  const detectionBadge =
    preview.detectionStatus === 'RECOMMENDED'
      ? { label: 'Auto-detected', tone: 'bg-teal-50 text-teal-800' }
      : preview.detectionStatus === 'MULTIPLE_CANDIDATES'
        ? { label: 'Choose table', tone: 'bg-amber-50 text-amber-800' }
        : { label: 'Manual selection needed', tone: 'bg-rose-50 text-rose-700' }

  const showCandidateGrid = preview.candidates.length > 0

  return (
    <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <span className="grid size-9 shrink-0 place-items-center rounded-xl bg-teal-50 text-teal-700">
            <Layers className="size-4" aria-hidden="true" />
          </span>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="text-sm font-semibold text-slate-950">Workbook discovery</h2>
              <span className={`rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${detectionBadge.tone}`}>
                {detectionBadge.label}
              </span>
              {preview.detectionConfidence !== null ? (
                <span className="text-[11px] font-medium text-slate-500">
                  {preview.detectionConfidence.toFixed(0)}% confidence
                </span>
              ) : null}
            </div>
            <p className="mt-0.5 text-xs text-slate-500">
              Inspected {preview.sheets.length}{' '}
              {preview.sheets.length === 1 ? 'worksheet' : 'worksheets'} · Found {preview.candidates.length}{' '}
              candidate student {preview.candidates.length === 1 ? 'table' : 'tables'}.
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={() => setShowManual((prev) => !prev)}
          className="rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 transition hover:bg-slate-50"
        >
          {showManual ? 'Hide manual controls' : 'Manual sheet / header row'}
        </button>
      </div>

      {preview.sheets.length > 1 ? (
        <div className="mt-3 flex flex-wrap gap-1.5">
          {preview.sheets.map((sheet) => {
            const active = preview.selectedSheetIndex === sheet.index
            return (
              <span
                key={sheet.index}
                className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[11px] font-medium ${
                  active
                    ? 'bg-slate-900 text-white'
                    : 'bg-slate-100 text-slate-600'
                }`}
              >
                {sheet.name}
                <span className={active ? 'text-slate-300' : 'text-slate-400'}>
                  {sheet.nonEmptyRows} rows
                </span>
              </span>
            )
          })}
        </div>
      ) : null}

      {showCandidateGrid ? (
        <div className="mt-4 grid gap-3 md:grid-cols-2">
          {preview.candidates.map((candidate) => {
            const selected = preview.selectedCandidateId === candidate.id
            return (
              <button
                key={candidate.id}
                type="button"
                disabled={busy}
                onClick={() => onSelectCandidate(candidate)}
                className={`flex flex-col rounded-xl border p-4 text-left transition focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 disabled:opacity-60 ${
                  selected
                    ? 'border-teal-600 bg-teal-50/40 ring-1 ring-teal-600/30'
                    : 'border-slate-200 bg-slate-50/40 hover:border-teal-400 hover:bg-white'
                }`}
              >
                <div className="flex w-full items-start justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <Table2 className="size-4 shrink-0 text-teal-700" aria-hidden="true" />
                    <span className="text-xs font-semibold text-slate-950">{candidate.sheetName}</span>
                    <span className="rounded bg-white px-1.5 py-0.5 text-[10px] font-medium text-slate-600 ring-1 ring-slate-200">
                      Header row {candidate.headerRowNumber}
                    </span>
                  </div>
                  <div className="flex items-center gap-1.5">
                    {candidate.recommended ? (
                      <span className="inline-flex items-center gap-1 rounded-full bg-teal-100 px-2 py-0.5 text-[10px] font-semibold text-teal-900">
                        <Sparkles className="size-2.5" aria-hidden="true" />
                        Recommended
                      </span>
                    ) : null}
                    {selected ? <CheckCircle2 className="size-4 text-teal-700" aria-hidden="true" /> : null}
                  </div>
                </div>

                <p className="mt-1.5 text-[11px] text-slate-600">
                  {candidate.reason} · Confidence{' '}
                  <span className="font-semibold text-slate-900">{candidate.confidence.toFixed(0)}%</span>
                </p>

                <div className="mt-2 flex flex-wrap gap-1">
                  {candidate.headers.slice(0, 6).map((h) => (
                    <span
                      key={h.index}
                      className="rounded-md bg-white px-1.5 py-0.5 text-[10px] text-slate-700 ring-1 ring-slate-200"
                    >
                      {h.name}
                    </span>
                  ))}
                  {candidate.headers.length > 6 ? (
                    <span className="px-1 py-0.5 text-[10px] text-slate-400">
                      +{candidate.headers.length - 6} more
                    </span>
                  ) : null}
                </div>

                {candidate.sampleRows.length > 0 ? (
                  <p className="mt-2 truncate text-[10px] text-slate-500">
                    Sample:{' '}
                    {candidate.sampleRows
                      .slice(0, 2)
                      .map((r) => [r.ROLL_NUMBER, r.STUDENT_NAME].filter(Boolean).join(' · '))
                      .filter(Boolean)
                      .join('  |  ')}
                  </p>
                ) : null}
              </button>
            )
          })}
        </div>
      ) : null}

      {showManual ? (
        <div className="mt-4 rounded-xl border border-slate-200 bg-slate-50 p-4">
          <p className="text-xs font-semibold text-slate-900">Manual worksheet &amp; header row</p>
          <p className="mt-0.5 text-[11px] text-slate-500">
            Select which worksheet contains the roster and which 1-based row number holds the column headers.
          </p>
          <div className="mt-3 flex flex-wrap items-end gap-3">
            <label className="flex flex-col gap-1 text-xs">
              <span className="font-medium text-slate-700">Worksheet</span>
              <select
                value={manualSheet}
                onChange={(e) => setManualSheet(Number(e.target.value))}
                disabled={busy}
                className="rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs text-slate-900"
              >
                {preview.sheets.map((s) => (
                  <option key={s.index} value={s.index}>
                    {s.name} ({s.nonEmptyRows} rows)
                  </option>
                ))}
              </select>
            </label>
            <label className="flex flex-col gap-1 text-xs">
              <span className="font-medium text-slate-700">Header row #</span>
              <input
                type="number"
                min={1}
                value={manualHeaderRow}
                onChange={(e) => setManualHeaderRow(Math.max(1, Number(e.target.value) || 1))}
                disabled={busy}
                className="w-24 rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs text-slate-900"
              />
            </label>
            <button
              type="button"
              disabled={busy}
              onClick={() => onSelectManual(manualSheet, manualHeaderRow)}
              className="rounded-xl bg-slate-900 px-4 py-2 text-xs font-semibold text-white transition hover:bg-slate-800 disabled:opacity-50"
            >
              Load table
            </button>
          </div>

          {preview.sheetRowsPreview.length > 0 ? (
            <div className="mt-3 max-h-40 overflow-auto rounded-lg border border-slate-200 bg-white">
              <table className="w-full border-collapse text-left text-[11px]">
                <tbody className="divide-y divide-slate-100">
                  {preview.sheetRowsPreview.slice(0, 10).map((raw) => (
                    <tr
                      key={raw.rowNumber}
                      onClick={() => setManualHeaderRow(raw.rowNumber)}
                      className={`cursor-pointer ${
                        manualHeaderRow === raw.rowNumber
                          ? 'bg-teal-50 font-semibold text-teal-900'
                          : 'hover:bg-slate-50'
                      }`}
                    >
                      <td className="w-10 px-2.5 py-1.5 font-mono text-slate-400">{raw.rowNumber}</td>
                      <td className="truncate px-2.5 py-1.5 text-slate-700">
                        {raw.values.filter(Boolean).slice(0, 6).join('  |  ')}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : null}
        </div>
      ) : null}
    </section>
  )
}
