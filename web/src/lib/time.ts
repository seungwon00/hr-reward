const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;

/**
 * 만료까지 남은 시간 문구. 하루 이상이면 "N일 남음"(반올림: 방금 발급한 7일 코드가 6일로 보이지 않게),
 * 하루 미만이면 "N시간 남음", 지났으면 null
 */
export function remainingLabel(expiresAt: string, now: number): string | null {
  const diff = new Date(expiresAt).getTime() - now;
  if (diff <= 0) return null;
  if (diff >= DAY) return `${Math.round(diff / DAY)}일 남음`;
  return `${Math.max(1, Math.ceil(diff / HOUR))}시간 남음`;
}
