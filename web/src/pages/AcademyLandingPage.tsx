import { Bell, CalendarDays, Gift, Smartphone, Tablet, UserRound, Wallet } from 'lucide-react';
import {
  AcademyKioskDemo, AcademyPointsDemo, AcademyStaffPayDemo, AcademyTeacherDemo, AcademyTimetableDemo, AcademyTodayDemo,
} from '@/components/landing/demos';
import { ACADEMY_FAQS } from '@/lib/landingFaq';
import { IndustryLanding, type IndustryContent } from '@/components/landing/industry-landing';

// 학원 전용 랜딩 (/academy). 순서는 설계 ui-refresh 7.1: 태블릿 출석 → 학생 포인트·교환 → 수업·시간표 → 강사 근무·급여 → 준비 중.
// 태블릿 출석·출석 포인트는 이미 있는 기능이라 본 기능으로, 준비 중에는 학부모 조회·학생 본인 계정만 둔다

const CONTENT: IndustryContent = {
  type: 'ACADEMY',
  eyebrow: '학원용 출석·포인트·강사 관리',
  title: { light: '출석하면 쌓이는 포인트,', strong: '신나게 오는 학원' },
  lead: '입구 태블릿 출석부터 학생 포인트·교환, 수업·시간표, 강사 근무와 급여까지. 학원 운영을 한 곳에서 관리하세요.',
  hero: <AcademyKioskDemo eager />,
  pains: [
    { title: '"우리 아이 도착했나요?"', body: '아이가 학원에 잘 왔는지, 언제 나갔는지 묻는 연락에 수업 중에도 일일이 확인하게 돼요.' },
    { title: '아이들 동기 부여', body: '칭찬 스티커와 간식 보상, 누가 몇 번 왔는지 종이에 세다 보면 금방 흐지부지돼요.' },
    { title: '강사 근무·급여 정리', body: '강사별 수업 시간을 메신저로 모으고, 월말마다 급여를 엑셀로 계산하고 있지 않나요?' },
  ],
  features: [
    {
      icon: Tablet,
      title: '태블릿 출석',
      body: '학생은 입구 태블릿에 출석 번호(PIN)만 누르면 등원·하원이 기록돼요. 학생 계정은 필요 없어요.',
      points: ['수업 시간표로 지각·미등원 자동 판정', '원장님은 오늘 출석 화면에서 등원·아직 안 옴·미등원을 한눈에', '사유 결석 표시와 출석 기록 수정'],
      demo: <AcademyTodayDemo />,
    },
    {
      icon: Gift,
      title: '학생 포인트·교환',
      body: '"출석 3번마다 10점", "한 달 개근" 같은 규칙을 정해 두면 포인트가 저절로 쌓이고, 간식 쿠폰 같은 상품으로 바꿔요.',
      points: ['태블릿 결과 화면에 받은 포인트와 "간식까지 N번" 표시', '학생이 쿠폰 코드를 보여 주면 원장님·실장님이 사용 처리', '원장님이 직접 지급·차감, 교환을 취소하면 포인트 환불'],
      demo: <AcademyPointsDemo />,
    },
    {
      icon: CalendarDays,
      title: '수업·시간표',
      body: '수업을 만들고 요일·시간과 담당 강사를 정하면 출석 판정과 오늘 출석 화면에 그대로 쓰여요.',
      points: ['휴원일을 정하면 그날은 출석을 따지지 않음', '월 마감으로 학생별 출석 요약을 남기고 개근 포인트 적립', '강사는 자기 담당 수업 학생만 조회'],
      demo: <AcademyTimetableDemo />,
    },
    {
      icon: Wallet,
      title: '강사 근무·급여',
      body: '강사 근무표와 출퇴근, 대타, 급여 계산까지. 월 마감하면 임금명세서가 만들어져요.',
      points: ['주 15시간 이상이면 주휴 대상으로 자동 표시', '못 나오는 날은 동료 강사에게 대타 요청', '강사별 시급·공제 방식(4대보험 / 3.3%), 임금명세서 PDF'],
      demo: <AcademyStaffPayDemo />,
    },
  ],
  steps: [
    { title: '강사 근무', body: '강사는 근무표대로 출근·퇴근 버튼만 눌러요.' },
    { title: '월 마감', body: '원장님이 한 달 기록을 확인하고 마감해요.' },
    { title: '급여 확정', body: '시급을 정한 강사의 급여가 확정돼요.' },
    { title: '임금명세서', body: '강사는 자기 명세서를 바로 확인하고 저장해요.' },
  ],
  member: {
    eyebrow: '강사에게는',
    title: '내 근무와 급여가 눈에 보여요',
    feature: {
      icon: Smartphone,
      title: '휴대폰 하나로',
      body: '강사는 휴대폰으로 출퇴근하고, 이번 달 근무와 예상 급여, 대타 요청을 바로 확인해요.',
      points: ['오늘 수업 일정과 출근 버튼이 첫 화면에', '이번 달 예상 급여와 계산 근거', '담당 수업 학생과 자기 임금명세서'],
      demo: <AcademyTeacherDemo />,
    },
  },
  upcoming: [
    { icon: Bell, title: '학부모 조회·알림', body: '학부모가 자녀의 등원·하원 기록과 포인트를 확인하고 알림을 받는 기능이에요.' },
    { icon: UserRound, title: '학생 본인 계정', body: '학생이 자기 계정으로 출석과 포인트를 직접 확인하는 기능이에요.' },
  ],
  pricingNote: '학생 출석·포인트 기능도 베타 기간에는 모두 무료예요.',
  faqs: ACADEMY_FAQS,
  finalTitle: <>아이들이 오고 싶은 학원,<br />오늘 시작해 보세요</>,
  finalBody: '학원을 만들고 학생을 등록하면 입구 태블릿으로 바로 출석을 받을 수 있어요.',
};

export default function AcademyLandingPage() {
  return <IndustryLanding content={CONTENT} />;
}
