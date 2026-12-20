import type { IllustrationProps } from '@/components/illustrations/illustration';

/**
 * 학원 장면 (사람 없이 물건으로): 입구 벽의 태블릿 거치대, 신발장과 책가방, 칠판 한쪽, 책상 위 공책.
 * 선 1.5px(크기와 상관없이), 면은 팔레트 단색(민트·노랑·하늘·보라), 회색은 거치대 같은 보조 면에만
 */
export function SceneAcademy({ className = 'h-auto w-full text-foreground/70', label }: IllustrationProps) {
  const a11y = label ? { role: 'img', 'aria-label': label } : { 'aria-hidden': true };
  return (
    <svg viewBox="0 0 480 300" fill="none" stroke="currentColor" strokeWidth={1.5} strokeLinecap="round" strokeLinejoin="round"
      focusable="false" className={`il-scene ${className}`} {...a11y}>
      {/* 바닥선 */}
      <path d="M24 262h432" />
      {/* 칠판 한쪽 (오른쪽 위, 화면 밖으로 이어진다) */}
      <path d="M300 30h156v98H300z" className="il-mint" />
      <path d="M300 128h156" strokeWidth={3} />
      <path d="M318 54h56M318 70h80M318 86h40" strokeOpacity={0.55} />
      <path d="M412 52l14 22h-28z" strokeOpacity={0.55} />
      {/* 입구 벽 태블릿 거치대 */}
      <path d="M78 262V150" strokeWidth={3} />
      <path d="M58 262h40" />
      <path d="M40 70h76v58H40z" className="il-g2" />
      <path d="M46 76h64v46H46z" className="il-paper" />
      <circle cx="78" cy="94" r="10" className="il-accent" stroke="none" />
      <path d="M73 94l4 4 7-8" className="il-line-on-accent" strokeWidth={2} />
      <path d="M62 112h32" strokeOpacity={0.45} />
      {/* 신발장 */}
      <path d="M144 150h112v112H144z" className="il-yellow" />
      <path d="M144 188h112M144 226h112M200 150v112" />
      <path d="M154 178c0-6 6-8 12-8h10c4 0 6 3 6 8z" className="il-sky" />
      <path d="M210 216c0-6 6-8 12-8h10c4 0 6 3 6 8z" className="il-sky" />
      <path d="M156 254c0-6 6-8 12-8h10c4 0 6 3 6 8z" className="il-sky" />
      {/* 신발장 위 책가방 */}
      <path d="M176 150v-30a24 24 0 0 1 48 0v30z" className="il-accent" />
      <path d="M188 104a12 12 0 0 1 24 0" />
      <path d="M186 132h28v18" className="il-line-on-accent" />
      {/* 책상과 공책 */}
      <path d="M300 196h156v8H300z" className="il-warm" />
      <path d="M312 204v58M444 204v58" />
      <path d="M330 196l6-18 40 4-2 14z" className="il-paper" />
      <path d="M374 196l2-14 40-4 6 18z" className="il-violet" />
      <path d="M376 182v14" />
      <path d="M342 186l24 2M388 188l22-2" strokeOpacity={0.45} />
      <path d="M424 190l20-14" strokeWidth={3} />
    </svg>
  );
}
