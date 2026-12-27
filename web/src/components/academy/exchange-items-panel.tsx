import React, { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { createCouponTemplate } from '@/api/coupon';
import type { ErrorView } from '@/api/errorMessage';
import {
  changeExchangePrice, createExchangeItem, getExchangeItems, setExchangeItemActive, type ExchangeItem,
} from '@/api/studentPoints';
import { Field } from '@/components/academy/reward-rules-panel';
import { CouponIcon } from '@/components/coupon/coupon-icon';
import { IconPicker } from '@/components/coupon/icon-picker';
import { EmptyCouponBox } from '@/components/illustrations/empty-coupon-box';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { ACADEMY_WORDS } from '@/lib/orgTerms';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { usePrompt } from '@/lib/usePrompt';

/**
 * 포인트 교환 상품: 이름·아이콘·필요 포인트·사용 기한을 한 폼에서 만든다.
 * 내부적으로는 쿠폰 종류(템플릿)를 만든 뒤 그 종류로 상품을 만든다 (서버 API 두 번). 원장에게 "쿠폰 종류" 단계는 보이지 않는다.
 * 두 번째가 실패하면 만든 쿠폰 종류를 기억해 두고, 같은 값으로 다시 누르면 그 종류를 다시 쓴다 (중복으로 만들지 않게).
 * 교환은 원장·실장이 학생 포인트 화면에서 한다 (태블릿에서는 바꾸지 않는다)
 */
export function ExchangeItemsPanel({ storeId, canManage = true }: { storeId: number; canManage?: boolean }) {
  const handleError = useApiErrorHandler();
  const [prompt, promptDialog] = usePrompt();
  const [items, setItems] = useState<ExchangeItem[] | null>(null);
  const [name, setName] = useState('');
  const [iconKey, setIconKey] = useState<string | null>(null);
  const [price, setPrice] = useState('100');
  const [validDays, setValidDays] = useState('30');
  /** 상품 만들기가 실패해 남은 쿠폰 종류 (그때의 폼 값과 함께). 폼 값이 바뀌면 다시 쓰지 않는다 */
  const [pending, setPending] = useState<{ templateId: number; key: string } | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let ignore = false;
    getExchangeItems(storeId)
      .then((list) => !ignore && setItems(list))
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

  // 쿠폰 종류를 만드는 값 (가격은 상품에만 들어가 쿠폰 종류 재사용과 상관없다)
  const templateKey = JSON.stringify([name.trim(), iconKey, validDays]);

  const add = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    void run(async () => {
      let templateId = pending?.key === templateKey ? pending.templateId : null;
      if (templateId === null) {
        templateId = (await createCouponTemplate(storeId, {
          name: name.trim(), description: '', validDays: Number(validDays), iconKey: iconKey ?? undefined,
        })).templateId;
        setPending({ templateId, key: templateKey });
      }
      await createExchangeItem(storeId, { templateId, price: Number(price) });
      setPending(null);
    }).then((ok) => {
      if (!ok) return;
      setName('');
      setIconKey(null);
    });
  };

  const reprice = async (item: ExchangeItem) => {
    const next = await prompt({ title: `${item.name} 필요 포인트`, label: '포인트', maxLength: 7, required: true, confirmLabel: '바꾸기' });
    if (next === null || !/^\d+$/.test(next)) return;
    void run(() => changeExchangePrice(storeId, item.itemId, Number(next)));
  };

  return (
    <Section title={ACADEMY_WORDS.exchangeItem} description={<>
      학생이 모은 포인트로 바꾸는 상품이에요. 바꾸면 쿠폰이 생기고,
      학원에서 <Link to={`/stores/${storeId}/points?tab=coupons`} className="text-violet-600 hover:underline">쿠폰 사용 처리</Link>로 코드를 입력해 써요.
    </>}>
      {promptDialog}
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />
        {canManage && (
          <form className="flex flex-wrap items-end gap-3" onSubmit={add} aria-label="교환 상품 추가">
            <Field id="exchange-name" label="상품 이름">
              <input id="exchange-name" value={name} onChange={(e) => setName(e.target.value)} maxLength={30} required
                placeholder="예: 간식 1개" className={`${INPUT} text-foreground`} />
            </Field>
            <Field id="exchange-price" label="필요 포인트">
              <input id="exchange-price" type="number" min={1} max={1000000} value={price}
                onChange={(e) => setPrice(e.target.value)} required className={`${INPUT} w-28 text-foreground`} />
            </Field>
            <Field id="exchange-valid-days" label="사용 기한 (일)">
              <input id="exchange-valid-days" type="number" min={1} max={365} value={validDays}
                onChange={(e) => setValidDays(e.target.value)} required className={`${INPUT} w-24 text-foreground`} />
            </Field>
            <div className="w-full">
              <IconPicker label="아이콘 (선택)" value={iconKey} onChange={setIconKey} disabled={busy} />
            </div>
            <button type="submit" disabled={busy || name.trim() === ''} className={buttonStyles.primarySmall}>상품 추가</button>
          </form>
        )}
        {items === null && !error && <LoadingBlock lines={2} />}
        {items?.length === 0 && (
          <EmptyState illustration={EmptyCouponBox} title="교환 상품을 만들어요"
            description="학생이 포인트로 바꿀 상품을 정해요. 예: 간식 1개 = 20점, 사용 기한 30일"
            action={canManage ? (
              <button type="button" className={buttonStyles.primarySmall} onClick={() => document.getElementById('exchange-name')?.focus()}>
                교환 상품 만들기
              </button>
            ) : undefined} />
        )}
        <ul className="flex flex-col gap-2">
          {items?.map((i) => (
            <li key={i.itemId} className={`flex flex-wrap items-center gap-3 rounded-2xl border border-border px-4 py-3 text-sm ${i.available ? '' : 'opacity-60'}`}
              data-testid="exchange-item">
              <span className="flex items-center gap-2 font-medium"><CouponIcon iconKey={i.iconKey} size="sm" /> {i.name}</span>
              <span className="tabular-nums text-muted-foreground">{i.price.toLocaleString()}점 · 바꾼 날부터 {i.validDays}일 동안 사용</span>
              {!i.available && <span className="rounded-full bg-foreground/5 px-2 py-0.5 text-xs text-muted-foreground">
                {i.active ? '쿠폰이 꺼져 있음' : '꺼짐'}</span>}
              {canManage && (
                <span className="ml-auto flex gap-1.5">
                  <button type="button" disabled={busy} className={buttonStyles.secondary} aria-label={`${i.name} 필요 포인트 바꾸기`}
                    onClick={() => void reprice(i)}>포인트</button>
                  <button type="button" disabled={busy} className={buttonStyles.secondary} aria-label={`${i.name} ${i.active ? '끄기' : '켜기'}`}
                    onClick={() => void run(() => setExchangeItemActive(storeId, i.itemId, !i.active))}>
                    {i.active ? '끄기' : '켜기'}
                  </button>
                </span>
              )}
            </li>
          ))}
        </ul>
      </div>
    </Section>
  );
}
