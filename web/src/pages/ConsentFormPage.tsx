import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { Printer } from 'lucide-react';
import { getConsentForm, type ConsentFormInfo } from '@/api/academy';
import type { ErrorView } from '@/api/errorMessage';
import { AcademyShell } from '@/components/academy/academy-shell';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { LoadingBlock } from '@/components/ui/skeleton';
import { retentionLabel } from '@/lib/academy';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

// 인쇄용 보호자 동의서 (원장·실장). 서면 동의를 받은 뒤 학생 등록 화면에서 "받았습니다"를 체크한다.
// 문안을 바꾸면 서버 ConsentForm.CURRENT_VERSION도 함께 올린다
export default function ConsentFormPage() {
  const storeId = Number(useParams().storeId);
  return (
    <AcademyShell storeId={storeId} current="students" title="보호자 동의서" require="manager"
      header={{
        description: '인쇄해서 보호자에게 서면 동의를 받은 뒤, 학생 등록에서 "받았습니다"를 체크하세요.',
        action: () => (
          <button type="button" className={`${buttonStyles.primary} flex items-center gap-2`} onClick={() => window.print()}>
            <Printer className="h-4 w-4" aria-hidden="true" /> 인쇄
          </button>
        ),
      }}>
      {() => <ConsentFormContent storeId={storeId} />}
    </AcademyShell>
  );
}

function ConsentFormContent({ storeId }: { storeId: number }) {
  const handleError = useApiErrorHandler();
  const [form, setForm] = useState<ConsentFormInfo | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  useEffect(() => {
    let ignore = false;
    getConsentForm(storeId)
      .then((result) => !ignore && setForm(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  if (!form) return error ? <FormError message={error.message} details={error.details} /> : <LoadingBlock lines={6} />;
  return (
    <>
      <div className="print:hidden">
        <Link to={`/stores/${storeId}/students`} className="text-sm text-violet-500 hover:underline">학생 화면으로</Link>
      </div>
      <ConsentFormDocument form={form} />
    </>
  );
}

/**
 * 동의서 문안. signature: 'always' = 원장 인쇄용(화면에도 서명란), 'print' = 보호자 앱(서명란·체크 줄은 인쇄할 때만).
 * 보호자 앱에서는 화면의 동의 버튼으로 동의하므로, 서명 빈칸이 화면에 보이면 무엇을 써야 하는지 헷갈린다
 */
export function ConsentFormDocument({ form, signature = 'always' }: { form: ConsentFormInfo; signature?: 'always' | 'print' }) {
  const printOnly = signature === 'print' ? 'hidden print:block' : '';
  const retention = retentionLabel(form.retentionDaysAfterLeave);
  return (
    <article data-testid="consent-form" className="flex flex-col gap-5 rounded-3xl border border-border p-8 text-sm leading-relaxed print:border-0 print:p-0">
      <header className="flex flex-col gap-1 text-center">
        <h2 className="text-xl font-semibold">학생 개인정보 수집·이용 동의서 (보호자용)</h2>
        <p className="text-muted-foreground print:text-foreground">{form.academyName}</p>
      </header>
      <p>
        {form.academyName}(이하 &lsquo;학원&rsquo;)은 학생의 출석 확인과 출석 보상 운영을 위해 아래와 같이 학생의 개인정보를
        수집·이용합니다. 만 14세 미만 아동의 개인정보는 법정대리인의 동의를 받아 처리합니다(개인정보 보호법 제22조의2).
      </p>
      <table className="w-full border-collapse">
        <tbody>
          {[
            ['수집·이용 목적', '학원 출석(등원·하원) 확인, 지각·결석 관리, 출석 보상(포인트·쿠폰) 운영, 보호자 출석 조회, '
              + '나이 확인 및 보호자 동의 필요 여부 확인'],
            ['수집 항목', '학생 이름, 학년, 소속 반, 등원·하원 기록, 출석 보상 내역, 생년월일(선택). 연락처·사진은 받지 않습니다'],
            ['보유·이용 기간', `수강 기간 동안, 그리고 퇴원 후 ${retention}. 기간이 지나면 지체 없이 파기합니다`],
            ['동의 철회', '언제든 철회를 요청할 수 있습니다. 요청하면 즉시 출석 PIN 사용과 정보 처리를 멈추고, '
              + `학원에 서면으로 철회하면 다음 날, 보호자 앱으로 철회하면 ${form.graceDays}일이 지난 뒤 파기합니다`],
            ['처리 위탁', '출석·보상 기록의 보관과 처리를 HR Reward 서비스에 맡깁니다'],
            ['동의 거부 권리', '동의하지 않을 수 있습니다. 동의하지 않으면 태블릿 출석과 출석 보상을 이용할 수 없고, 수업 수강에는 영향이 없습니다'],
          ].map(([label, text]) => (
            <tr key={label}>
              <th className="w-32 border border-border bg-foreground/5 px-3 py-2 text-left align-top font-medium print:bg-transparent">{label}</th>
              <td className="border border-border px-3 py-2">{text}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <div data-testid="consent-signature" className={`flex flex-col gap-5 ${printOnly}`}>
      <p className="font-medium">위 내용을 확인했고, 학생의 개인정보 수집·이용에 동의합니다. &nbsp; □ 동의함 &nbsp; □ 동의하지 않음</p>
      <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-3">
        <dt>학생 이름</dt><dd className="border-b border-border">&nbsp;</dd>
        <dt>학생 생년월일 (선택)</dt><dd className="border-b border-border">&nbsp;</dd>
        <dt>보호자(법정대리인) 이름</dt><dd className="border-b border-border">&nbsp;</dd>
        <dt>학생과의 관계</dt><dd className="border-b border-border">&nbsp;</dd>
        <dt>날짜 · 서명</dt><dd className="border-b border-border">&nbsp;</dd>
      </dl>
      </div>
      <p className="text-right text-xs text-muted-foreground print:text-foreground" data-testid="consent-version">
        동의서 문안 {form.consentVersion}
      </p>
    </article>
  );
}
