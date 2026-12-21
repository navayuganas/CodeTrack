export type PlatformId = 'LEETCODE' | 'CODECHEF' | 'CODEFORCES'

export type LookupStatus =
  | 'SUCCESS'
  | 'PARTIAL'
  | 'NOT_FOUND'
  | 'INVALID_USERNAME'
  | 'RATE_LIMITED'
  | 'UNAVAILABLE'
  | 'FAILED'
  | 'NOT_PROVIDED'
  | 'NOT_FETCHED'

export type PlatformAccessMode = 'OFFICIAL_PUBLIC_API' | 'UNAVAILABLE_NO_PUBLIC_API'

export type PlatformInfo = {
  platform: PlatformId
  name: string
  accessMode: PlatformAccessMode
  supported: boolean
  rateLimitPolicy: string
  note: string
  providedFields: string[]
}

export type ContestRatingPoint = {
  contestName: string | null
  contestRank: number | null
  rating: number | null
  ratedAt: string | null
}

export type SharedStats = {
  totalSolved: number | null
  easySolved: number | null
  mediumSolved: number | null
  hardSolved: number | null
  currentRating: number | null
  globalRank: number | null
  contestParticipation: number | null
  ratingHistory: ContestRatingPoint[] | null
}

export type CodeforcesDetails = {
  rankTitle: string | null
  maxRating: number | null
  maxRankTitle: string | null
}

export type PlatformLookup = {
  platform: PlatformId
  username: string | null
  status: LookupStatus
  detail: string | null
  fetchedAt: string | null
  cached: boolean
  stats: SharedStats
  codeforces: CodeforcesDetails | null
}

export type UnifiedStudentStats = {
  rollNumber: string
  studentName: string
  email: string | null
  leetcode: PlatformLookup
  codechef: PlatformLookup
  codeforces: PlatformLookup
}

const apiBaseUrl = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '')

async function readErrorMessage(response: Response, fallback: string): Promise<string> {
  try {
    const body = (await response.json()) as { message?: string }
    if (body && typeof body.message === 'string' && body.message.trim().length > 0) {
      return body.message
    }
  } catch {
    // Non-JSON response.
  }
  return `${fallback} (HTTP ${response.status})`
}

export async function fetchPlatforms(signal?: AbortSignal): Promise<PlatformInfo[]> {
  const response = await fetch(`${apiBaseUrl}/api/platforms`, { signal })
  if (!response.ok) {
    throw new Error(await readErrorMessage(response, 'Could not load platform capabilities'))
  }
  return (await response.json()) as PlatformInfo[]
}

export async function fetchCurrentStats(signal?: AbortSignal): Promise<UnifiedStudentStats[]> {
  const response = await fetch(`${apiBaseUrl}/api/stats`, { signal })
  if (!response.ok) {
    throw new Error(await readErrorMessage(response, 'Could not load collection status'))
  }
  return (await response.json()) as UnifiedStudentStats[]
}

export async function fetchSingleLookup(
  rollNumber: string,
  platform: PlatformId,
  forceRefresh = false,
): Promise<UnifiedStudentStats> {
  const response = await fetch(`${apiBaseUrl}/api/stats/fetch`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ rollNumber, platform, forceRefresh }),
  })
  if (!response.ok) {
    throw new Error(await readErrorMessage(response, `Failed to fetch ${platform} for ${rollNumber}`))
  }
  return (await response.json()) as UnifiedStudentStats
}

export function lookupForPlatform(student: UnifiedStudentStats, platform: PlatformId): PlatformLookup {
  if (platform === 'LEETCODE') {
    return student.leetcode
  }
  if (platform === 'CODECHEF') {
    return student.codechef
  }
  return student.codeforces
}

export function isRetryableStatus(status: LookupStatus): boolean {
  return (
    status === 'FAILED' ||
    status === 'RATE_LIMITED' ||
    status === 'PARTIAL' ||
    status === 'UNAVAILABLE' ||
    status === 'NOT_FETCHED'
  )
}

export function isFailedStatus(status: LookupStatus): boolean {
  return (
    status === 'FAILED' ||
    status === 'RATE_LIMITED' ||
    status === 'NOT_FOUND' ||
    status === 'INVALID_USERNAME' ||
    status === 'PARTIAL'
  )
}
