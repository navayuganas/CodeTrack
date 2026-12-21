import { Link } from 'react-router-dom'

type BrandProps = {
  tone?: 'dark' | 'light'
}

export function Brand({ tone = 'dark' }: BrandProps) {
  const text = tone === 'light' ? 'text-white' : 'text-slate-950'

  return (
    <Link to="/" className={`inline-flex items-center gap-2.5 font-semibold tracking-tight ${text}`}>
      <span className="grid size-9 place-items-center rounded-xl bg-teal-700 text-xs font-bold tracking-wide text-white">
        CT
      </span>
      CodeTrack
    </Link>
  )
}
