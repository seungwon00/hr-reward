import React, { useEffect, useState } from 'react';
import type { ErrorView } from '@/api/errorMessage';
import {
  createRewardRule, getRewardRules, setRewardRuleActive, updateRewardRule, type RewardMetric, type RewardRule,
  type RulePeriod,
} from '@/api/studentPoints';
import { CouponIcon } from '@/components/coupon/coupon-icon';
import { EmptyCouponBox } from '@/components/illustrations/empty-coupon-box';
import { INPUT } from '@/components/coupon/coupon-shared';
import { IconPicker } from '@/components/coupon/icon-picker';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { iconKeyChange } from '@/lib/couponIcons';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { ruleCycle, ruleTitle } from '@/lib/studentPoints';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { usePrompt } from '@/lib/usePrompt';

/**
 * 포인트 규칙 (학원 용어, 매장의 "보상 규칙"과 다른 것). 받는 건 포인트라 화면에는 이름 대신 내용("출석 3번마다 +10점")이 보인다.
 * 이름은 선택: 비우면 내용 문구를 이름으로 보낸다 (서버는 이름 필수).
 * 횟수·기간은 만든 뒤 바꿀 수 없다 (지난 적립과 어긋나지 않게) — 바꾸려면 끄고 새로 만든다
 */
