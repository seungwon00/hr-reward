import { useCallback, useEffect, useState } from 'react';
import { Pencil, Plus } from 'lucide-react';
import {
  createCouponTemplate, getCouponTemplates, setCouponTemplateActive, updateCouponTemplate, type CouponTemplate,
} from '@/api/coupon';
import type { ErrorView } from '@/api/errorMessage';
import { CouponIcon } from '@/components/coupon/coupon-icon';
import { CouponPolicyNotice, INPUT } from '@/components/coupon/coupon-shared';
import { IconPicker } from '@/components/coupon/icon-picker';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/ui/empty-state';
import { EmptyCouponBox } from '@/components/illustrations/empty-coupon-box';
import { NumberFieldError, NumberInput } from '@/components/ui/number-input';
import { iconKeyChange } from '@/lib/couponIcons';
import { useNumberField } from '@/lib/numberField';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useConfirm } from '@/lib/useConfirm';
import { useOrgTerms } from '@/lib/useOrgTerms';

const DEFAULT_VALID_DAYS = 30;

// 쿠폰 종류 목록·만들기·수정·중지 (MANAGER 이상). 고치거나 중지해도 이미 지급된 쿠폰은 그대로다
export function TemplatePanel({ storeId }: { storeId: number }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [confirm, confirmDialog] = useConfirm();
  const [templates, setTemplates] = useState<CouponTemplate[] | null>(null);
  const [editing, setEditing] = useState<CouponTemplate | 'new' | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  const load = useCallback(async () => setTemplates(await getCouponTemplates(storeId, true)), [storeId]);

  useEffect(() => {
    let ignore = false;
    getCouponTemplates(storeId, true)
      .then((result) => !ignore && setTemplates(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  const toggle = async (t: CouponTemplate) => {
    if (t.active && !(await confirm({
      title: `"${t.name}" 지급을 중지할까요?`,
      description: '이미 지급된 쿠폰은 그대로 쓸 수 있어요.',
      confirmLabel: '지급 중지',
      danger: true,
    }))) return;
    setError(null);
    try {
      await setCouponTemplateActive(storeId, t.templateId, !t.active);
      await load();
    } catch (e) {
      setError(handleError(e));
    }
  };

  const action = (
    <button type="button" className={`${buttonStyles.primarySmall} flex items-center gap-1.5`} onClick={() => setEditing('new')}>
      <Plus className="h-4 w-4" /> 쿠폰 종류 만들기
    </button>
  );

  return (
    <Section title="쿠폰 종류" action={action}>
    {confirmDialog}
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />
        {editing && (
          <TemplateForm storeId={storeId} template={editing === 'new' ? null : editing}
            onClose={() => setEditing(null)}
            onSaved={async () => { setEditing(null); await load(); }} />
        )}
        {templates === null && !error && <LoadingBlock lines={2} />}
        {templates?.length === 0 && !editing && (
          <EmptyState illustration={EmptyCouponBox} title="아직 쿠폰 종류가 없어요"
            description={`"음료 1잔 무료" 같은 ${terms.org} 혜택을 만들면 ${terms.member}에게 지급할 수 있어요.`}
            action={<button type="button" className={buttonStyles.primarySmall} onClick={() => setEditing('new')}>쿠폰 종류 만들기</button>} />
        )}
        {templates && templates.length > 0 && (
          <ul className="grid gap-3 sm:grid-cols-2">
            {templates.map((t) => (
              <li key={t.templateId} data-testid="coupon-template"
                className={`flex flex-col gap-2 rounded-2xl border border-border p-4 ${t.active ? '' : 'opacity-60'}`}>
                <div className="flex items-start justify-between gap-2">
                  <p className="flex items-center gap-2 font-semibold"><CouponIcon iconKey={t.iconKey} /> {t.name}</p>
                  {!t.active && <span className="shrink-0 rounded-full bg-foreground/5 px-2 py-0.5 text-xs text-muted-foreground">중지됨</span>}
                </div>
                {t.description && <p className="text-sm text-muted-foreground">{t.description}</p>}
                <p className="text-sm">발급일 포함 <span className="font-medium tabular-nums">{t.validDays}일</span> 동안 사용</p>
                <div className="mt-1 flex gap-2">
                  <button type="button" className={`${buttonStyles.secondary} flex items-center gap-1`} onClick={() => setEditing(t)}>
                    <Pencil className="h-3.5 w-3.5" /> 수정
                  </button>
                  <button type="button" className={t.active ? buttonStyles.danger : buttonStyles.secondary} onClick={() => void toggle(t)}>
                    {t.active ? '지급 중지' : '다시 사용'}
                  </button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>
    </Section>
  );
}

function TemplateForm({ storeId, template, onClose, onSaved }: {
  storeId: number;
  template: CouponTemplate | null;
  onClose: () => void;
  onSaved: () => Promise<void>;
}) {
  const handleError = useApiErrorHandler();
  const [name, setName] = useState(template?.name ?? '');
  const [description, setDescription] = useState(template?.description ?? '');
  const validDays = useNumberField(template?.validDays ?? DEFAULT_VALID_DAYS, { min: 1, max: 365, unit: '일' });
  const [iconKey, setIconKey] = useState<string | null>(template?.iconKey ?? null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);

  const submit = async () => {
    if (validDays.value === null || validDays.error) return;
    setError(null);
    setBusy(true);
    try {
      const input = { name, description, validDays: validDays.value };
      // 만들 때는 고른 것만, 고칠 때는 바뀐 것만 보낸다 (지우면 "", 그대로면 생략 → 서버가 그대로 둔다)
      await (template
        ? updateCouponTemplate(storeId, template.templateId, { ...input, iconKey: iconKeyChange(template.iconKey, iconKey) })
        : createCouponTemplate(storeId, { ...input, iconKey: iconKey ?? undefined }));
      await onSaved();
    } catch (e) {
      setError(handleError(e));
      setBusy(false);
    }
  };

  return (
    <form data-testid="template-form" className="flex flex-col gap-4 rounded-2xl border border-violet-400/50 p-4"
      onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <h3 className="font-semibold">{template ? '쿠폰 종류 수정' : '쿠폰 종류 만들기'}</h3>
      <CouponPolicyNotice />
      <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
        이름
        <input required maxLength={30} value={name} onChange={(e) => setName(e.target.value)}
          placeholder="예: 음료 1잔 무료" className={`${INPUT} text-foreground`} />
      </label>
      <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
        설명 (선택)
        <input maxLength={200} value={description} onChange={(e) => setDescription(e.target.value)}
          placeholder="예: 식사 1회 제공 · 메뉴 자유" className={`${INPUT} text-foreground`} />
      </label>
      <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
        <label htmlFor="template-valid-days">유효 기간 (발급일 포함 일수)</label>
        <span className="flex items-center gap-2">
          <NumberInput id="template-valid-days" field={validDays} className={`${INPUT} w-28 tabular-nums text-foreground`} />
          <span className="text-foreground">일</span>
        </span>
        <NumberFieldError id="template-valid-days" field={validDays} />
      </div>
      <IconPicker label="아이콘" value={iconKey} onChange={setIconKey} disabled={busy} />
      {template && <p className="text-xs text-muted-foreground">수정 내용은 앞으로 지급하는 쿠폰에만 적용돼요. 아이콘은 이미 지급된 쿠폰에도 바로 바뀌어 보여요.</p>}
      <FormError message={error?.message} details={error?.details} />
      <div className="flex gap-2">
        <button type="submit" disabled={busy || validDays.error !== null} className={buttonStyles.primarySmall}>{busy ? '저장 중...' : '저장'}</button>
        <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={onClose}>취소</button>
      </div>
    </form>
  );
}
