import { LegalDocument, type LegalSection } from '@/components/legal/legal-document';

// 개인정보 수집·이용 동의 초안. 버전은 서버 V10 마이그레이션의 PRIVACY 약관과 같다
const SECTIONS: LegalSection[] = [
  {
    title: '수집하는 항목',
    body: (
      <ul>
        <li>가입 시: 이름, 이메일, 휴대폰 번호, 비밀번호(암호화해 저장)</li>
        <li>서비스 이용 시: 소속 매장과 역할, 근무 일정, 출퇴근 기록, 쿠폰 지급·사용 기록</li>
        <li>요청 횟수 제한용: 접속 IP 주소의 해시값 (원래 주소는 저장하지 않으며 최대 1시간 보관)</li>
      </ul>
    ),
  },
  {
    title: '이용 목적',
    body: (
      <ul>
        <li>회원 식별, 로그인, 이메일 인증과 비밀번호 재설정</li>
        <li>매장의 근무 일정·출퇴근·근태 마감·보상 관리</li>
        <li>무작위 대입·대량 요청 같은 부정 이용 방지</li>
      </ul>
    ),
  },
  {
    title: '보유 기간',
    body: (
      <ul>
        <li>회원 정보: 탈퇴할 때까지. 단, 법령에서 보관을 요구하는 기록은 그 기간 동안 보관합니다.</li>
        <li>인증 코드·재설정 링크: 각각 10분·30분이 지나면 삭제</li>
        <li>요청 횟수 제한용 IP 해시: 최대 1시간</li>
      </ul>
    ),
  },
  {
    title: '처리 위탁',
    body: <p>인증 코드·비밀번호 재설정 메일 발송을 외부 메일 발송 업체에 맡길 수 있습니다. 업체는 정식 서비스 배포 때 확정해 이 문서에 알립니다.</p>,
  },
  {
    title: '이용자의 권리',
    body: (
      <ul>
        <li>언제든 자신의 개인정보를 조회·수정하거나 처리 정지·삭제(탈퇴)를 요청할 수 있습니다.</li>
        <li>필수 항목 수집에 동의하지 않을 수 있으나, 이 경우 회원 가입을 할 수 없습니다.</li>
      </ul>
    ),
  },
];

export default function PrivacyPage() {
  return <LegalDocument title="개인정보 수집·이용 동의" version="2026-12-01" effectiveDate="2026년 12월 1일" sections={SECTIONS} />;
}
