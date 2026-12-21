import { HealthCard } from '../components/dashboard/HealthCard.tsx'
import { PreviewChart } from '../components/dashboard/PreviewChart.tsx'

export function OverviewPage() {
  return (
    <div className="mx-auto grid max-w-5xl gap-4">
      <p className="max-w-2xl text-sm leading-6 text-slate-600">
        This overview confirms the frontend can reach the backend. Student records, scoring, and report generation
        come in later phases.
      </p>
      <HealthCard />
      <PreviewChart />
    </div>
  )
}
