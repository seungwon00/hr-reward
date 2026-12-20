import { useEffect } from 'react';
import { Sparkles } from 'lucide-react';
import { isLoggedIn } from '@/api/auth';
import type { StoreType } from '@/api/store';
import {
  ComingSoonSection, FaqSection, type Feature, FeatureSection, FinalCta, HeroActions, HeroGlow, KeywordBand, LandingArt,
  LandingFooter, type Pain, PainSection, PricingSection,
} from '@/components/landing/landing-blocks';
import { LandingHeader } from '@/components/landing/landing-header';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';
import { INDUSTRY_SECTIONS } from '@/lib/landing';

export interface IndustryContent {
  type: StoreType;
  /** 히어로 위 작은 글자 ("알바 매장용") */
  eyebrow: string;
  title: React.ReactNode;
  lead: string;
  /** 첫 화면 장면 그림 (eager) */
  hero: { src: string; width: number; height: number };
  keywords: string[];
  pains: Pain[];
  features: Feature[];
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
 * 업종별 랜딩 (/store, /academy). 순서는 설계 ui-refresh 7.1: 고민 → 기능 → (직원 화면) → 준비 중 → 요금 → FAQ.
 * 로그인 상태면 첫 화면 버튼이 크게 "내 일터로"
 */
export function IndustryLanding({ content }: { content: IndustryContent }) {
  const loggedIn = isLoggedIn();

  // 다른 화면에서 /store#faq처럼 들어오면 그 섹션으로
  useEffect(() => {
    const id = window.location.hash.slice(1);
    if (INDUSTRY_SECTIONS.some((s) => s.section === id)) document.getElementById(id)?.scrollIntoView();
  }, []);

  return (
    // 색 번짐 장식이 화면 밖으로 나가도 가로 스크롤이 생기지 않게 자른다 (clip은 sticky·fixed를 깨지 않는다)
    <div className="min-h-[100dvh] overflow-x-clip font-geist">
      <LandingHeader loggedIn={loggedIn} nav={INDUSTRY_SECTIONS} />
      <OrgTermsProvider type={content.type}>
        <main>
          <section className="relative isolate overflow-hidden px-5 pt-28 pb-12 md:px-8 md:pt-36 md:pb-20">
            <HeroGlow />
            <div className="mx-auto grid max-w-6xl items-center gap-10 md:grid-cols-2">
              <div className="flex flex-col items-center gap-6 text-center md:items-start md:text-left">
                <span className="flex items-center gap-1.5 rounded-full border border-violet-300/60 bg-background/60 px-3 py-1 text-xs font-medium text-violet-700 backdrop-blur">
                  <Sparkles className="h-3.5 w-3.5" /> {content.eyebrow}
                </span>
                <h1 className="text-4xl font-semibold leading-tight tracking-tight sm:text-5xl md:text-6xl">{content.title}</h1>
                <p className="max-w-xl text-base text-muted-foreground sm:text-lg">{content.lead}</p>
                <HeroActions loggedIn={loggedIn} />
                <p className="text-sm text-muted-foreground">베타 기간 무료 · 카드 등록 필요 없음</p>
              </div>
              <LandingArt {...content.hero} eager className="mx-auto w-full max-w-lg" />
            </div>
          </section>

          <KeywordBand keywords={content.keywords} />
          <PainSection pains={content.pains} />
          <FeatureSection id="features" eyebrow="주요 기능" title="이렇게 쓰세요" features={content.features} />
          {content.member && (
            <FeatureSection eyebrow={content.member.eyebrow} title={content.member.title} features={[content.member.feature]} />
          )}
          {content.upcoming.length > 0 && <ComingSoonSection items={content.upcoming} />}
          <PricingSection loggedIn={loggedIn} note={content.pricingNote} />
          <FaqSection faqs={content.faqs} />
          <FinalCta loggedIn={loggedIn} title={content.finalTitle} body={content.finalBody} />
        </main>
      </OrgTermsProvider>
      <LandingFooter loggedIn={loggedIn} nav={INDUSTRY_SECTIONS} />
    </div>
  );
}
