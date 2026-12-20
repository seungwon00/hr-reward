import { useEffect } from 'react';
import { isLoggedIn } from '@/api/auth';
import type { StoreType } from '@/api/store';
import {
  ComingSoonSection, FaqSection, type Feature, FeatureSection, FinalCta, HeroActions, HeroTitle, KeywordBand, LandingFooter,
  type Pain, PainSection, PricingSection,
} from '@/components/landing/landing-blocks';
import { LandingHeader } from '@/components/landing/landing-header';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';
import { INDUSTRY_SECTIONS } from '@/lib/landing';

export interface IndustryContent {
  type: StoreType;
  /** 히어로 위 작은 글자 ("알바 매장용") */
  eyebrow: string;
  /** 제목: 가는 줄 + 굵은 줄 */
  title: { light: string; strong: string };
  lead: string;
  /** 첫 화면 오른쪽의 움직이는 예시 화면 (eager로 그린다) */
  hero: React.ReactNode;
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

          <KeywordBand keywords={content.keywords} />
          <PainSection pains={content.pains} />
          <FeatureSection id="features" eyebrow="주요 기능" title="이렇게 쓰세요" features={content.features} />
          {content.member && (
            <FeatureSection eyebrow={content.member.eyebrow} title={content.member.title} features={[content.member.feature]}
              start={content.features.length + 1} />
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
