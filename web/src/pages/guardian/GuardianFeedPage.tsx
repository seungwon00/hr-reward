import { useCallback, useEffect, useRef, useState } from 'react';
import { ChevronDown } from 'lucide-react';
import { getFeed, markFeedSeen, type FeedItem } from '@/api/guardian';
import type { ErrorView } from '@/api/errorMessage';
import { GuardianShell } from '@/components/guardian/guardian-shell';
import { FormError } from '@/components/ui/auth-shared';
import { buttonStyles } from '@/components/ui/button-styles';
import { EmptyState } from '@/components/ui/empty-state';
import { LoadingBlock } from '@/components/ui/skeleton';
import { feedText, monthDayTime } from '@/lib/guardian';
import { useApiErrorHandler } from '@/lib/useApiErrorHandler';

/**
 * 알림: 자녀의 등원·하원·포인트·동의 철회 (최근 것부터). 처음 30개를 보여 주고 읽음 처리하며(배지 0),
 * 목록 끝이 보이면 다음 쪽(nextCursor)을 자동으로 이어 붙인다. 자동이 안 되는 환경은 "더 보기" 버튼
 */
export default function GuardianFeedPage() {
  const handleError = useApiErrorHandler();
  const [items, setItems] = useState<FeedItem[] | null>(null);
  const [cursor, setCursor] = useState<string | null>(null);
  const [unread, setUnread] = useState<number | undefined>(undefined);
  const [loadingMore, setLoadingMore] = useState(false);
  const [announce, setAnnounce] = useState('');
  const [error, setError] = useState<ErrorView | null>(null);
  const sentinelRef = useRef<HTMLDivElement>(null);
  const loadingRef = useRef(false);

  useEffect(() => {
    let ignore = false;
    getFeed()
      .then(async (page) => {
        if (ignore) return;
        setItems(page.items);
        setCursor(page.nextCursor);
        setUnread(page.unreadCount);
        if (page.unreadCount > 0) {
          await markFeedSeen();
          if (!ignore) setUnread(0);
        }
      })
      .catch((e: unknown) => !ignore && setError(handleError(e)));
    return () => {
      ignore = true;
    };
  }, [handleError]);

  const loadMore = useCallback(async () => {
    if (!cursor || loadingRef.current) return;
    loadingRef.current = true;
    setLoadingMore(true);
    try {
      const page = await getFeed(cursor);
      setItems((prev) => [...(prev ?? []), ...page.items]);
      setCursor(page.nextCursor);
      setAnnounce(`알림 ${page.items.length}개를 더 불러왔어요`);
    } catch (e) {
      setError(handleError(e));
    } finally {
      loadingRef.current = false;
      setLoadingMore(false);
    }
  }, [cursor, handleError]);

  const observerSupported = typeof window !== 'undefined' && 'IntersectionObserver' in window;
  useEffect(() => {
    const el = sentinelRef.current;
    if (!el || !observerSupported || !cursor || loadingMore) return;
    const observer = new IntersectionObserver(([entry]) => {
      if (entry?.isIntersecting) void loadMore();
    });
    observer.observe(el);
    return () => observer.disconnect();
  }, [cursor, loadMore, loadingMore, observerSupported]);

  return (
    <GuardianShell current="feed" title="알림" description="자녀의 등원·하원과 포인트 소식이에요." unread={unread}>
      <FormError message={error?.message} details={error?.details} />
      {items === null && !error && <LoadingBlock lines={5} />}
      {items?.length === 0 && <EmptyState title="아직 알림이 없어요" description="자녀가 등원하거나 포인트를 받으면 여기에 보여요." />}
      <ul className="flex flex-col gap-2" data-testid="feed-list">
        {items?.map((item, i) => (
          <li key={`${item.type}-${item.occurredAt}-${i}`} data-testid="feed-item" data-unread={item.unread}
            className={`flex items-start gap-3 rounded-2xl border px-4 py-3 text-sm ${item.unread ? 'border-violet-400/60 bg-violet-500/5' : 'border-border'}`}>
            {item.unread && <span className="mt-1.5 h-2 w-2 shrink-0 rounded-full bg-violet-600" aria-label="새 알림" />}
            <span className="flex-1">{feedText(item)}</span>
            <span className="shrink-0 text-xs text-muted-foreground tabular-nums">{monthDayTime(item.occurredAt)}</span>
          </li>
        ))}
      </ul>
      <div ref={sentinelRef} aria-hidden="true" />
      {cursor && !observerSupported && (
        <button type="button" disabled={loadingMore} className={`${buttonStyles.secondary} flex items-center gap-2 self-center`}
          onClick={() => void loadMore()}>
          <ChevronDown className="h-4 w-4" aria-hidden="true" /> 더 보기
        </button>
      )}
      {loadingMore && <LoadingBlock lines={1} />}
      <p role="status" aria-live="polite" className="sr-only">{announce}</p>
    </GuardianShell>
  );
}
