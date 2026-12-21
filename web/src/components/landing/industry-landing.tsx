import { useEffect } from 'react';
import { isLoggedIn } from '@/api/auth';
import type { StoreType } from '@/api/store';
import {
  ComingSoonSection, FaqSection, type Feature, FeatureSection, FinalCta, FlowSection, HeroActions, HeroTitle, LandingFooter,
  type Pain, PainSection, PricingSection,
} from '@/components/landing/landing-blocks';
import { LandingHeader } from '@/components/landing/landing-header';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';
import { INDUSTRY_SECTIONS, type Tone, toneAt } from '@/lib/landing';

export interface IndustryContent {
  type: StoreType;
  /** 히어로 위 작은 글자 ("알바 매장용") */
  eyebrow: string;
  /** 제목: 가는 줄 + 굵은 줄 */
  title: { light: string; strong: string };
  lead: string;
  /** 첫 화면 오른쪽의 움직이는 예시 화면 (eager로 그린다) */
  hero: React.ReactNode;
  pains: Pain[];
  features: Feature[];
  /** "한 달이 이렇게 흘러가요" 4단계 */
  steps: { title: string; body: string }[];
  /** 직원·강사 화면 소개 (선택) */
  member?: { eyebrow: string; title: string; feature: Feature };
  /** 아직 없는 기능만 */
  upcoming: Pain[];
  pricingNote?: string;
  faqs: { q: string; a: string }[];
  finalTitle: React.ReactNode;
  finalBody: string;
}

/**
 * 업종별 랜딩 (/store, /academy). 순서는 설계 ui-refresh 7.1: 고민 → 기능 → 한 달 흐름 → 직원 화면 → 준비 중 → 요금 → FAQ.
 * 섹션은 흰색과 화면 끝까지 꽉 찬 색 띠(보라·하늘·민트, 위·아래 페이드)를 번갈아 쓴다. 로그인 상태면 첫 화면 버튼이 크게 "내 일터로"
 */
export function IndustryLanding({ content }: { content: IndustryContent }) {
  const loggedIn = isLoggedIn();

  // 다른 화면에서 /store#faq처럼 들어오면 그 섹션으로
  useEffect(() => {
    const id = window.location.hash.slice(1);
    if (INDUSTRY_SECTIONS.some((s) => s.section === id)) document.getElementById(id)?.scrollIntoView();
  }, []);

  // 첫 화면 다음부터 색 띠(보라 → 하늘 → 민트 차례) / 흰색을 번갈아, 마지막(FAQ)은 흰색 (없는 섹션은 건너뛴다)
  const sections: { key: string; node: (tone: Tone) => React.ReactNode }[] = [
    { key: 'pains', node: (tone) => <PainSection pains={content.pains} tone={tone} /> },
    { key: 'features', node: (tone) => <FeatureSection id="features" eyebrow="주요 기능" title="이렇게 쓰세요" features={content.features} tone={tone} /> },
    { key: 'flow', node: (tone) => <FlowSection steps={content.steps} tone={tone} /> },
    ...(content.member ? [{
      key: 'member',
      node: (tone: Tone) => (
        <FeatureSection eyebrow={content.member!.eyebrow} title={content.member!.title} features={[content.member!.feature]}
          start={content.features.length + 1} tone={tone} />
      ),
    }] : []),
    ...(content.upcoming.length > 0 ? [{ key: 'soon', node: (tone: Tone) => <ComingSoonSection items={content.upcoming} tone={tone} /> }] : []),
    { key: 'pricing', node: (tone) => <PricingSection loggedIn={loggedIn} note={content.pricingNote} tone={tone} /> },
    { key: 'faq', node: (tone) => <FaqSection faqs={content.faqs} tone={tone} /> },
  ];

  return (
    // 색 번짐 장식이 화면 밖으로 나가도 가로 스크롤이 생기지 않게 자른다 (clip은 sticky·fixed를 깨지 않는다)
    <div className="min-h-[100dvh] overflow-x-clip font-geist">
      <LandingHeader loggedIn={loggedIn} nav={INDUSTRY_SECTIONS} />
      <OrgTermsProvider type={content.type}>
        <main>
          {/* 첫 화면: 왼쪽 정렬 제목·설명·버튼 + 오른쪽 예시 화면 */}
          <section className="px-5 pt-28 pb-16 md:px-8 md:pt-36 md:pb-24">
            <div className="mx-auto grid max-w-6xl items-center gap-12 md:grid-cols-[1.1fr_1fr] md:gap-16">
              <div className="flex flex-col items-start gap-6">
                <p className="text-sm font-medium text-muted-foreground">{content.eyebrow}</p>
                <HeroTitle {...content.title} />
                <p className="max-w-xl text-base text-muted-foreground sm:text-lg">{content.lead}</p>
                <HeroActions loggedIn={loggedIn} />
                <p className="text-sm text-muted-foreground">베타 기간 무료 · 카드 등록 필요 없음</p>
              </div>
              <div className="flex min-w-0 justify-center">{content.hero}</div>
            </div>
          </section>

          {sections.map(({ key, node }, i) => <div key={key}>{node(toneAt(i, sections.length))}</div>)}
          <FinalCta loggedIn={loggedIn} title={content.finalTitle} body={content.finalBody} />
        </main>
      </OrgTermsProvider>
      <LandingFooter loggedIn={loggedIn} nav={INDUSTRY_SECTIONS} />
    </div>
  );
}
