import { useCallback, useEffect, useState } from 'react';
import { AlertTriangle, Pencil, Plus } from 'lucide-react';
import { getCouponTemplates, type CouponTemplate } from '@/api/coupon';
import type { ErrorView } from '@/api/errorMessage';
import {
  createRewardRule, getRewardRules, setRewardRuleActive, updateRewardRule, type RewardRule, type RewardRuleType,
} from '@/api/reward';
import { INPUT } from '@/components/coupon/coupon-shared';
import { NumberFieldError, NumberInput } from '@/components/ui/number-input';
import { buttonStyles } from '@/components/ui/button-styles';
import { FormError } from '@/components/ui/auth-shared';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/ui/empty-state';
import { MAX_QUANTITY } from '@/lib/coupon';
import {
  conditionInput, conditionLabel, couponLabel, DEFAULT_MIN_COVER_COUNT, DEFAULT_MIN_SCHEDULE_COUNT, DEFAULT_MIN_WORK_HOURS,
  DEFAULT_RULE_NAME, MAX_MIN_COVER_COUNT, MAX_MIN_SCHEDULE_COUNT, RULE_TYPE_LABEL,
} from '@/lib/reward';
import { useNumberField } from '@/lib/numberField';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { useOrgTerms } from '@/lib/useOrgTerms';

/**
 * 보상 규칙: 월 마감 때 켜진 규칙으로 대상자를 계산하고, 사장님이 승인하면 쿠폰을 지급한다.
 * 만들기·수정·켜기/끄기는 사장님만 (매니저는 조회). 바꾼 내용은 다음 마감부터 반영된다
 */
