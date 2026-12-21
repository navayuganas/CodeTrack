import { BrowserRouter, Route, Routes } from 'react-router-dom'
import { DashboardLayout } from './components/layout/DashboardLayout.tsx'
import { CollectionPage } from './pages/CollectionPage.tsx'
import { LandingPage } from './pages/LandingPage.tsx'
import { OverviewPage } from './pages/OverviewPage.tsx'
import { PlaceholderPage } from './pages/PlaceholderPage.tsx'
import { StudentsPage } from './pages/StudentsPage.tsx'

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/dashboard" element={<DashboardLayout />}>
          <Route index element={<OverviewPage />} />
          <Route path="students" element={<StudentsPage />} />
          <Route path="collection" element={<CollectionPage />} />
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
