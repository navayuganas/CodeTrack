import { AlertCircle, ChevronDown, ChevronUp, RotateCcw, SlidersHorizontal } from 'lucide-react'
import { useState } from 'react'
import {
  FIELD_META,
  type ColumnMapping,
  type SpreadsheetColumn,
  type SpreadsheetField,
} from '../../api/students.ts'

type ColumnMapperProps = {
  headers: SpreadsheetColumn[]
  draftMapping: ColumnMapping
  autoDetectedMapping: ColumnMapping
  appliedMapping: ColumnMapping
  missingRequiredColumns: SpreadsheetField[]
  busy: boolean
  onChangeField: (field: SpreadsheetField, columnIndex: number | null) => void
  onApply: () => void
  onReset: () => void
}

function columnLetter(index: number): string {
  let result = ''
  let current = index
  while (current >= 0) {
    result = String.fromCharCode((current % 26) + 65) + result
    current = Math.floor(current / 26) - 1
  }
  return result
}

function findDuplicateAssignments(mapping: ColumnMapping): Set<SpreadsheetField> {
  const seen = new Map<number, SpreadsheetField>()
  const duplicates = new Set<SpreadsheetField>()
  for (const meta of FIELD_META) {
    const col = mapping[meta.key]
    if (col === null) {
      continue
    }
    const existing = seen.get(col)
    if (existing) {
      duplicates.add(existing)
      duplicates.add(meta.key)
    } else {
      seen.set(col, meta.key)
    }
  }
  return duplicates
}

export function ColumnMapper({
  headers,
  draftMapping,
  autoDetectedMapping,
  appliedMapping,
  missingRequiredColumns,
  busy,
  onChangeField,
  onApply,
  onReset,
}: ColumnMapperProps) {
  const [expanded, setExpanded] = useState(missingRequiredColumns.length > 0)
  const isDirty = FIELD_META.some((meta) => draftMapping[meta.key] !== appliedMapping[meta.key])
  const differsFromAuto = FIELD_META.some((meta) => draftMapping[meta.key] !== autoDetectedMapping[meta.key])
  const duplicateFields = findDuplicateAssignments(draftMapping)
  const hasDuplicates = duplicateFields.size > 0
  const open = expanded || missingRequiredColumns.length > 0

  return (
    <section className="rounded-2xl border border-slate-200 bg-white shadow-sm">
      <button
        type="button"
        onClick={() => setExpanded((prev) => !prev)}
        className="flex w-full items-center justify-between gap-4 px-5 py-4 text-left focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-[-2px] focus-visible:outline-teal-700"
        aria-expanded={open}
      >
        <div className="flex items-center gap-3">
          <span
            className={`grid size-9 place-items-center rounded-xl ${
              missingRequiredColumns.length > 0
                ? 'bg-rose-50 text-rose-700'
                : 'bg-slate-100 text-slate-700'
            }`}
          >
            <SlidersHorizontal className="size-4" aria-hidden="true" />
          </span>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="text-sm font-semibold text-slate-950">Column mapping</h2>
              {missingRequiredColumns.length > 0 ? (
                <span className="rounded-full bg-rose-50 px-2 py-0.5 text-[11px] font-semibold text-rose-700">
                  {missingRequiredColumns.length} required missing
                </span>
              ) : (
                <span className="rounded-full bg-teal-50 px-2 py-0.5 text-[11px] font-semibold text-teal-800">
                  All required mapped
                </span>
              )}
              {isDirty ? (
                <span className="rounded-full bg-amber-50 px-2 py-0.5 text-[11px] font-semibold text-amber-800">
                  Unapplied changes
                </span>
              ) : null}
            </div>
            <p className="mt-0.5 text-xs text-slate-500">
              Review or override which spreadsheet column maps to each CodeTrack field.
            </p>
          </div>
        </div>
        {open ? (
          <ChevronUp className="size-4 shrink-0 text-slate-400" aria-hidden="true" />
        ) : (
          <ChevronDown className="size-4 shrink-0 text-slate-400" aria-hidden="true" />
        )}
      </button>

      {open ? (
        <div className="border-t border-slate-100 px-5 py-4">
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {FIELD_META.map((meta) => {
              const selected = draftMapping[meta.key]
              const autoValue = autoDetectedMapping[meta.key]
              const isMissingRequired = meta.required && selected === null
              const isDuplicate = duplicateFields.has(meta.key)
              const isManual = selected !== autoValue

              return (
                <label
                  key={meta.key}
                  className={`flex flex-col gap-1.5 rounded-xl border p-3 ${
                    isMissingRequired || isDuplicate
                      ? 'border-rose-300 bg-rose-50/40'
                      : selected === null
                        ? 'border-slate-200 bg-slate-50/70'
                        : 'border-slate-200 bg-white'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-semibold text-slate-900">
                      {meta.label}
                      {meta.required ? <span className="ml-0.5 text-rose-600">*</span> : null}
                    </span>
                    <span
                      className={`text-[10px] font-semibold tracking-wide uppercase ${
                        isDuplicate || isMissingRequired
                          ? 'text-rose-700'
                          : isManual
                            ? 'text-teal-700'
                            : selected !== null
                              ? 'text-slate-400'
                              : 'text-amber-700'
                      }`}
                    >
                      {isDuplicate
                        ? 'Duplicate'
                        : isMissingRequired
                          ? 'Required'
                          : isManual
                            ? 'Manual'
                            : selected !== null
                              ? 'Auto'
                              : 'Optional'}
                    </span>
                  </div>
                  <select
                    value={selected === null ? '' : String(selected)}
                    disabled={busy}
                    onChange={(event) => {
                      const raw = event.target.value
                      onChangeField(meta.key, raw === '' ? null : Number(raw))
                    }}
                    className="rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs font-medium text-slate-900 outline-none transition focus:border-teal-600 focus:ring-2 focus:ring-teal-600/20 disabled:opacity-60"
                  >
                    <option value="">Not mapped</option>
                    {headers.map((header) => (
                      <option key={header.index} value={String(header.index)}>
                        {columnLetter(header.index)} · {header.name}
                      </option>
                    ))}
                  </select>
                  <span className="text-[11px] text-slate-500">{meta.hint}</span>
                </label>
              )
            })}
          </div>

          {hasDuplicates ? (
            <p className="mt-3 flex items-center gap-1.5 text-xs font-medium text-rose-700" role="alert">
              <AlertCircle className="size-3.5 shrink-0" aria-hidden="true" />
              Each spreadsheet column can only be mapped to one field. Adjust the highlighted selectors.
            </p>
          ) : null}

          <div className="mt-4 flex flex-wrap items-center justify-end gap-2">
            {differsFromAuto ? (
              <button
                type="button"
                onClick={onReset}
                disabled={busy}
                className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-100 disabled:opacity-50"
              >
                <RotateCcw className="size-3.5" aria-hidden="true" />
                Reset to auto-detected
              </button>
            ) : null}
            <button
              type="button"
              onClick={onApply}
              disabled={busy || !isDirty || hasDuplicates}
              className="rounded-xl bg-teal-700 px-4 py-2 text-xs font-semibold text-white transition hover:bg-teal-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 disabled:cursor-not-allowed disabled:bg-slate-300"
            >
              {busy ? 'Applying…' : 'Apply mapping & re-validate'}
            </button>
          </div>
        </div>
      ) : null}
    </section>
  )
}
