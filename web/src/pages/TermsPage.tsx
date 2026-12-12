import { LegalDocument, type LegalSection } from '@/components/legal/legal-document';

// 서비스 이용약관 초안. 버전은 서버 V10 마이그레이션의 SERVICE 약관과 같다
const SECTIONS: LegalSection[] = [
  {
    title: '목적',
    body: <p>이 약관은 HR Reward(이하 "서비스")를 이용하는 회원과 서비스 운영자 사이의 권리·의무와 이용 조건을 정합니다.</p>,
  },
  {
    title: '서비스의 내용',
    body: (
      <ul>
        <li>매장 관리자(사장님·매니저)를 위한 직원 초대, 근무 일정, 출퇴근 기록, 근태 마감 기능</li>
        <li>근태 기록에 따른 직원 보상 규칙과 쿠폰 지급·사용 기능</li>
        <li>운영자는 서비스 개선을 위해 기능을 추가·변경할 수 있으며, 중요한 변경은 미리 알립니다.</li>
      </ul>
    ),
  },
  {
    title: '회원 가입과 계정',
    body: (
      <ul>
        <li>회원은 본인의 정확한 이름·이메일·휴대폰 번호로 가입해야 합니다.</li>
        <li>계정은 1인 1개이며, 매장별 역할은 매장 관리자가 부여합니다.</li>
        <li>매장을 만들려면 이메일 인증이 필요합니다.</li>
      </ul>
    ),
  },
  {
    title: '회원의 의무',
    body: (
      <ul>
        <li>비밀번호를 안전하게 관리하고 다른 사람에게 계정을 넘기지 않습니다.</li>
        <li>다른 사람의 출퇴근을 대신 기록하거나 근태 기록을 사실과 다르게 입력하지 않습니다.</li>
        <li>서비스를 법령이나 이 약관에 어긋나게 이용하지 않습니다.</li>
      </ul>
    ),
  },
  {
    title: '책임의 제한',
    body: (
      <ul>
        <li>서비스는 근태·보상 관리를 돕는 도구이며, 임금 계산·근로계약 등 법적 판단의 책임은 매장에 있습니다.</li>
        <li>천재지변, 회원의 귀책 사유, 운영자가 통제할 수 없는 장애로 생긴 손해에는 책임을 지지 않습니다.</li>
      </ul>
    ),
  },
  {
    title: '약관의 변경',
    body: <p>약관을 바꾸면 시행일 전에 서비스 화면으로 알리고, 변경된 약관에 다시 동의를 받습니다.</p>,
  },
];

export default function TermsPage() {
  return <LegalDocument title="서비스 이용약관" version="2026-12-01" effectiveDate="2026년 12월 1일" sections={SECTIONS} />;
}
