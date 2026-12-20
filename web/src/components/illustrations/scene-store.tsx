import type { IllustrationProps } from '@/components/illustrations/illustration';

/**
 * 알바 매장 장면 (사람 없이 물건으로): 핀으로 꽂은 근무표 종이, 걸린 앞치마, 카운터, 커피머신, 포스기.
 * 선 1.5px(크기와 상관없이), 면은 팔레트 단색(노랑·하늘·민트·보라), 회색은 받침 같은 보조 면에만
 */
export function SceneStore({ className = 'h-auto w-full text-foreground/70', label }: IllustrationProps) {
  const a11y = label ? { role: 'img', 'aria-label': label } : { 'aria-hidden': true };
  return (
    <svg viewBox="0 0 480 300" fill="none" stroke="currentColor" strokeWidth={1.5} strokeLinecap="round" strokeLinejoin="round"
      focusable="false" className={`il-scene ${className}`} {...a11y}>
      {/* 바닥선 */}
      <path d="M24 262h432" />
      {/* 핀으로 꽂은 근무표 종이 */}
      <path d="M58 36h96l-2 116H60z" className="il-paper" transform="rotate(-2 106 94)" />
      <g transform="rotate(-2 106 94)">
        <path d="M70 58h72M70 70h72M70 82h72M70 94h72M70 106h72M70 118h72M70 130h72" strokeOpacity={0.45} />
        <path d="M94 50v86M118 50v86" strokeOpacity={0.45} />
        <path d="M74 64h14M98 76h16M122 88h14M74 100h14M98 112h16" strokeWidth={4} />
        <circle cx="106" cy="40" r="5" className="il-accent" />
      </g>
      {/* 고리에 걸린 앞치마 */}
      <path d="M206 30v10" />
      <path d="M198 46a8 8 0 0 1 16 0" />
      <path d="M190 58c4-6 9-12 16-12s12 6 16 12l6 22-6 58h-32l-6-58z" className="il-mint" />
      <path d="M194 92h24v20h-24z" />
      <path d="M184 80c-8 2-12 8-12 14M228 80c8 2 12 8 12 14" />
      {/* 카운터 */}
      <path d="M32 186h416v76H32z" className="il-yellow" />
      <path d="M24 178h432v8H24z" className="il-warm" />
      <path d="M120 200v50M240 200v50M360 200v50" strokeOpacity={0.45} />
      {/* 쌓아 둔 컵 */}
      <path d="M58 178l4-28h28l4 28z" className="il-paper" />
      <path d="M60 162h32" strokeOpacity={0.45} />
      <path d="M62 150l3-14h22l3 14" className="il-paper" />
      {/* 커피머신 */}
      <path d="M262 78h108v100H262z" className="il-sky" />
      <path d="M262 98h108" />
      <circle cx="286" cy="88" r="4" />
      <circle cx="302" cy="88" r="4" />
      <path d="M346 84h12" />
      <path d="M296 112h40v10h-40z" className="il-g2" />
      <path d="M336 117h22" strokeWidth={3} />
      <path d="M304 148h24l-3 22h-18z" className="il-paper" />
      <path d="M305 156h22" className="il-accent" strokeWidth={4} />
      <path d="M316 122v12" strokeDasharray="2 4" />
      {/* 포스기 */}
      <path d="M396 178h40l-6-26h-28z" className="il-g3" />
      <path d="M392 108l52 6-6 44-52-6z" className="il-violet" />
      <path d="M400 122l34 4M398 134l24 3" strokeOpacity={0.45} />
    </svg>
  );
}
