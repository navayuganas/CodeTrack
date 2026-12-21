import { AlertCircle, AlertTriangle, CheckCircle2, Loader2, ShieldCheck, Users } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  confirmStudents,
  FIELD_META,
  fetchStudents,
  uploadSpreadsheet,
  type ColumnMapping,
  type SpreadsheetField,
  type SpreadsheetPreviewResponse,
  type StudentProfile,
  type TableCandidate,
  type UploadOptions,
} from '../api/students.ts'
import { ColumnMapper } from '../components/upload/ColumnMapper.tsx'
import { DropZone } from '../components/upload/DropZone.tsx'
import { PreviewTable } from '../components/upload/PreviewTable.tsx'
import { TableSelector } from '../components/upload/TableSelector.tsx'

export function StudentsPage() {
  const [file, setFile] = useState<File | null>(null)
  const [preview, setPreview] = useState<SpreadsheetPreviewResponse | null>(null)
  const [draftMapping, setDraftMapping] = useState<ColumnMapping | null>(null)
  const [loading, setLoading] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [confirmedRoster, setConfirmedRoster] = useState<StudentProfile[] | null>(null)
  const [existingRoster, setExistingRoster] = useState<StudentProfile[]>([])

  useEffect(() => {
    const controller = new AbortController()
    fetchStudents(controller.signal)
      .then((list) => setExistingRoster(list))
      .catch(() => {
        // Non-blocking: backend may be offline or roster empty.
      })
    return () => controller.abort()
  }, [])

  const runUpload = async (targetFile: File, options?: UploadOptions) => {
    setLoading(true)
    setError(null)
    setConfirmedRoster(null)
    try {
      const result = await uploadSpreadsheet(targetFile, options)
      setFile(targetFile)
      setPreview(result)
      setDraftMapping({ ...result.columnMapping })
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : 'Unable to process the spreadsheet.'
      setError(message)
      if (!options) {
        setFile(targetFile)
        setPreview(null)
        setDraftMapping(null)
      }
    } finally {
      setLoading(false)
    }
  }

  const handleClear = () => {
    setFile(null)
    setPreview(null)
    setDraftMapping(null)
    setError(null)
    setConfirmedRoster(null)
  }

  const handleSelectCandidate = (candidate: TableCandidate) => {
    if (!file) {
      return
    }
    void runUpload(file, { candidateId: candidate.id })
  }

  const handleSelectManual = (sheetIndex: number, headerRow: number) => {
    if (!file) {
      return
    }
    void runUpload(file, { sheetIndex, headerRow })
  }

  const handleMappingChange = (field: SpreadsheetField, columnIndex: number | null) => {
    setDraftMapping((prev) => (prev ? { ...prev, [field]: columnIndex } : prev))
  }

  const handleApplyMapping = () => {
    if (!file || !draftMapping || !preview) {
      return
    }
    void runUpload(file, {
      candidateId: preview.selectedCandidateId,
      sheetIndex: preview.selectedCandidateId ? undefined : preview.selectedSheetIndex,
      headerRow: preview.selectedCandidateId ? undefined : preview.selectedHeaderRowNumber,
      mapping: draftMapping,
    })
  }

  const handleResetMapping = () => {
    if (!preview) {
      return
    }
    setDraftMapping({ ...preview.autoDetectedMapping })
  }

  const mappingDirty =
    preview !== null &&
    draftMapping !== null &&
    FIELD_META.some((meta) => draftMapping[meta.key] !== preview.columnMapping[meta.key])

  const handleConfirm = async () => {
    if (!preview || !preview.summary.canConfirm || mappingDirty) {
      return
    }
    setConfirming(true)
    setError(null)
    try {
      const payload: StudentProfile[] = preview.rows.map((row) => ({
        rollNumber: row.rollNumber ?? '',
        studentName: row.studentName ?? '',
        email: row.email,
        leetcodeUsername: row.leetcodeUsername,
        codechefUsername: row.codechefUsername,
        codeforcesUsername: row.codeforcesUsername,
      }))
      const saved = await confirmStudents(payload)
      setConfirmedRoster(saved)
      setExistingRoster(saved)
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Unable to confirm the student roster.')
    } finally {
      setConfirming(false)
    }
  }

  return (
    <div className="mx-auto grid max-w-6xl gap-5">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="max-w-2xl">
          <h2 className="text-xl font-semibold text-slate-950">Upload student spreadsheet</h2>
          <p className="mt-1 text-sm leading-6 text-slate-600">
            Import a CSV or XLSX roster, verify detected columns, and review row-level validation before confirming.
            Records stay strictly in memory—no database is used and platform collection does not start yet.
          </p>
        </div>

        {existingRoster.length > 0 ? (
          <div className="inline-flex items-center gap-2 rounded-full border border-teal-200 bg-teal-50 px-3.5 py-1.5 text-xs font-semibold text-teal-900">
            <Users className="size-3.5" aria-hidden="true" />
            {existingRoster.length} {existingRoster.length === 1 ? 'student' : 'students'} loaded in memory
          </div>
        ) : null}
      </div>

      <DropZone
        file={file}
        sheetName={preview?.sheetName}
        busy={loading || confirming}
        onFileSelected={(selected) => {
          void runUpload(selected)
        }}
        onValidationError={(message) => {
          setError(message)
        }}
        onClear={handleClear}
      />

      {loading ? (
        <div
          className="flex items-center gap-3 rounded-2xl border border-slate-200 bg-white px-5 py-4 text-sm text-slate-700 shadow-sm"
          role="status"
        >
          <Loader2 className="size-4 animate-spin text-teal-700" aria-hidden="true" />
          Parsing and validating spreadsheet…
        </div>
      ) : null}

      {error ? (
        <div
          className="flex items-start gap-3 rounded-2xl border border-rose-200 bg-rose-50 px-5 py-4 text-sm text-rose-800"
          role="alert"
        >
          <AlertCircle className="mt-0.5 size-4 shrink-0 text-rose-600" aria-hidden="true" />
          <p>{error}</p>
        </div>
      ) : null}

      {confirmedRoster ? (
        <div
          className="flex flex-wrap items-start justify-between gap-4 rounded-2xl border border-teal-200 bg-teal-50 px-5 py-4 text-teal-950"
          role="status"
        >
          <div className="flex items-start gap-3">
            <CheckCircle2 className="mt-0.5 size-5 shrink-0 text-teal-700" aria-hidden="true" />
            <div>
              <p className="text-sm font-semibold">
                {confirmedRoster.length} {confirmedRoster.length === 1 ? 'student' : 'students'} confirmed and held in
                memory
              </p>
              <p className="mt-1 text-xs leading-5 text-teal-800">
                The roster is validated and ready for statistics collection in the next phase. No platform requests
                have been triggered.
              </p>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <Link
              to="/dashboard/collection"
              className="rounded-xl bg-teal-700 px-3.5 py-1.5 text-xs font-semibold text-white transition hover:bg-teal-800"
            >
              Fetch platform data
            </Link>
            <button
              type="button"
              onClick={handleClear}
              className="rounded-xl border border-teal-300 bg-white px-3 py-1.5 text-xs font-semibold text-teal-900 transition hover:bg-teal-100"
            >
              Upload another file
            </button>
          </div>
        </div>
      ) : null}

      {preview && draftMapping ? (
        <>
          {preview.fileErrors.length > 0 ? (
            <div className="rounded-2xl border border-rose-200 bg-rose-50 px-5 py-4" role="alert">
              <div className="flex items-center gap-2 text-sm font-semibold text-rose-900">
                <AlertCircle className="size-4 text-rose-600" aria-hidden="true" />
                Action required
              </div>
              <ul className="mt-2 list-disc space-y-1 pl-5 text-xs text-rose-800">
                {preview.fileErrors.map((msg) => (
                  <li key={msg}>{msg}</li>
                ))}
              </ul>
            </div>
          ) : null}

          {preview.fileWarnings.length > 0 ? (
            <div className="rounded-2xl border border-amber-200 bg-amber-50 px-5 py-4">
              <div className="flex items-center gap-2 text-sm font-semibold text-amber-900">
                <AlertTriangle className="size-4 text-amber-600" aria-hidden="true" />
                Spreadsheet notes
              </div>
              <ul className="mt-2 list-disc space-y-1 pl-5 text-xs text-amber-800">
                {preview.fileWarnings.map((msg) => (
                  <li key={msg}>{msg}</li>
                ))}
              </ul>
            </div>
          ) : null}

          <TableSelector
            preview={preview}
            busy={loading || confirming}
            onSelectCandidate={handleSelectCandidate}
            onSelectManual={handleSelectManual}
          />

          <ColumnMapper
            headers={preview.headers}
            draftMapping={draftMapping}
            autoDetectedMapping={preview.autoDetectedMapping}
            appliedMapping={preview.columnMapping}
            missingRequiredColumns={preview.missingRequiredColumns}
            busy={loading || confirming}
            onChangeField={handleMappingChange}
            onApply={handleApplyMapping}
            onReset={handleResetMapping}
          />

          <PreviewTable rows={preview.rows} summary={preview.summary} />

          <section className="sticky bottom-4 z-10 flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-slate-200 bg-white/95 px-5 py-4 shadow-lg backdrop-blur">
            <div className="flex items-start gap-3">
              <ShieldCheck
                className={`mt-0.5 size-5 shrink-0 ${
                  preview.summary.canConfirm && !mappingDirty ? 'text-teal-700' : 'text-slate-400'
                }`}
                aria-hidden="true"
              />
              <div>
                <p className="text-sm font-semibold text-slate-950">
                  {mappingDirty
                    ? 'Apply your column mapping changes before confirming'
                    : preview.summary.canConfirm
                      ? `Ready to confirm ${preview.summary.totalRows} ${
                          preview.summary.totalRows === 1 ? 'student' : 'students'
                        }`
                      : 'Resolve validation errors before confirming'}
                </p>
                <p className="mt-0.5 text-xs text-slate-600">
                  {mappingDirty
                    ? 'Click "Apply mapping & re-validate" above so the preview reflects your updated columns.'
                    : preview.summary.errorRows > 0
                      ? `${preview.summary.errorRows} error ${
                          preview.summary.errorRows === 1 ? 'row' : 'rows'
                        } found. Fix the spreadsheet and re-upload to proceed.`
                      : preview.summary.missingUsernameRows > 0
                        ? `${preview.summary.missingUsernameRows} ${
                            preview.summary.missingUsernameRows === 1 ? 'row has' : 'rows have'
                          } missing platform usernames (allowed). Statistics collection will not start yet.`
                        : 'All rows passed validation. Confirming stores the roster in memory for the next phase.'}
                </p>
              </div>
            </div>

            <button
              type="button"
              onClick={() => {
                void handleConfirm()
              }}
              disabled={!preview.summary.canConfirm || mappingDirty || loading || confirming || confirmedRoster !== null}
              className="inline-flex items-center gap-2 rounded-xl bg-teal-700 px-5 py-2.5 text-sm font-semibold text-white transition hover:bg-teal-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 disabled:cursor-not-allowed disabled:bg-slate-300"
            >
              {confirming ? (
                <>
                  <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  Confirming…
                </>
              ) : confirmedRoster !== null ? (
                <>
                  <CheckCircle2 className="size-4" aria-hidden="true" />
                  Roster confirmed
                </>
              ) : (
                `Confirm ${preview.summary.totalRows} ${preview.summary.totalRows === 1 ? 'student' : 'students'}`
              )}
            </button>
          </section>
        </>
      ) : null}
    </div>
  )
}
