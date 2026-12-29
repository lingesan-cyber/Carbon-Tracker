import React, { Suspense, lazy } from 'react';
import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom';
import { Loader2 } from 'lucide-react';
import { AuthProvider, useAuth } from './context/AuthContext';
import { NotificationProvider } from './context/NotificationContext';
import Layout from './components/layout/Layout';
import NetworkStatus from './components/NetworkStatus';
import ProtectedRoute from './components/layout/ProtectedRoute';
import AdminRoute from './components/layout/AdminRoute';
import AdminLayout from './components/layout/AdminLayout';
import OrganizationRoute from './components/layout/OrganizationRoute';
import OrganizationLayout from './components/layout/OrganizationLayout';
import PWAUpdatePrompt from './components/PWAUpdatePrompt';
import ErrorBoundary from './components/common/ErrorBoundary';

// Route-level code splitting keeps initial JS download small across all three portals
const LoginPage = lazy(() => import('./pages/LoginPage'));
const RegisterPage = lazy(() => import('./pages/RegisterPage'));
const ForgotPasswordPage = lazy(() => import('./pages/ForgotPasswordPage'));
const ForceChangePasswordPage = lazy(() => import('./pages/ForceChangePasswordPage'));
const OAuth2RedirectPage = lazy(() => import('./pages/OAuth2RedirectPage'));
const LandingPage = lazy(() => import('./pages/LandingPage'));
const NotFoundPage = lazy(() => import('./pages/NotFoundPage'));
const NotificationsPage = lazy(() => import('./pages/NotificationsPage'));

const DashboardPage = lazy(() => import('./pages/DashboardPage'));
const LeadershipBoardPage = lazy(() => import('./pages/LeadershipBoardPage'));
const LogActivityPage = lazy(() => import('./pages/LogActivityPage'));
const DailyRoutinePage = lazy(() => import('./pages/DailyRoutinePage'));
const ActivityTrackingPage = lazy(() => import('./pages/ActivityTrackingPage'));
const GoalsPage = lazy(() => import('./pages/GoalsPage'));
const BadgesPage = lazy(() => import('./pages/BadgesPage'));
const SupportPage = lazy(() => import('./pages/SupportPage'));
const ProfilePage = lazy(() => import('./pages/ProfilePage'));
const AiRecommendationsPage = lazy(() => import('./pages/AiRecommendationsPage'));

const AdminDashboardPage = lazy(() => import('./pages/admin/AdminDashboardPage'));
const AdminUsersPage = lazy(() => import('./pages/admin/AdminUsersPage'));
const AdminActivitiesPage = lazy(() => import('./pages/admin/AdminActivitiesPage'));
const AdminEmissionFactorsPage = lazy(() => import('./pages/admin/AdminEmissionFactorsPage'));
const AdminSupportCenterPage = lazy(() => import('./pages/admin/AdminSupportCenterPage'));
const AdminOrganizationsPage = lazy(() => import('./pages/admin/AdminOrganizationsPage'));
const AdminOrganizationDetailsPage = lazy(() => import('./pages/admin/AdminOrganizationDetailsPage'));
const AdminOrganizationVerificationPage = lazy(() => import('./pages/admin/AdminOrganizationVerificationPage'));
const AdminOrganizationVerificationDetailsPage = lazy(() => import('./pages/admin/AdminOrganizationVerificationDetailsPage'));
const AdminProfilePage = lazy(() => import('./pages/admin/AdminProfilePage'));

const OrgDashboardPage = lazy(() => import('./pages/org/OrgDashboardPage'));
const OrgEmployeesPage = lazy(() => import('./pages/org/OrgEmployeesPage'));
const OrgAnalyticsPage = lazy(() => import('./pages/org/OrgAnalyticsPage'));
const OrgProfilePage = lazy(() => import('./pages/org/OrgProfilePage'));
const OrgSettingsPage = lazy(() => import('./pages/org/OrgSettingsPage'));

const RouteLoader = () => (
  <div className="min-h-[60vh] flex items-center justify-center bg-slate-50">
    <Loader2 className="w-7 h-7 text-emerald-600 animate-spin" />
  </div>
);

// Redirect authenticated users away from Login/Register to Dashboard
const PublicOnlyRoute = ({ children }) => {
  const { isAuthenticated, user, loading } = useAuth();
  const location = useLocation();
  if (loading) return null;
  if (isAuthenticated) {
    const params = new URLSearchParams(location.search);
    const modeParam = params.get('mode');
    if (location.pathname === '/login' && (modeParam === 'individual' || modeParam === 'organization')) {
      return children;
    }
    if (user?.mustChangePassword) {
      return <Navigate to="/change-password" replace />;
    }
    const dest =
      user?.role === 'ADMIN'
        ? '/admin/dashboard'
        : user?.role === 'ORGANIZATION'
        ? '/org/dashboard'
        : '/dashboard';
    return <Navigate to={dest} replace />;
  }
  return children;
};