export function RewardRulesPanel({ storeId, canManage = true }: { storeId: number; canManage?: boolean }) {
  const handleError = useApiErrorHandler();
  const [prompt, promptDialog] = usePrompt();
  const [rules, setRules] = useState<RewardRule[] | null>(null);
  const [name, setName] = useState('');
  const [metric, setMetric] = useState<RewardMetric>('ATTENDANCE_DAYS');
  const [threshold, setThreshold] = useState('10');
  const [period, setPeriod] = useState<RulePeriod>('MONTH');
  const [points, setPoints] = useState('100');
  const [iconKey, setIconKey] = useState<string | null>(null);
  /** 아이콘을 고치는 중인 규칙과 고른 값 */
  const [iconEdit, setIconEdit] = useState<{ ruleId: number; value: string | null } | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let ignore = false;
    getRewardRules(storeId)
      .then((result) => !ignore && setRules(result))
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError, storeId, version]);

  const run = async (action: () => Promise<unknown>) => {
    setBusy(true);
    setError(null);
    try {
      await action();
      setVersion((v) => v + 1);
      return true;
    } catch (e) {
      setError(handleError(e));
      return false;
    } finally {
      setBusy(false);
    }
  };

  const add = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void run(() => createRewardRule(storeId, {
      name: name.trim() || autoName, metric, points: Number(points), iconKey: iconKey ?? undefined,
      ...(metric === 'ATTENDANCE_DAYS' ? { threshold: Number(threshold), period } : {}),
    })).then((ok) => {
      if (!ok) return;
      setName('');
      setIconKey(null);
    });
  };

  // 아이콘만 바꾼다. 그대로면 요청하지 않고, 지우면 ""를 보낸다
  const saveIcon = (rule: RewardRule, value: string | null) => {
    const change = iconKeyChange(rule.iconKey, value);
    if (change === undefined) {
      setIconEdit(null);
      return;
    }
    void run(() => updateRewardRule(storeId, rule.ruleId, { name: rule.name, points: rule.points, iconKey: change }))
      .then((ok) => ok && setIconEdit(null));
  };

  const rename = async (rule: RewardRule) => {
    const next = await prompt({
      title: '규칙 이름 바꾸기', description: '비우면 규칙 내용이 이름이 돼요.',
      label: '이름 (선택)', maxLength: 50, confirmLabel: '바꾸기',
    });
    if (next === null) return;
    void run(() => updateRewardRule(storeId, rule.ruleId, { name: next.trim() || ruleTitle(rule), points: rule.points }));
  };

  const changePoints = async (rule: RewardRule) => {
    const next = await prompt({
      title: `${ruleTitle(rule)}: 포인트 바꾸기`, description: '앞으로 쌓이는 것부터 바뀐 포인트로 적립돼요.',
      label: '포인트 (1~10000)', maxLength: 5, required: true, confirmLabel: '바꾸기',
    });
    if (next === null || !/^\d+$/.test(next)) return;
    const points = Number(next);
    // 이름이 자동 문구였으면 바뀐 포인트로 다시 만든다 ("+10점" 이름이 +20점 규칙에 남지 않게)
    const name = rule.name === ruleTitle(rule) ? ruleTitle({ ...rule, points }) : rule.name;
    void run(() => updateRewardRule(storeId, rule.ruleId, { name, points }));
  };

  const perfect = metric === 'PERFECT_MONTH';
  const autoName = ruleTitle({ metric, threshold: Number(threshold) || 0, points: Number(points) || 0 });
  return (
    <Section title={ACADEMY_WORDS.pointRule} description="학생이 태블릿으로 등원하면 바로 셈해서 포인트가 쌓여요. 출석 1번 = 수업 있는 날 하루 (지각 포함, 사유 결석 제외). 개근은 학생 월 마감 때 적립돼요. 모은 포인트는 교환 상품으로 바꿔요.">
      {promptDialog}
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />
        <form className="flex flex-wrap items-end gap-3" onSubmit={add}>
          <Field id="rule-metric" label="무엇을">
            <select id="rule-metric" value={metric} onChange={(e) => setMetric(e.target.value as RewardMetric)}
              className={`${INPUT} text-foreground`}>
              <option value="ATTENDANCE_DAYS">출석 횟수</option>
              <option value="PERFECT_MONTH">한 달 개근</option>
            </select>
          </Field>
          {!perfect && (
            <>
              <Field id="rule-threshold" label="몇 번마다">
                <input id="rule-threshold" type="number" min={1} max={1000} value={threshold}
                  onChange={(e) => setThreshold(e.target.value)} required className={`${INPUT} w-24 text-foreground`} />
              </Field>
              <Field id="rule-period" label="횟수 세기">
                <select id="rule-period" value={period} onChange={(e) => setPeriod(e.target.value as RulePeriod)}
                  className={`${INPUT} text-foreground`}>
                  <option value="MONTH">달마다 새로</option>
                  <option value="ALL">계속 누적</option>
                </select>
              </Field>
            </>
          )}
          <Field id="rule-points" label="주는 포인트">
            <input id="rule-points" type="number" min={1} max={10000} value={points}
              onChange={(e) => setPoints(e.target.value)} required className={`${INPUT} w-24 text-foreground`} />
          </Field>
          <Field id="rule-name" label="이름 (선택, 비우면 내용 그대로)">
            <input id="rule-name" value={name} onChange={(e) => setName(e.target.value)} maxLength={50}
              placeholder={autoName} className={`${INPUT} text-foreground`} />
          </Field>
          <div className="w-full">
            <IconPicker label="아이콘 (선택)" kind="rule" value={iconKey} onChange={setIconKey} disabled={busy} />
          </div>
          <button type="submit" disabled={busy} className={buttonStyles.primarySmall}>규칙 추가</button>
        </form>
        {rules === null && !error && <LoadingBlock lines={2} />}
        {rules?.length === 0 && (
          <EmptyState illustration={EmptyCouponBox} title="포인트 규칙을 먼저 만들어요"
            description="규칙을 만들면 학생이 출석할 때마다 포인트가 쌓여요. 예: 출석 3번마다 +10점"
            action={canManage ? (
              <button type="button" className={buttonStyles.primarySmall} onClick={() => document.getElementById('rule-metric')?.focus()}>
                포인트 규칙 만들기
              </button>
            ) : undefined} />
        )}
        <ul className="flex flex-col gap-2">
          {rules?.map((r) => (
            <li key={r.ruleId} className={`flex flex-wrap items-center gap-3 rounded-2xl border border-border px-4 py-3 text-sm ${r.active ? '' : 'opacity-60'}`}
              data-testid="reward-rule">
              <span className="flex items-center gap-2 font-medium"><CouponIcon iconKey={r.iconKey} kind="rule" size="sm" /> {ruleTitle(r)}</span>
              <span className="text-muted-foreground">{ruleCycle(r)}</span>
              {r.name !== ruleTitle(r) && <span className="text-xs text-muted-foreground">이름: {r.name}</span>}
              {!r.active && <span className="rounded-full bg-foreground/5 px-2 py-0.5 text-xs text-muted-foreground">꺼짐</span>}
              <span className="ml-auto flex gap-1.5">
                <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => void rename(r)}>이름</button>
                <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => void changePoints(r)}>포인트</button>
                <button type="button" disabled={busy} className={buttonStyles.secondary} aria-expanded={iconEdit?.ruleId === r.ruleId}
                  onClick={() => setIconEdit(iconEdit?.ruleId === r.ruleId ? null : { ruleId: r.ruleId, value: r.iconKey })}>아이콘</button>
                <button type="button" disabled={busy} className={buttonStyles.secondary}
                  onClick={() => void run(() => setRewardRuleActive(storeId, r.ruleId, !r.active))}>
                  {r.active ? '끄기' : '켜기'}
                </button>
              </span>
              {iconEdit?.ruleId === r.ruleId && (
                <div className="flex w-full flex-col gap-3 border-t border-border pt-3" data-testid="rule-icon-editor">
                  <IconPicker label={`${ruleTitle(r)} 아이콘`} kind="rule" value={iconEdit.value}
                    onChange={(value) => setIconEdit({ ruleId: r.ruleId, value })} disabled={busy} />
                  <span className="flex gap-2">
                    <button type="button" disabled={busy} className={buttonStyles.primarySmall} onClick={() => saveIcon(r, iconEdit.value)}>저장</button>
                    <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => setIconEdit(null)}>취소</button>
                  </span>
                </div>
              )}
            </li>
          ))}
        </ul>
      </div>
    </Section>
  );
}

export function Field({ id, label, children }: { id: string; label: string; children: React.ReactNode }) {
  return (
    <div className="flex flex-col gap-1 text-sm font-medium text-muted-foreground">
      <label htmlFor={id}>{label}</label>
      {children}
    </div>
  );
}
