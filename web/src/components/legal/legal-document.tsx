import React from 'react';
import { Link } from 'react-router';
import { BrandLogo } from '@/components/ui/brand-logo';

export interface LegalSection {
  title: string;
  body: React.ReactNode;
}

// 약관·개인정보 처리방침 공통 레이아웃. 가입 화면에서 새 탭으로 열리므로 로그인 없이 보인다
export function LegalDocument({ title, version, effectiveDate, sections }: {
  title: string;
  /** 서버 terms.version과 같은 값 (약관을 개정하면 새 마이그레이션과 함께 바꾼다) */
  version: string;
  effectiveDate: string;
  sections: LegalSection[];
}) {
  return (
    <div className="min-h-[100dvh] font-geist">
      <header className="border-b border-border">
        <div className="mx-auto flex max-w-3xl items-center justify-between px-6 py-4">
          <Link to="/"><BrandLogo /></Link>
        </div>
      </header>
      <main className="mx-auto flex max-w-3xl flex-col gap-6 px-6 py-10">
        <p role="note" className="rounded-2xl bg-amber-500/10 px-4 py-3 text-sm text-amber-700">
          법률 검토 전 초안입니다. 정식 서비스 전에 내용이 바뀔 수 있어요.
        </p>
        <div className="flex flex-col gap-2">
          <h1 className="text-3xl font-semibold tracking-tight">{title}</h1>
          <p className="text-sm text-muted-foreground">버전 {version} · 시행일 {effectiveDate}</p>
        </div>
        {sections.map((section, i) => (
          <section key={section.title} className="flex flex-col gap-2 leading-relaxed">
            <h2 className="text-lg font-semibold">제{i + 1}조 {section.title}</h2>
            <div className="text-[15px] text-foreground/90 [&_li]:ml-5 [&_li]:list-disc">{section.body}</div>
          </section>
        ))}
      </main>
    </div>
  );
}
