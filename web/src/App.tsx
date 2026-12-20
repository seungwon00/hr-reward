import { lazy, type ReactNode, Suspense } from 'react';
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router';
import { isLoggedIn } from '@/api/auth';
import { loginPath } from '@/lib/nextPath';
import AcademyLandingPage from '@/pages/AcademyLandingPage';
import AcademyPointsPage from '@/pages/AcademyPointsPage';
import AcademyTodayPage from '@/pages/AcademyTodayPage';
import AttendancePage from '@/pages/AttendancePage';
import ClassesPage from '@/pages/ClassesPage';
import ConsentFormPage from '@/pages/ConsentFormPage';
import CouponPage from '@/pages/CouponPage';
import ForgotPasswordPage from '@/pages/ForgotPasswordPage';
import KioskPage from '@/pages/KioskPage';
import LandingPage from '@/pages/LandingPage';
import LoginPage from '@/pages/LoginPage';
import MyClassesPage from '@/pages/MyClassesPage';
import PayrollPage from '@/pages/PayrollPage';
import PayStatementPage from '@/pages/PayStatementPage';
import PrivacyPage from '@/pages/PrivacyPage';
import ResetPasswordPage from '@/pages/ResetPasswordPage';
import SignUpPage from '@/pages/SignUpPage';
import StoreCreatePage from '@/pages/StoreCreatePage';
import StoreJoinPage from '@/pages/StoreJoinPage';
import StoreLandingPage from '@/pages/StoreLandingPage';
import StoreManagePage from '@/pages/StoreManagePage';
import SchedulePage from '@/pages/SchedulePage';
import StoreSelectPage from '@/pages/StoreSelectPage';
import StudentsPage from '@/pages/StudentsPage';
import TermsPage from '@/pages/TermsPage';
import VerifyEmailPage from '@/pages/VerifyEmailPage';
import WorkPage from '@/pages/WorkPage';

// 개발 모드 전용 일러스트 미리보기. 운영 빌드에서는 import.meta.env.DEV가 false라 이 화면과 경로가 빠진다
const DevIllustrationsPage = import.meta.env.DEV ? lazy(() => import('@/pages/dev/IllustrationsPage')) : null;

// 시작할 때(main.tsx) 쿠키로 재발급해 Access Token이 메모리에 있으면 로그인 상태로 본다.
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
        {/* 랜딩: 첫 화면(고르기)과 업종별 소개. 예전 /?for=academy는 LandingPage가 /academy로 바꿔 준다 */}
        <Route path="/" element={<LandingPage />} />
        <Route path="/store" element={<StoreLandingPage />} />
        <Route path="/academy" element={<AcademyLandingPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/signup" element={<SignUpPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/terms" element={<TermsPage />} />
        <Route path="/privacy" element={<PrivacyPage />} />
        {/* 학원 입구 태블릿: 로그인 없이 태블릿 연결 쿠키로 동작 */}
        <Route path="/kiosk" element={<KioskPage />} />
        <Route path="/verify-email" element={<RequireAuth><VerifyEmailPage /></RequireAuth>} />
        <Route path="/stores" element={<RequireAuth><StoreSelectPage /></RequireAuth>} />
        <Route path="/stores/new" element={<RequireAuth><StoreCreatePage /></RequireAuth>} />
        <Route path="/stores/join" element={<RequireAuth><StoreJoinPage /></RequireAuth>} />
        <Route path="/stores/:storeId/manage" element={<RequireAuth><StoreManagePage /></RequireAuth>} />
        <Route path="/stores/:storeId/work" element={<RequireAuth><WorkPage /></RequireAuth>} />
        <Route path="/stores/:storeId/schedules" element={<RequireAuth><SchedulePage /></RequireAuth>} />
        <Route path="/stores/:storeId/attendance" element={<RequireAuth><AttendancePage /></RequireAuth>} />
        <Route path="/stores/:storeId/coupons" element={<RequireAuth><CouponPage /></RequireAuth>} />
        <Route path="/stores/:storeId/payroll" element={<RequireAuth><PayrollPage /></RequireAuth>} />
        <Route path="/stores/:storeId/payroll/statements/:statementId" element={<RequireAuth><PayStatementPage /></RequireAuth>} />
        {/* 학원 전용 */}
        <Route path="/stores/:storeId/today" element={<RequireAuth><AcademyTodayPage /></RequireAuth>} />
        <Route path="/stores/:storeId/students" element={<RequireAuth><StudentsPage /></RequireAuth>} />
        <Route path="/stores/:storeId/consent-form" element={<RequireAuth><ConsentFormPage /></RequireAuth>} />
        <Route path="/stores/:storeId/classes" element={<RequireAuth><ClassesPage /></RequireAuth>} />
        <Route path="/stores/:storeId/points" element={<RequireAuth><AcademyPointsPage /></RequireAuth>} />
        <Route path="/stores/:storeId/my-classes" element={<RequireAuth><MyClassesPage /></RequireAuth>} />
        {DevIllustrationsPage && (
          <Route path="/dev/illustrations" element={<Suspense fallback={null}><DevIllustrationsPage /></Suspense>} />
        )}
        {/* 이전 임시 홈 주소 */}
        <Route path="/home" element={<Navigate to="/stores" replace />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  );
}
