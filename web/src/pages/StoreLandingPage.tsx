import { CalendarDays, Clock, FileSpreadsheet, Gift, MapPin, Smartphone, Wallet } from 'lucide-react';
import {
  StoreClockInDemo, StoreCouponsDemo, StorePayslipDemo, StoreRewardDemo, StoreScheduleDemo, StoreTodayDemo,
} from '@/components/landing/demos';
import { STORE_FAQS } from '@/lib/landingFaq';
import { IndustryLanding, type IndustryContent } from '@/components/landing/industry-landing';

// 알바 매장 전용 랜딩 (/store). 순서는 설계 ui-refresh 7.1: 근무표 → 출퇴근 → 주휴·급여 → 보상 쿠폰 → 직원 화면.
// 준비 중에는 실제로 아직 없는 기능만 둔다. 신뢰 요소(후기·별점·사용 매장 수)는 실제 데이터가 생기기 전까지 넣지 않는다

const CONTENT: IndustryContent = {
  type: 'STORE',
  eyebrow: '알바 매장용 근태·급여·보상 관리',
  title: { light: '일한 만큼,', strong: '제대로 보상받는 매장' },
  lead: '근무표부터 출퇴근, 주휴·급여, 보상 쿠폰까지. 알바 매장 운영에 필요한 근태와 보상을 한 곳에서 관리하세요.',
  hero: <StoreTodayDemo eager />,
  pains: [
    { title: '잦은 알바 이탈', body: '성실하게 일한 직원과 그렇지 않은 직원이 똑같이 대우받으면, 성실한 직원부터 떠나요.' },
    { title: '엑셀로 하는 근태 관리', body: '출퇴근 시간을 메신저와 엑셀로 모으고, 월말마다 지각·결근을 손으로 세고 있지 않나요?' },
    { title: '헷갈리는 주휴·휴게 계산', body: '이번 주 주휴 대상인지, 휴게시간은 몇 분 줘야 하는지 매번 찾아보게 돼요.' },
  ],
  features: [
    {
      icon: CalendarDays,
      title: '근무표',
      body: '주 단위로 근무를 짜고, 지난주 근무표를 그대로 복사해 쓸 수 있어요.',
      points: ['주 15시간 이상이면 주휴 대상으로 자동 표시', '근무 길이에 맞는 법정 휴게시간 안내', '분할 근무·야간 근무, 직원끼리 근무 교대 요청'],
      demo: <StoreScheduleDemo />,
    },
    {
      icon: Clock,
      title: '출퇴근',
      body: '직원은 자기 휴대폰에서 버튼 한 번으로 출근·퇴근하고, 사장님은 오늘 누가 일하는지 한눈에 봐요.',
      points: ['매장에서 정한 허용 시간으로 지각·조퇴 자동 판정', '잘못 찍은 출퇴근은 직원이 수정 요청, 사장님·매니저가 승인', '한 달 기록을 확인하고 마감하면 그 달 근태가 확정'],
      demo: <StoreClockInDemo />,
    },
    {
      icon: Wallet,
      title: '주휴·급여',
      body: '근태 기록으로 직원별 급여를 계산하고, 월 마감하면 임금명세서가 만들어져요.',
      points: ['직원별 시급·공제 방식(4대보험 / 3.3%) 설정', '주휴·야간·연장 가산 자동 계산', '직원은 자기 임금명세서를 바로 보고 PDF로 저장'],
      demo: <StorePayslipDemo />,
    },
    {
      icon: Gift,
      title: '보상 쿠폰',
      body: '개근·누적 근무 같은 보상 규칙을 정해 두면, 마감할 때 대상자가 자동으로 계산돼요.',
      points: ['사장님이 확인하고 승인해야 지급', '"음료 1잔 무료"처럼 매장 혜택을 쿠폰으로', '직원이 쿠폰 코드를 보여 주면 매장에서 사용 처리'],
      demo: <StoreRewardDemo />,
    },
  ],
  steps: [
    { title: '근무', body: '직원은 근무표대로 출근·퇴근 버튼만 눌러요.' },
    { title: '월 마감', body: '사장님이 한 달 기록을 확인하고 마감해요.' },
    { title: '보상 자동 계산', body: '정해 둔 규칙으로 보상 대상이 계산돼요.' },
    { title: '쿠폰 지급', body: '승인하면 직원 쿠폰함에 바로 들어가요.' },
  ],
  member: {
    eyebrow: '직원에게는',
    title: '내 근무와 보상이 눈에 보여요',
    feature: {
      icon: Smartphone,
      title: '휴대폰 하나로',
      body: '직원은 따로 앱을 깔지 않고 휴대폰 브라우저로 출퇴근하고, 이번 주 근무와 쿠폰, 명세서를 확인해요.',
      points: ['오늘 일정과 출근 버튼이 첫 화면에', '이번 주 근무 시간과 주휴 대상 여부', '한 계정으로 여러 매장에서 일해도 매장별로 따로'],
      demo: <StoreCouponsDemo />,
    },
  },
  upcoming: [
    { icon: MapPin, title: '위치 출근 인증', body: '매장 근처에서 출근 버튼을 눌렀는지 위치로 확인하는 기능이에요.' },
    { icon: FileSpreadsheet, title: '근태 엑셀 내보내기', body: '한 달 근태 기록을 엑셀 파일로 내려받는 기능이에요.' },
  ],
  faqs: STORE_FAQS,
  finalTitle: <>성실한 사람이 오래 머무는 매장,<br />오늘 시작해 보세요</>,
  finalBody: '매장을 만들고 초대 코드로 함께 일할 사람을 초대하면 바로 쓸 수 있어요.',
};

export default function StoreLandingPage() {
  return <IndustryLanding content={CONTENT} />;
}