export function RewardRulePanel({ storeId, isOwner }: { storeId: number; isOwner: boolean }) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [rules, setRules] = useState<RewardRule[] | null>(null);
  const [templates, setTemplates] = useState<CouponTemplate[]>([]);
  const [editing, setEditing] = useState<RewardRule | 'new' | null>(null);
  const [error, setError] = useState<ErrorView | null>(null);

  const load = useCallback(async () => setRules(await getRewardRules(storeId)), [storeId]);

  useEffect(() => {
    let ignore = false;
    Promise.all([getRewardRules(storeId), getCouponTemplates(storeId)])
      .then(([r, t]) => {
        if (ignore) return;
        setRules(r);
        setTemplates(t);
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId]);

  const toggle = async (rule: RewardRule) => {
    setError(null);
    try {
      await setRewardRuleActive(storeId, rule.ruleId, !rule.active);
      await load();
    } catch (e) {
      setError(handleError(e));
    }
  };

  const action = isOwner ? (
    <button type="button" disabled={templates.length === 0} className={`${buttonStyles.primarySmall} flex items-center gap-1.5`}
      onClick={() => setEditing('new')}>
      <Plus className="h-4 w-4" /> 규칙 만들기
    </button>
  ) : undefined;

  return (
    <Section title="보상 규칙" action={action}>
      <div className="flex flex-col gap-4">
        <p className="rounded-2xl bg-foreground/5 px-4 py-3 text-sm text-muted-foreground">
          월 근태를 마감하면 켜진 규칙으로 보상 대상을 계산해요. {terms.owner}이 검토하고 승인하면 쿠폰이 지급돼요.
          {!isOwner && ` 규칙은 ${terms.owner}만 바꿀 수 있어요.`}
        </p>
        {isOwner && templates.length === 0 && rules !== null && (
          <p className="text-sm text-muted-foreground">먼저 "쿠폰 종류" 탭에서 지급할 쿠폰을 만들어 주세요.</p>
        )}
        <FormError message={error?.message} details={error?.details} />
        {editing && (
          <RuleForm storeId={storeId} rule={editing === 'new' ? null : editing} templates={templates}
            onClose={() => setEditing(null)}
            onSaved={async () => { setEditing(null); await load(); }} />
        )}
        {rules === null && !error && <LoadingBlock lines={2} />}
        {rules?.length === 0 && !editing && (
          // 규칙은 사장님(원장님)만 정한다: 매니저에게는 버튼 대신 요청 안내 (최종 판단은 서버 권한)
          <EmptyState title="아직 보상 규칙이 없어요"
            description={isOwner
              ? `개근·누적 근무 같은 규칙을 만들면 월 마감 때 보상할 ${terms.member}을 찾아 줘요.`
              : `보상 규칙은 ${terms.owner}이 정해요. 필요하면 ${terms.owner}께 요청하세요.`}
            action={isOwner && templates.length > 0
              ? <button type="button" className={buttonStyles.primarySmall} onClick={() => setEditing('new')}>규칙 만들기</button>
              : undefined} />
        )}
        {rules && rules.length > 0 && (
          <ul className="grid gap-3 sm:grid-cols-2">
            {rules.map((r) => (
              <li key={r.ruleId} data-testid="reward-rule"
                className={`flex flex-col gap-2 rounded-2xl border border-border p-4 ${r.active ? '' : 'opacity-60'}`}>
                <div className="flex items-start justify-between gap-2">
                  <p className="font-semibold">{r.name}</p>
                  <span className={`shrink-0 rounded-full px-2 py-0.5 text-xs font-medium ${
                    r.active ? 'bg-emerald-500/10 text-emerald-700 dark:text-emerald-400' : 'bg-foreground/5 text-muted-foreground'
                  }`}>
                    {r.active ? '켜짐' : '꺼짐'}
                  </span>
                </div>
                <p className="text-sm text-muted-foreground">{RULE_TYPE_LABEL[r.type]} · {conditionLabel(r)}</p>
                <p className="text-sm">지급: <span className="font-medium">{couponLabel(r.couponName, r.quantity)}</span></p>
                {r.active && !r.couponActive && (
                  <p className="flex items-center gap-1.5 text-xs text-amber-700 dark:text-amber-400">
                    <AlertTriangle className="h-3.5 w-3.5" /> 쿠폰 종류가 중지돼 마감 때 계산되지 않아요
                  </p>
                )}
                {isOwner && (
                  <div className="mt-1 flex gap-2">
                    <button type="button" className={`${buttonStyles.secondary} flex items-center gap-1`} onClick={() => setEditing(r)}>
                      <Pencil className="h-3.5 w-3.5" /> 수정
                    </button>
                    <button type="button" className={r.active ? buttonStyles.danger : buttonStyles.secondary} onClick={() => void toggle(r)}>
                      {r.active ? '끄기' : '켜기'}
                    </button>
                  </div>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </Section>
  );
}

export function RuleForm({ storeId, rule, templates, onClose, onSaved }: {
  storeId: number;
  rule: RewardRule | null;
  /** 사용 중인 쿠폰 종류만 (중지된 종류는 고를 수 없다) */
  templates: CouponTemplate[];
  onClose: () => void;
  onSaved: () => Promise<void>;
}) {
  const terms = useOrgTerms();
  const handleError = useApiErrorHandler();
  const [type, setType] = useState<RewardRuleType>(rule?.type ?? 'PERFECT_ATTENDANCE');
  const [name, setName] = useState(rule?.name ?? DEFAULT_RULE_NAME.PERFECT_ATTENDANCE);
  const minScheduleCount = useNumberField(rule?.minScheduleCount ?? DEFAULT_MIN_SCHEDULE_COUNT, { min: 1, max: MAX_MIN_SCHEDULE_COUNT, unit: '회' });
  const minWorkHours = useNumberField(rule?.minWorkHours ?? DEFAULT_MIN_WORK_HOURS, { min: 1, max: 744, unit: '시간' });
  const minCoverCount = useNumberField(rule?.minCoverCount ?? DEFAULT_MIN_COVER_COUNT, { min: 1, max: MAX_MIN_COVER_COUNT, unit: '회' });
  const conditionField = { PERFECT_ATTENDANCE: minScheduleCount, WORK_HOURS: minWorkHours, SHIFT_COVER: minCoverCount }[type];
  const [templateId, setTemplateId] = useState(
    rule && templates.some((t) => t.templateId === rule.couponTemplateId) ? rule.couponTemplateId : templates[0]?.templateId ?? 0,
  );
  const [quantity, setQuantity] = useState(rule?.quantity ?? 1);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);

  const changeType = (next: RewardRuleType) => {
    // 새 규칙에서만 호출된다. 이름을 손대지 않았으면 유형에 맞는 기본 이름으로
    if (Object.values(DEFAULT_RULE_NAME).includes(name)) setName(DEFAULT_RULE_NAME[next]);
    setType(next);
  };

  const submit = async () => {
    if (conditionField.error) return;
    setError(null);
    setBusy(true);
    try {
      const input = {
        type, name, couponTemplateId: templateId, quantity,
        ...conditionInput(type, {
          minScheduleCount: minScheduleCount.value, minWorkHours: minWorkHours.value, minCoverCount: minCoverCount.value,
        }),
      };
      await (rule ? updateRewardRule(storeId, rule.ruleId, input) : createRewardRule(storeId, input));
      await onSaved();
    } catch (e) {
      setError(handleError(e));
      setBusy(false);
    }
  };

  return (
    <form data-testid="reward-rule-form" className="flex flex-col gap-4 rounded-2xl border border-violet-400/50 p-4"
      onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <h3 className="font-semibold">{rule ? '보상 규칙 수정' : '보상 규칙 만들기'}</h3>
      {rule ? (
        // 유형을 바꾸면 조건 자체가 달라져서 수정에서는 막고, 새 규칙으로 만들게 한다
        <p className="text-sm text-muted-foreground">
          유형: <span className="font-medium text-foreground">{RULE_TYPE_LABEL[rule.type]}</span>
          <span className="text-xs"> (유형은 바꿀 수 없어요. 다른 유형은 새 규칙으로 만들어 주세요.)</span>
        </p>
      ) : (
        <div role="radiogroup" aria-label="규칙 유형" className="flex gap-2">
          {(['PERFECT_ATTENDANCE', 'WORK_HOURS', 'SHIFT_COVER'] as const).map((t) => (
            <button key={t} type="button" role="radio" aria-checked={type === t} onClick={() => changeType(t)}
              className={`rounded-xl border px-3 py-1.5 text-sm font-medium ${
                type === t ? 'border-violet-400 bg-violet-500/10 text-violet-700 dark:text-violet-300' : 'border-border text-muted-foreground'
              }`}>
              {RULE_TYPE_LABEL[t]}
            </button>
          ))}
        </div>
      )}
      <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
        이름 ({terms.member}에게 보이고 쿠폰 지급 사유가 돼요: "11월 {name || '개근 보상'}")
        <input required maxLength={30} value={name} onChange={(e) => setName(e.target.value)} className={`${INPUT} text-foreground`} />
      </label>
      {type === 'PERFECT_ATTENDANCE' && (
        <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
          <label htmlFor="rule-min-schedule-count">조건: 지각·조퇴·결근·미퇴근 0회 + 이번 달 일정</label>
          <span className="flex items-center gap-2 text-foreground">
            <NumberInput id="rule-min-schedule-count" field={minScheduleCount} className={`${INPUT} w-24 tabular-nums`} />
            회 이상
          </span>
          <NumberFieldError id="rule-min-schedule-count" field={minScheduleCount} />
          <span className="text-xs font-normal">일정이 너무 적은 사람이 개근으로 잡히지 않게 최소 일정 수를 정해요.</span>
        </div>
      )}
      {type === 'WORK_HOURS' && (
        <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
          <label htmlFor="rule-min-work-hours">조건: 이번 달 실근무 (휴게 제외)</label>
          <span className="flex items-center gap-2 text-foreground">
            <NumberInput id="rule-min-work-hours" field={minWorkHours} className={`${INPUT} w-24 tabular-nums`} />
            시간 이상
          </span>
          <NumberFieldError id="rule-min-work-hours" field={minWorkHours} />
        </div>
      )}
      {type === 'SHIFT_COVER' && (
        <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
          <label htmlFor="rule-min-cover-count">조건: 이번 달 대타</label>
          <span className="flex items-center gap-2 text-foreground">
            <NumberInput id="rule-min-cover-count" field={minCoverCount} className={`${INPUT} w-24 tabular-nums`} />
            회 이상
          </span>
          <NumberFieldError id="rule-min-cover-count" field={minCoverCount} />
          <span className="text-xs font-normal">받은 대타 근무를 퇴근까지 마친 횟수</span>
        </div>
      )}
      <div className="flex flex-wrap gap-3">
        <label className="flex min-w-48 flex-1 flex-col gap-1 text-sm font-medium text-muted-foreground">
          지급할 쿠폰
          <select required value={templateId} onChange={(e) => setTemplateId(Number(e.target.value))} className={`${INPUT} text-foreground`}>
            {templates.map((t) => <option key={t.templateId} value={t.templateId}>{t.name}</option>)}
          </select>
        </label>
        <label className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
          1인당 장수
          <select value={quantity} onChange={(e) => setQuantity(Number(e.target.value))} className={`${INPUT} w-24 text-foreground`}>
            {Array.from({ length: MAX_QUANTITY }, (_, i) => i + 1).map((n) => <option key={n} value={n}>{n}장</option>)}
          </select>
        </label>
      </div>
      {rule && <p className="text-xs text-muted-foreground">수정 내용은 다음 마감부터 반영돼요. 이미 계산된 대상은 그대로예요.</p>}
      <FormError message={error?.message} details={error?.details} />
      <div className="flex gap-2">
        <button type="submit" disabled={busy || templateId === 0 || conditionField.error !== null} className={buttonStyles.primarySmall}>{busy ? '저장 중...' : '저장'}</button>
        <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={onClose}>취소</button>
      </div>
    </form>
  );
}
