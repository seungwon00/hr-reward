import type { ReactNode } from 'react';
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router';
import { isLoggedIn } from '@/api/auth';
import { loginPath } from '@/lib/nextPath';
import AttendancePage from '@/pages/AttendancePage';
import CouponPage from '@/pages/CouponPage';
import ForgotPasswordPage from '@/pages/ForgotPasswordPage';
import LandingPage from '@/pages/LandingPage';
import LoginPage from '@/pages/LoginPage';
import PrivacyPage from '@/pages/PrivacyPage';
import ResetPasswordPage from '@/pages/ResetPasswordPage';
import SignUpPage from '@/pages/SignUpPage';
import StoreCreatePage from '@/pages/StoreCreatePage';
import StoreJoinPage from '@/pages/StoreJoinPage';
import StoreManagePage from '@/pages/StoreManagePage';
import SchedulePage from '@/pages/SchedulePage';
import StoreSelectPage from '@/pages/StoreSelectPage';
import TermsPage from '@/pages/TermsPage';
import VerifyEmailPage from '@/pages/VerifyEmailPage';
import WorkPage from '@/pages/WorkPage';

// Refresh Token이 있으면 로그인 상태로 본다. Access Token은 새로고침 시 사라지지만 첫 API 401에서 재발급된다.
// 로그인이 안 돼 있으면 로그인 후 지금 주소로 돌아오게 ?next=를 붙인다
function RequireAuth({ children }: { children: ReactNode }) {
  const location = useLocation();
  if (isLoggedIn()) return children;
  return <Navigate to={loginPath(location.pathname + location.search + location.hash)} replace />;
}

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/signup" element={<SignUpPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/terms" element={<TermsPage />} />
        <Route path="/privacy" element={<PrivacyPage />} />
        <Route path="/verify-email" element={<RequireAuth><VerifyEmailPage /></RequireAuth>} />
        <Route path="/stores" element={<RequireAuth><StoreSelectPage /></RequireAuth>} />
        <Route path="/stores/new" element={<RequireAuth><StoreCreatePage /></RequireAuth>} />
        <Route path="/stores/join" element={<RequireAuth><StoreJoinPage /></RequireAuth>} />
        <Route path="/stores/:storeId/manage" element={<RequireAuth><StoreManagePage /></RequireAuth>} />
        <Route path="/stores/:storeId/work" element={<RequireAuth><WorkPage /></RequireAuth>} />
        <Route path="/stores/:storeId/schedules" element={<RequireAuth><SchedulePage /></RequireAuth>} />
        <Route path="/stores/:storeId/attendance" element={<RequireAuth><AttendancePage /></RequireAuth>} />
        <Route path="/stores/:storeId/coupons" element={<RequireAuth><CouponPage /></RequireAuth>} />
        {/* 이전 임시 홈 주소 */}
        <Route path="/home" element={<Navigate to="/stores" replace />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}
