import { FileSpreadsheet, RefreshCw, UploadCloud, X } from 'lucide-react'
import { useRef, useState, type DragEvent } from 'react'
import { formatFileSize, MAX_UPLOAD_BYTES } from '../../api/students.ts'

type DropZoneProps = {
  file: File | null
  sheetName?: string | null
  busy: boolean
  onFileSelected: (file: File) => void
  onValidationError: (message: string) => void
  onClear: () => void
}

const ACCEPTED_EXTENSIONS = ['.csv', '.xlsx']

function validateSelectedFile(file: File): string | null {
  const lower = file.name.toLowerCase()
  if (!ACCEPTED_EXTENSIONS.some((ext) => lower.endsWith(ext))) {
    return 'Unsupported file type. Please upload a .csv or .xlsx spreadsheet.'
  }
  if (file.size === 0) {
    return 'The selected file is empty.'
  }
  if (file.size > MAX_UPLOAD_BYTES) {
    return `File size (${formatFileSize(file.size)}) exceeds the 5 MB limit.`
  }
  return null
}

export function DropZone({
  file,
  sheetName,
  busy,
  onFileSelected,
  onValidationError,
  onClear,
}: DropZoneProps) {
  const inputRef = useRef<HTMLInputElement | null>(null)
  const [dragging, setDragging] = useState(false)

  const handleFile = (candidate: File | undefined) => {
    if (!candidate) {
      return
    }
    const error = validateSelectedFile(candidate)
    if (error) {
      onValidationError(error)
      return
    }
    onFileSelected(candidate)
  }

  const handleDrop = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault()
    setDragging(false)
    if (busy) {
      return
    }
    handleFile(event.dataTransfer.files?.[0])
  }

  const handleDragOver = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault()
    if (!busy && !dragging) {
      setDragging(true)
    }
  }

  const handleDragLeave = (event: DragEvent<HTMLDivElement>) => {
    event.preventDefault()
    if (event.currentTarget.contains(event.relatedTarget as Node | null)) {
      return
    }
    setDragging(false)
  }

  const openPicker = () => {
    if (!busy) {
      inputRef.current?.click()
    }
  }

  const extension = file?.name.toLowerCase().endsWith('.xlsx') ? 'XLSX' : 'CSV'

  return (
    <section className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <input
        ref={inputRef}
        type="file"
        accept=".csv,.xlsx,text/csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        className="hidden"
        aria-label="Upload student spreadsheet"
        onChange={(event) => {
          handleFile(event.target.files?.[0])
          event.target.value = ''
        }}
      />

      {file ? (
        <div
          onDrop={handleDrop}
          onDragOver={handleDragOver}
          onDragLeave={handleDragLeave}
          className={`flex flex-wrap items-center justify-between gap-4 rounded-xl border p-4 transition ${
            dragging ? 'border-teal-600 bg-teal-50/70' : 'border-slate-200 bg-slate-50'
          }`}
        >
          <div className="flex min-w-0 items-center gap-3">
            <span className="grid size-11 shrink-0 place-items-center rounded-xl bg-teal-700 text-white">
              <FileSpreadsheet className="size-5" aria-hidden="true" />
            </span>
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-slate-950">{file.name}</p>
              <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-slate-600">
                <span className="rounded-md bg-white px-2 py-0.5 font-semibold text-teal-800 ring-1 ring-slate-200">
                  {extension}
                </span>
                <span>{formatFileSize(file.size)}</span>
                {sheetName ? (
                  <>
                    <span aria-hidden="true">·</span>
                    <span>Sheet: {sheetName}</span>
                  </>
                ) : null}
              </div>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={openPicker}
              disabled={busy}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-100 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 disabled:opacity-50"
            >
              <RefreshCw className="size-3.5" aria-hidden="true" />
              Replace file
            </button>
            <button
              type="button"
              onClick={onClear}
              disabled={busy}
              className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-600 transition hover:border-rose-200 hover:bg-rose-50 hover:text-rose-700 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-rose-600 disabled:opacity-50"
            >
              <X className="size-3.5" aria-hidden="true" />
              Clear
            </button>
          </div>
        </div>
      ) : (
        <div
          role="button"
          tabIndex={0}
          onClick={openPicker}
          onKeyDown={(event) => {
            if (event.key === 'Enter' || event.key === ' ') {
              event.preventDefault()
              openPicker()
            }
          }}
          onDrop={handleDrop}
          onDragOver={handleDragOver}
          onDragLeave={handleDragLeave}
          className={`flex cursor-pointer flex-col items-center justify-center rounded-xl border-2 border-dashed px-6 py-10 text-center transition focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-teal-700 ${
            dragging
              ? 'border-teal-600 bg-teal-50/70'
              : 'border-slate-300 bg-slate-50/70 hover:border-teal-500 hover:bg-teal-50/30'
          }`}
        >
          <span className="grid size-12 place-items-center rounded-2xl bg-white text-teal-700 shadow-sm ring-1 ring-slate-200">
            <UploadCloud className="size-6" aria-hidden="true" />
          </span>
          <p className="mt-4 text-sm font-semibold text-slate-950">
            Drop your student spreadsheet here, or <span className="text-teal-700 underline">browse files</span>
          </p>
          <p className="mt-1.5 text-xs text-slate-600">
            Accepts <span className="font-medium text-slate-800">.csv</span> and{' '}
            <span className="font-medium text-slate-800">.xlsx</span> files up to 5 MB (max 5,000 rows)
          </p>
          <div className="mt-4 flex flex-wrap items-center justify-center gap-1.5 text-[11px] text-slate-500">
            {['Roll Number*', 'Student Name*', 'Email', 'LeetCode', 'CodeChef', 'Codeforces'].map((col) => (
              <span key={col} className="rounded-full bg-white px-2.5 py-0.5 ring-1 ring-slate-200">
                {col}
              </span>
            ))}
          </div>
        </div>
      )}
    </section>
  )
}