const MandatoryPasswordChangeRoute = ({ children }) => {
  const { isAuthenticated, user, loading } = useAuth();
  if (loading) return null;
  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }
  if (!user?.mustChangePassword) {
    const dest =
      user?.role === 'ADMIN'
        ? '/admin/dashboard'
        : user?.role === 'ORGANIZATION'
        ? '/org/dashboard'
        : '/dashboard';
    return <Navigate to={dest} replace />;
  }
  return children;
};

function App() {
  return (
    <ErrorBoundary>
      <BrowserRouter>
        <AuthProvider>
          <NotificationProvider>
            <NetworkStatus />
            <PWAUpdatePrompt />
            <Suspense fallback={<RouteLoader />}>
              <Routes>
                {/* Public Auth Routes */}
                <Route
                  path="/login"
                  element={
                    <PublicOnlyRoute>
                      <LoginPage />
                    </PublicOnlyRoute>
                  }
                />
                <Route
                  path="/register"
                  element={
                    <PublicOnlyRoute>
                      <RegisterPage />
                    </PublicOnlyRoute>
                  }
                />
                <Route
                  path="/forgot-password"
                  element={
                    <PublicOnlyRoute>
                      <ForgotPasswordPage />
                    </PublicOnlyRoute>
                  }
                />
                <Route path="/oauth2/redirect" element={<OAuth2RedirectPage />} />
                <Route
                  path="/change-password"
                  element={
                    <MandatoryPasswordChangeRoute>
                      <ForceChangePasswordPage />
                    </MandatoryPasswordChangeRoute>
                  }
                />

                {/* Public Landing Page */}
                <Route path="/" element={<LandingPage />} />

                {/* Protected Individual User Routes */}
                <Route
                  element={
                    <ProtectedRoute>
                      <Layout />
                    </ProtectedRoute>
                  }
                >
                  <Route path="/dashboard" element={<DashboardPage />} />
                  <Route path="/leaderboard" element={<LeadershipBoardPage />} />
                  <Route path="/log-activity" element={<LogActivityPage />} />
                  <Route path="/routines" element={<DailyRoutinePage />} />
                  <Route path="/activities" element={<ActivityTrackingPage />} />
                  <Route path="/recommendations" element={<AiRecommendationsPage />} />
                  <Route path="/goals" element={<GoalsPage />} />
                  <Route path="/badges" element={<BadgesPage />} />
                  <Route path="/notifications" element={<NotificationsPage roleScope="USER" />} />
                  <Route path="/support" element={<SupportPage />} />
                  <Route path="/profile" element={<ProfilePage />} />
                </Route>

                {/* Isolated Admin Routes */}
                <Route
                  element={
                    <AdminRoute>
                      <AdminLayout />
                    </AdminRoute>
                  }
                >
                  <Route path="/admin/dashboard" element={<AdminDashboardPage />} />
                  <Route path="/admin/users" element={<AdminUsersPage />} />
                  <Route path="/admin/organizations" element={<AdminOrganizationsPage />} />
                  <Route path="/admin/organizations/:organizationId" element={<AdminOrganizationDetailsPage />} />
                  <Route path="/admin/organization-verification" element={<AdminOrganizationVerificationPage />} />
                  <Route path="/admin/organization-verification/:organizationId" element={<AdminOrganizationVerificationDetailsPage />} />
                  <Route path="/admin/activities" element={<AdminActivitiesPage />} />
                  <Route path="/admin/emission-factors" element={<AdminEmissionFactorsPage />} />
                  <Route path="/admin/notifications" element={<NotificationsPage roleScope="ADMIN" />} />
                  <Route path="/admin/support" element={<AdminSupportCenterPage />} />
                  <Route path="/admin/profile" element={<AdminProfilePage />} />
                </Route>

                {/* Isolated Organization Routes */}
                <Route
                  element={
                    <OrganizationRoute>
                      <OrganizationLayout />
                    </OrganizationRoute>
                  }
                >
                  <Route path="/org/dashboard" element={<OrgDashboardPage />} />
                  <Route path="/org/employees" element={<OrgEmployeesPage />} />
                  <Route path="/org/analytics" element={<OrgAnalyticsPage />} />
                  <Route path="/org/notifications" element={<NotificationsPage roleScope="ORGANIZATION" />} />
                  <Route path="/org/profile" element={<OrgProfilePage />} />
                  <Route path="/org/settings" element={<OrgSettingsPage />} />
                </Route>

                {/* 404 Catch All */}
                <Route path="*" element={<NotFoundPage />} />
              </Routes>
            </Suspense>
          </NotificationProvider>
        </AuthProvider>
      </BrowserRouter>
    </ErrorBoundary>
  );
}

export default App;
