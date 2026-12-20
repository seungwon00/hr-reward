import { Bell, CalendarDays, FileSpreadsheet, Gift, MessageCircleQuestion, Star, Tablet, UserRound, Wallet } from 'lucide-react';
import { IndustryLanding, type IndustryContent } from '@/components/landing/industry-landing';
import { LANDING_ART } from '@/lib/landing';

// 학원 전용 랜딩 (/academy). 순서는 설계 ui-refresh 7.1: 태블릿 출석 → 학생 포인트·교환 → 반·시간표 → 강사 근무·급여 → 준비 중.
// 태블릿 출석·출석 포인트는 이미 있는 기능이라 본 기능으로, 준비 중에는 학부모 조회·학생 본인 계정만 둔다

const CONTENT: IndustryContent = {
  type: 'ACADEMY',
  eyebrow: '학원용 출석·포인트·강사 관리',
  title: <>출석하면 쌓이는 포인트,<br /><span className="bg-gradient-to-r from-violet-600 to-sky-500 bg-clip-text text-transparent">신나게 오는 학원</span></>,
  lead: '입구 태블릿 출석부터 학생 포인트·교환, 반·시간표, 강사 근무와 급여까지. 학원 운영을 한 곳에서 관리하세요.',
  hero: LANDING_ART.kiosk,
  keywords: ['태블릿 출석', '학생 포인트', '간식 쿠폰 교환', '반·시간표', '강사 근무표', '강사 급여'],
  pains: [
    { icon: MessageCircleQuestion, title: '"우리 아이 도착했나요?"', body: '아이가 학원에 잘 왔는지, 언제 나갔는지 묻는 연락에 수업 중에도 일일이 확인하게 돼요.' },
    { icon: Star, title: '아이들 동기 부여', body: '칭찬 스티커와 간식 보상, 누가 몇 번 왔는지 종이에 세다 보면 금방 흐지부지돼요.' },
    { icon: FileSpreadsheet, title: '강사 근무·급여 정리', body: '강사별 수업 시간을 메신저로 모으고, 월말마다 급여를 엑셀로 계산하고 있지 않나요?' },
  ],
  features: [
    {
      icon: Tablet,
      title: '태블릿 출석',
      body: '학생은 입구 태블릿에 출석 번호(PIN)만 누르면 등원·하원이 기록돼요. 학생 계정은 필요 없어요.',
      points: ['반 시간표로 지각·미등원 자동 판정', '원장님은 오늘 출석 화면에서 등원·아직 안 옴·미등원을 한눈에', '사유 결석 표시와 출석 기록 수정'],
      arts: [LANDING_ART.academyKiosk, LANDING_ART.academyToday],
    },
    {
      icon: Gift,
      title: '학생 포인트·교환',
      body: '"출석 3번마다 100점", "한 달 개근" 같은 규칙을 정해 두면 포인트가 저절로 쌓이고, 간식 쿠폰 같은 상품으로 바꿔요.',
      points: ['태블릿 결과 화면에 받은 포인트와 "간식까지 N번" 표시', '학생이 쿠폰 코드를 보여 주면 원장님·실장님이 사용 처리', '원장님이 직접 지급·차감, 교환을 취소하면 포인트 환불'],
      arts: [LANDING_ART.academyPoints],
    },
    {
      icon: CalendarDays,
      title: '반·시간표',
      body: '반을 만들고 요일·시간과 담당 강사를 정하면 출석 판정과 오늘 출석 화면에 그대로 쓰여요.',
      points: ['휴원일을 정하면 그날은 출석을 따지지 않음', '월 마감으로 학생별 출석 요약을 남기고 개근 포인트 적립', '강사는 자기 담당 반 학생만 조회'],
      arts: [LANDING_ART.academyTimetable],
    },
    {
      icon: Wallet,
      title: '강사 근무·급여',
      body: '강사 근무표와 출퇴근, 대타, 급여 계산까지. 월 마감하면 임금명세서가 만들어져요.',
      points: ['주 15시간 이상이면 주휴 대상으로 자동 표시', '못 나오는 날은 동료 강사에게 대타 요청', '강사별 시급·공제 방식(4대보험 / 3.3%), 임금명세서 PDF'],
      arts: [LANDING_ART.academyTeacher],
    },
  ],
  upcoming: [
    { icon: Bell, title: '학부모 조회·알림', body: '학부모가 자녀의 등원·하원 기록과 포인트를 확인하고 알림을 받는 기능이에요.' },
    { icon: UserRound, title: '학생 본인 계정', body: '학생이 자기 계정으로 출석과 포인트를 직접 확인하는 기능이에요.' },
  ],
  pricingNote: '학생 출석·포인트 기능도 베타 기간에는 모두 무료예요.',
  faqs: [
    { q: '학생도 가입해야 하나요?', a: '아니요. 학생은 원장님이 발급한 출석 번호(PIN)를 입구 태블릿에 눌러 등원·하원해요. 학생 계정은 필요 없어요.' },
    { q: '학생 정보를 등록하려면 무엇이 필요한가요?', a: '보호자 서면 동의가 필요해요. 학원 화면에서 동의서를 인쇄해 받은 뒤, 학생을 등록할 때 동의한 보호자 이름을 함께 기록해요.' },
    { q: '포인트로 바꾼 쿠폰은 어떻게 쓰나요?', a: '학생이 쿠폰 코드를 보여 주면 원장님·실장님이 쿠폰 사용 처리 화면에서 코드를 입력해요. 잘못 바꾼 쿠폰은 교환을 취소하면 포인트가 돌아가요.' },
    { q: '3.3% 프리랜서 강사도 관리할 수 있나요?', a: '네. 강사별로 공제 방식(4대보험 / 3.3% 사업소득)을 정할 수 있어요. 다만 실제로 근로자인지는 계약 내용과 일하는 방식으로 판단되니, 근로계약을 맺고 일하면 보통 근로소득(4대보험)이 맞아요.' },
    { q: '학원과 알바 매장을 함께 운영해도 되나요?', a: '네. 한 계정으로 여러 곳을 만들 수 있고, 만들 때 매장인지 학원인지 골라요. 종류는 만든 뒤에 바꿀 수 없어요.' },
    { q: '학부모 앱이 따로 있나요?', a: '학부모 조회는 준비 중이에요. 나오면 학부모도 같은 서비스에 가입하고, 원장님이 준 연결 코드로 자녀를 연결해요.' },
  ],
  finalTitle: <>아이들이 오고 싶은 학원,<br />오늘 시작해 보세요</>,
  finalBody: '학원을 만들고 학생을 등록하면 입구 태블릿으로 바로 출석을 받을 수 있어요.',
};

export default function AcademyLandingPage() {
  return <IndustryLanding content={CONTENT} />;
}
