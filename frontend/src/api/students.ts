export type SpreadsheetField =
  | 'ROLL_NUMBER'
  | 'STUDENT_NAME'
  | 'EMAIL'
  | 'LEETCODE_USERNAME'
  | 'CODECHEF_USERNAME'
  | 'CODEFORCES_USERNAME'

export type SpreadsheetFileType = 'CSV' | 'XLSX'
export type RowStatus = 'VALID' | 'WARNING' | 'ERROR'
export type IssueSeverity = 'ERROR' | 'WARNING'
export type DetectionStatus = 'RECOMMENDED' | 'MULTIPLE_CANDIDATES' | 'MANUAL_REQUIRED'

export type SpreadsheetColumn = {
  index: number
  name: string
}

export type ColumnMapping = Record<SpreadsheetField, number | null>

export type SheetSummary = {
  index: number
  name: string
  totalRows: number
  maxColumns: number
  nonEmptyRows: number
}

export type RawRowPreview = {
  rowNumber: number
  values: string[]
}

export type TableCandidate = {
  id: string
  sheetIndex: number
  sheetName: string
  headerRowNumber: number
  startColumnIndex: number
  endColumnIndex: number
  dataStartRowNumber: number
  dataEndRowNumber: number
  headers: SpreadsheetColumn[]
  columnMapping: ColumnMapping
  estimatedStudentRows: number
  confidence: number
  recommended: boolean
  reason: string
  sampleRows: Array<Record<string, string>>
}

export type RowIssue = {
  severity: IssueSeverity
  field: SpreadsheetField
  code: string
  message: string
}

export type ParsedStudentRow = {
  rowNumber: number
  rollNumber: string | null
  studentName: string | null
  email: string | null
  leetcodeUsername: string | null
  codechefUsername: string | null
  codeforcesUsername: string | null
  status: RowStatus
  issues: RowIssue[]
  rawValues: string[]
}

export type UploadSummary = {
  totalRows: number
  validRows: number
  warningRows: number
  errorRows: number
  duplicateRollNumbers: number
  missingUsernameRows: number
  canConfirm: boolean
}

export type SpreadsheetPreviewResponse = {
  fileName: string
  fileSizeBytes: number
  fileType: SpreadsheetFileType
  sheetName: string | null
  headers: SpreadsheetColumn[]
  columnMapping: ColumnMapping
  autoDetectedMapping: ColumnMapping
  missingRequiredColumns: SpreadsheetField[]
  missingOptionalColumns: SpreadsheetField[]
  rows: ParsedStudentRow[]
  fileWarnings: string[]
  fileErrors: string[]
  summary: UploadSummary
  sheets: SheetSummary[]
  candidates: TableCandidate[]
  selectedCandidateId: string | null
  selectedSheetIndex: number | null
  selectedHeaderRowNumber: number | null
  selectionRequired: boolean
  detectionStatus: DetectionStatus
  detectionConfidence: number | null
  sheetRowsPreview: RawRowPreview[]
}

export type UploadOptions = {
  candidateId?: string | null
  sheetIndex?: number | null
  headerRow?: number | null
  mapping?: ColumnMapping | null
}

export type StudentProfile = {
  rollNumber: string
  studentName: string
  email: string | null
  leetcodeUsername: string | null
  codechefUsername: string | null
  codeforcesUsername: string | null
}

export const FIELD_META: Array<{
  key: SpreadsheetField
  label: string
  required: boolean
  hint: string
}> = [
  { key: 'ROLL_NUMBER', label: 'Roll Number', required: true, hint: 'Unique student ID or Reg No' },
  { key: 'STUDENT_NAME', label: 'Student Name', required: true, hint: 'Full name of the student' },
  { key: 'EMAIL', label: 'Email', required: false, hint: 'Optional contact email' },
  { key: 'LEETCODE_USERNAME', label: 'LeetCode Username', required: false, hint: 'Handle only (not URL)' },
  { key: 'CODECHEF_USERNAME', label: 'CodeChef Username', required: false, hint: 'Handle only (not URL)' },
  { key: 'CODEFORCES_USERNAME', label: 'Codeforces Username', required: false, hint: 'Handle only (not URL)' },
]

export const MAX_UPLOAD_BYTES = 5 * 1024 * 1024

const apiBaseUrl = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '')

async function readErrorMessage(response: Response, fallback: string): Promise<string> {
  try {
    const body = (await response.json()) as { message?: string }
    if (body && typeof body.message === 'string' && body.message.trim().length > 0) {
      return body.message
    }
  } catch {
    // Non-JSON response; fall through to default message.
  }
  return `${fallback} (HTTP ${response.status})`
}

export async function uploadSpreadsheet(
  file: File,
  options?: UploadOptions,
  signal?: AbortSignal,
): Promise<SpreadsheetPreviewResponse> {
  const formData = new FormData()
  formData.append('file', file)
  if (options?.candidateId) {
    formData.append('candidateId', options.candidateId)
  }
  if (options?.sheetIndex !== null && options?.sheetIndex !== undefined) {
    formData.append('sheetIndex', String(options.sheetIndex))
  }
  if (options?.headerRow !== null && options?.headerRow !== undefined) {
    formData.append('headerRow', String(options.headerRow))
  }
  if (options?.mapping) {
    formData.append('mapping', JSON.stringify(options.mapping))
  }

  const response = await fetch(`${apiBaseUrl}/api/students/upload`, {
    method: 'POST',
    body: formData,
    signal,
  })

  if (!response.ok) {
    throw new Error(await readErrorMessage(response, 'Upload failed'))
  }

  return (await response.json()) as SpreadsheetPreviewResponse
}

export async function confirmStudents(students: StudentProfile[]): Promise<StudentProfile[]> {
  const response = await fetch(`${apiBaseUrl}/api/students`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ students }),
  })

  if (!response.ok) {
    throw new Error(await readErrorMessage(response, 'Could not confirm roster'))
  }

  return (await response.json()) as StudentProfile[]
}

export async function fetchStudents(signal?: AbortSignal): Promise<StudentProfile[]> {
  const response = await fetch(`${apiBaseUrl}/api/students`, { signal })
  if (!response.ok) {
    throw new Error(await readErrorMessage(response, 'Could not load current roster'))
  }
  return (await response.json()) as StudentProfile[]
}

export function formatFileSize(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes} B`
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`
  }
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}
