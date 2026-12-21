import React, { useEffect, useState } from 'react';
import { Link } from 'react-router';
import { getCouponTemplates, type CouponTemplate } from '@/api/coupon';
import type { ErrorView } from '@/api/errorMessage';
import {
  changeExchangePrice, createExchangeItem, getExchangeItems, setExchangeItemActive, type ExchangeItem,
} from '@/api/studentPoints';
import { Field } from '@/components/academy/reward-rules-panel';
import { CouponIcon } from '@/components/coupon/coupon-icon';
import { EmptyCouponBox } from '@/components/illustrations/empty-coupon-box';
import { INPUT } from '@/components/coupon/coupon-shared';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';
import { usePrompt } from '@/lib/usePrompt';

/**
 * 포인트 교환 상품 = 쿠폰 종류(이름·유효 기간은 쿠폰 화면에서 관리) + 필요 포인트.
 * 교환은 원장·실장이 학생 포인트 화면에서 한다 (태블릿에서는 바꾸지 않는다)
 */
export function ExchangeItemsPanel({ storeId, couponsHref }: { storeId: number; couponsHref: string }) {
  const handleError = useApiErrorHandler();
  const [prompt, promptDialog] = usePrompt();
  const [items, setItems] = useState<ExchangeItem[] | null>(null);
  const [templates, setTemplates] = useState<CouponTemplate[]>([]);
  const [templateId, setTemplateId] = useState<number | ''>('');
  const [price, setPrice] = useState('100');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ErrorView | null>(null);
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let ignore = false;
    Promise.all([getExchangeItems(storeId), getCouponTemplates(storeId)])
      .then(([itemList, templateList]) => {
        if (ignore) return;
        setItems(itemList);
        setTemplates(templateList);
      })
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
    } catch (e) {
      setError(handleError(e));
    } finally {
      setBusy(false);
    }
  };

  const add = (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (templateId === '') return;
    void run(() => createExchangeItem(storeId, { templateId, price: Number(price) }));
  };

  const reprice = async (item: ExchangeItem) => {
    const next = await prompt({ title: `${item.name} 필요 포인트`, label: '포인트', maxLength: 7, required: true, confirmLabel: '바꾸기' });
    if (next === null || !/^\d+$/.test(next)) return;
    void run(() => changeExchangePrice(storeId, item.itemId, Number(next)));
  };

  return (
    <Section title="교환 상품" description={<>
      상품은 <Link to={couponsHref} className="text-violet-600 hover:underline">쿠폰 종류</Link>에서 만든 것을 골라요.
      교환한 쿠폰은 <Link to={`/stores/${storeId}/points?tab=coupons`} className="text-violet-600 hover:underline">쿠폰 사용 처리</Link>에서 코드로 사용 처리해요.
    </>}>
      {promptDialog}
      <div className="flex flex-col gap-4">
        <FormError message={error?.message} details={error?.details} />
        <form className="flex flex-wrap items-end gap-3" onSubmit={add}>
          <Field id="exchange-template" label="쿠폰 종류">
            <select id="exchange-template" value={templateId} required
              onChange={(e) => setTemplateId(e.target.value === '' ? '' : Number(e.target.value))}
              className={`${INPUT} text-foreground`}>
              <option value="">고르기</option>
              {templates.map((t) => <option key={t.templateId} value={t.templateId}>{t.name}</option>)}
            </select>
          </Field>
          <Field id="exchange-price" label="필요 포인트">
            <input id="exchange-price" type="number" min={1} max={1000000} value={price}
              onChange={(e) => setPrice(e.target.value)} required className={`${INPUT} w-28 text-foreground`} />
          </Field>
          <button type="submit" disabled={busy || templateId === ''} className={buttonStyles.primarySmall}>상품 추가</button>
        </form>
        {items === null && !error && <LoadingBlock lines={2} />}
        {items?.length === 0 && (templates.length === 0
          ? (
            <EmptyState illustration={EmptyCouponBox} title="아직 교환 상품이 없어요"
              description="교환 상품은 쿠폰 종류로 만들어요. 먼저 쿠폰 종류(예: 과자 1봉)를 만들어 주세요."
              action={<Link to={couponsHref} className={buttonStyles.primarySmall}>쿠폰 종류 만들기</Link>} />
          )
          : (
            <EmptyState illustration={EmptyCouponBox} title="아직 교환 상품이 없어요"
              description="위에서 쿠폰 종류를 고르고 필요 포인트를 정해 추가하세요." />
          ))}
        <ul className="flex flex-col gap-2">
          {items?.map((i) => (
            <li key={i.itemId} className={`flex flex-wrap items-center gap-3 rounded-2xl border border-border px-4 py-3 text-sm ${i.available ? '' : 'opacity-60'}`}>
              <span className="flex items-center gap-2 font-medium"><CouponIcon iconKey={i.iconKey} size="sm" /> {i.name}</span>
              <span className="tabular-nums text-muted-foreground">{i.price.toLocaleString()}점 · {i.validDays}일 동안 사용</span>
              {!i.available && <span className="rounded-full bg-foreground/5 px-2 py-0.5 text-xs text-muted-foreground">
                {i.active ? '쿠폰 종류가 꺼짐' : '꺼짐'}</span>}
              <span className="ml-auto flex gap-1.5">
                <button type="button" disabled={busy} className={buttonStyles.secondary} onClick={() => void reprice(i)}>포인트</button>
                <button type="button" disabled={busy} className={buttonStyles.secondary}
                  onClick={() => void run(() => setExchangeItemActive(storeId, i.itemId, !i.active))}>
                  {i.active ? '끄기' : '켜기'}
                </button>
              </span>
            </li>
          ))}
        </ul>
      </div>
    </Section>
  );
}
