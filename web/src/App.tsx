import { lazy, type ReactNode, Suspense } from 'react';
import { BrowserRouter, Navigate, Outlet, Route, Routes, useLocation } from 'react-router';
import { isLoggedIn } from '@/api/auth';
import { RequireVerifiedEmail } from '@/components/ui/require-verified-email';
import { loginPath } from '@/lib/nextPath';
import AcademyLandingPage from '@/pages/AcademyLandingPage';
import AcademyPointsPage from '@/pages/AcademyPointsPage';
import AttendancePage from '@/pages/AttendancePage';
import ClassesPage from '@/pages/ClassesPage';
import ConsentFormPage from '@/pages/ConsentFormPage';
import CouponPage from '@/pages/CouponPage';
import ForgotPasswordPage from '@/pages/ForgotPasswordPage';
import GuardianChildPage from '@/pages/guardian/GuardianChildPage';
import GuardianConsentPage from '@/pages/guardian/GuardianConsentPage';
import GuardianFeedPage from '@/pages/guardian/GuardianFeedPage';
import GuardianHomePage from '@/pages/guardian/GuardianHomePage';
import GuardianLinkPage from '@/pages/guardian/GuardianLinkPage';
import GuardianMePage from '@/pages/guardian/GuardianMePage';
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
import TodayPage from '@/pages/TodayPage';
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
      <AppRoutes />
    </BrowserRouter>
  );
}

// 경로 정의 (테스트는 MemoryRouter 안에서 이것만 그린다)
export function AppRoutes() {
  return (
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
        {/* 이메일 인증 화면은 로그인만 확인한다 */}
        <Route path="/verify-email" element={<RequireAuth><VerifyEmailPage /></RequireAuth>} />
        {/* 서비스 화면: 로그인하고 이메일 인증까지 마쳐야 들어간다 (가입 → 인증 → 이용) */}
        <Route element={<RequireAuth><RequireVerifiedEmail><Outlet /></RequireVerifiedEmail></RequireAuth>}>
          <Route path="/stores" element={<StoreSelectPage />} />
          <Route path="/stores/new" element={<StoreCreatePage />} />
          <Route path="/stores/join" element={<StoreJoinPage />} />
          <Route path="/stores/:storeId/manage" element={<StoreManagePage />} />
          <Route path="/stores/:storeId/work" element={<WorkPage />} />
          <Route path="/stores/:storeId/schedules" element={<SchedulePage />} />
          <Route path="/stores/:storeId/attendance" element={<AttendancePage />} />
          <Route path="/stores/:storeId/coupons" element={<CouponPage />} />
          <Route path="/stores/:storeId/payroll" element={<PayrollPage />} />
          <Route path="/stores/:storeId/payroll/statements/:statementId" element={<PayStatementPage />} />
          {/* 오늘: 매장은 오늘 요약, 학원은 오늘 출석 */}
          <Route path="/stores/:storeId/today" element={<TodayPage />} />
          {/* 학원 전용 */}
          <Route path="/stores/:storeId/students" element={<StudentsPage />} />
          <Route path="/stores/:storeId/consent-form" element={<ConsentFormPage />} />
          <Route path="/stores/:storeId/classes" element={<ClassesPage />} />
          <Route path="/stores/:storeId/points" element={<AcademyPointsPage />} />
          <Route path="/stores/:storeId/my-classes" element={<MyClassesPage />} />
          {/* 보호자(학부모): 매장 메뉴와 섞지 않는 별도 화면 */}
          <Route path="/guardian" element={<GuardianHomePage />} />
          <Route path="/guardian/link" element={<GuardianLinkPage />} />
          <Route path="/guardian/feed" element={<GuardianFeedPage />} />
          <Route path="/guardian/me" element={<GuardianMePage />} />
          <Route path="/guardian/children/:studentId" element={<GuardianChildPage />} />
          <Route path="/guardian/children/:studentId/consent" element={<GuardianConsentPage />} />
        </Route>
        {DevIllustrationsPage && (
          <Route path="/dev/illustrations" element={<Suspense fallback={null}><DevIllustrationsPage /></Suspense>} />
        )}
        {/* 이전 임시 홈 주소 */}
        <Route path="/home" element={<Navigate to="/stores" replace />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
  );
}
