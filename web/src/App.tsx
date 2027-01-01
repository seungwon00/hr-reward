import { lazy, type ReactNode, Suspense } from 'react';
import { BrowserRouter, Navigate, Outlet, Route, Routes, useLocation } from 'react-router';
import { isLoggedIn } from '@/api/auth';
import { RequireStudentAccount } from '@/components/ui/require-student-account';
import { RequireVerifiedEmail } from '@/components/ui/require-verified-email';
import { ChunkErrorBoundary, RouteFallback } from '@/components/ui/route-fallback';
import { lazyPage } from '@/lib/lazyPage';
import { loginPath } from '@/lib/nextPath';

// 페이지는 라우트별 청크로 지연 로드한다 (첫 화면·키오스크가 다른 화면 코드를 받지 않게). 옛 청크 실패 처리는 lazyPage
const AcademyLandingPage = lazyPage(() => import('@/pages/AcademyLandingPage'));
const AcademyPointsPage = lazyPage(() => import('@/pages/AcademyPointsPage'));
const AttendancePage = lazyPage(() => import('@/pages/AttendancePage'));
const ClassesPage = lazyPage(() => import('@/pages/ClassesPage'));
const ConsentFormPage = lazyPage(() => import('@/pages/ConsentFormPage'));
const CouponPage = lazyPage(() => import('@/pages/CouponPage'));
const ForgotPasswordPage = lazyPage(() => import('@/pages/ForgotPasswordPage'));
const GuardianChildPage = lazyPage(() => import('@/pages/guardian/GuardianChildPage'));
const GuardianConsentPage = lazyPage(() => import('@/pages/guardian/GuardianConsentPage'));
const GuardianFeedPage = lazyPage(() => import('@/pages/guardian/GuardianFeedPage'));
const GuardianHomePage = lazyPage(() => import('@/pages/guardian/GuardianHomePage'));
const GuardianLinkPage = lazyPage(() => import('@/pages/guardian/GuardianLinkPage'));
const GuardianMePage = lazyPage(() => import('@/pages/guardian/GuardianMePage'));
const KioskPage = lazyPage(() => import('@/pages/KioskPage'));
const LandingPage = lazyPage(() => import('@/pages/LandingPage'));
const LoginPage = lazyPage(() => import('@/pages/LoginPage'));
const StudentHomePage = lazyPage(() => import('@/pages/student/StudentHomePage'));
const StudentSignUpPage = lazyPage(() => import('@/pages/StudentSignUpPage'));
const MyClassesPage = lazyPage(() => import('@/pages/MyClassesPage'));
const PayrollPage = lazyPage(() => import('@/pages/PayrollPage'));
const PayStatementPage = lazyPage(() => import('@/pages/PayStatementPage'));
const PrivacyPage = lazyPage(() => import('@/pages/PrivacyPage'));
const ResetPasswordPage = lazyPage(() => import('@/pages/ResetPasswordPage'));
const SignUpPage = lazyPage(() => import('@/pages/SignUpPage'));
const StoreCreatePage = lazyPage(() => import('@/pages/StoreCreatePage'));
const StoreJoinPage = lazyPage(() => import('@/pages/StoreJoinPage'));
const StoreLandingPage = lazyPage(() => import('@/pages/StoreLandingPage'));
const StoreManagePage = lazyPage(() => import('@/pages/StoreManagePage'));
const SchedulePage = lazyPage(() => import('@/pages/SchedulePage'));
const StoreSelectPage = lazyPage(() => import('@/pages/StoreSelectPage'));
const StudentsPage = lazyPage(() => import('@/pages/StudentsPage'));
const TermsPage = lazyPage(() => import('@/pages/TermsPage'));
const TodayPage = lazyPage(() => import('@/pages/TodayPage'));
const VerifyEmailPage = lazyPage(() => import('@/pages/VerifyEmailPage'));
const WorkPage = lazyPage(() => import('@/pages/WorkPage'));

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
    <ChunkErrorBoundary>
      <Suspense fallback={<RouteFallback />}>
        <Routes>
          {/* 랜딩: 첫 화면(고르기)과 업종별 소개. 예전 /?for=academy는 LandingPage가 /academy로 바꿔 준다 */}
          <Route path="/" element={<LandingPage />} />
          <Route path="/store" element={<StoreLandingPage />} />
          <Route path="/academy" element={<AcademyLandingPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/signup" element={<SignUpPage />} />
          {/* 만 14세 이상 학생이 학원에서 받은 코드로 학생 계정을 만든다 (로그인 전) */}
          <Route path="/student-signup" element={<StudentSignUpPage />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
          <Route path="/reset-password" element={<ResetPasswordPage />} />
          <Route path="/terms" element={<TermsPage />} />
          <Route path="/privacy" element={<PrivacyPage />} />
          {/* 학원 입구 태블릿: 로그인 없이 태블릿 연결 쿠키로 동작 */}
          <Route path="/kiosk" element={<KioskPage />} />
          {/* 이메일 인증 화면은 로그인만 확인한다 */}
          <Route path="/verify-email" element={<RequireAuth><VerifyEmailPage /></RequireAuth>} />
          {/* 학생 계정 화면: 학생 계정만 (이메일 인증 대상 아님) */}
          <Route path="/student" element={<RequireAuth><RequireStudentAccount><StudentHomePage /></RequireStudentAccount></RequireAuth>} />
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
            <Route path="/dev/illustrations" element={<DevIllustrationsPage />} />
          )}
          {/* 이전 임시 홈 주소 */}
          <Route path="/home" element={<Navigate to="/stores" replace />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </Suspense>
    </ChunkErrorBoundary>
  );
}
