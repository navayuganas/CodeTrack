import { BrowserRouter, Route, Routes } from 'react-router-dom'
import { DashboardLayout } from './components/layout/DashboardLayout.tsx'
import { LandingPage } from './pages/LandingPage.tsx'
import { OverviewPage } from './pages/OverviewPage.tsx'
import { PlaceholderPage } from './pages/PlaceholderPage.tsx'

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/dashboard" element={<DashboardLayout />}>
          <Route index element={<OverviewPage />} />
          <Route
            path="students"
            element={
              <PlaceholderPage description="Student profiles and coding activity will be added in a later phase." />
            }
          />
          <Route
            path="performance"
            element={
              <PlaceholderPage description="Performance scoring and comparisons will be added in a later phase." />
            }
          />
          <Route
            path="reports"
            element={
              <PlaceholderPage description="Report generation will be added in a later phase." />
            }
          />
        </Route>
      </Routes>
    </BrowserRouter>
  )
}
