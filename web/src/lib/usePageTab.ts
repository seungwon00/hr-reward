import { useSearchParams } from 'react-router';

export interface PageTab<K extends string> {
  key: K;
  label: string;
  /** 탭 이름 옆 숫자 배지 등 (예: 승인 대기 3) */
  badge?: React.ReactNode;
}

/**
 * 페이지 안 탭 (설계 ui-refresh 2.1): 고른 탭을 ?tab=에 남겨 새로고침·공유해도 유지한다. 모르는 값이면 첫 탭.
 * 첫 탭은 주소에 ?tab=를 남기지 않는다
 */
export function usePageTab<K extends string>(tabs: readonly PageTab<K>[]): [K, (key: K) => void] {
  const [params, setParams] = useSearchParams();
  const value = params.get('tab');
  const current = tabs.find((t) => t.key === value)?.key ?? tabs[0].key;
  const select = (key: K) => setParams((prev) => {
    const next = new URLSearchParams(prev);
    if (key === tabs[0].key) next.delete('tab');
    else next.set('tab', key);
    return next;
  }, { replace: true });
  return [current, select];
}
