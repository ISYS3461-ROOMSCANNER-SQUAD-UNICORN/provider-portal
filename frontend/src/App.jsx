import BookingDetailPage from './features/bookings/pages/BookingDetailPage.jsx'
import { useSyncExternalStore } from 'react'
import { Navigate, NavLink, Route, Routes, useLocation } from 'react-router'
import SetupPage from './app/pages/SetupPage.jsx'
import { AccountsPage, ActivatePage, LoginPage, RegisterPage } from './features/auth/index.js'
import { ProfilePage } from './features/profile/index.js'
import { PropertyPage, BranchFormPage, RoomListingPage, RoomListingFormPage } from './features/property/index.js'
import { DiscountsPage } from './features/discounts/index.js'
import { BookingsPage } from './features/bookings/index.js'
import { RatingsPage } from './features/ratings/index.js'
import { SubscriptionPage } from './features/subscription/index.js'
import './App.css'
import { getAccessToken, subscribe } from './shared/api/session.js'

const links = [
  ['/', 'Overview'], ['/accounts', 'Accounts'], ['/profile', 'Profile'],
  ['/properties', 'Properties'], ['/discounts', 'Discounts'], ['/bookings', 'Bookings'],
  ['/ratings', 'Ratings'], ['/subscription', 'Subscription'],
]

export default function App() {
  return (
    <Routes>
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/activate" element={<ActivatePage />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/*" element={<Workspace />} />
    </Routes>
  )
}

function Workspace() {
  const loggedIn = useSyncExternalStore(subscribe, getAccessToken) !== null
  const { pathname, search } = useLocation()
  if (!loggedIn) {
    return <Navigate to="/login" replace state={{ from: pathname + search }} />
  }
  return (
    <div className="app-shell">
      <a className="skip-link" href="#main-content">Skip to content</a>
      <aside className="sidebar">
        <NavLink to="/" className="brand" aria-label="RoomScanner home">
          <span className="brand-mark" aria-hidden="true">R</span>
          <span>RoomScanner<small>Provider Portal</small></span>
        </NavLink>
        <span className="nav-label">Workspace</span>
        <nav aria-label="Main navigation">
          {links.map(([to, label]) => <NavLink key={to} to={to} end={to === '/'}>{label}</NavLink>)}
        </nav>
        <div className="sidebar-footer"><span className="environment-dot" /> Development scaffold</div>
      </aside>
      <main id="main-content" className="main-content" tabIndex={-1}>
        <header className="topbar"><span>Team Unicorn</span><span className="version-label">Milestone 2</span></header>
        <Routes>
          <Route path="/" element={<SetupPage />} />
          <Route path="/accounts" element={<AccountsPage />} />
          <Route path="/profile" element={<ProfilePage />} />
          
          {/* Properties/Branches */}
          <Route path="/properties" element={<PropertyPage />} />
          <Route path="/properties/new" element={<BranchFormPage />} />
          <Route path="/properties/:branchId/edit" element={<BranchFormPage />} />          
          
          {/* Properties/Rooms */}
          <Route path="/properties/:branchId/rooms" element={<RoomListingPage />} />
          <Route path="/properties/:branchId/rooms/new" element={<RoomListingFormPage />} />
          <Route path="/properties/:branchId/rooms/:roomListingId/edit" element={<RoomListingFormPage />} />
          
          {/* Discounts */}
          <Route path="/discounts" element={<DiscountsPage />} />
          
          <Route path="/bookings/:id" element={<BookingDetailPage />} />
          <Route path="/bookings" element={<BookingsPage />} />
          <Route path="/ratings" element={<RatingsPage />} />
          <Route path="/subscription" element={<SubscriptionPage />} />
          <Route path="*" element={<section className="panel"><h1>Page not found</h1><NavLink to="/">Back to overview</NavLink></section>} />
        </Routes>
        <footer className="page-footer">RoomScanner Provider Portal · Local workspace</footer>
      </main>
    </div>
  )
}
