import { describe, expect, it } from 'vitest';
import { ILLUSTRATIONS } from '@/components/illustrations';
import { EmptyCalendar } from '@/components/illustrations/empty-calendar';
import { SceneAcademy } from '@/components/illustrations/scene-academy';
import { SceneStore } from '@/components/illustrations/scene-store';
import { EmptyState } from '@/components/ui/empty-state';
import { PageHeader } from '@/components/ui/page-header';
import { Section } from '@/components/ui/section';
import { LoadingBlock } from '@/components/ui/skeleton';
import { Stat, StatRow } from '@/components/ui/stat';
import { markup, textOf } from '@/test/markup';

// 공통 페이지 틀 (설계 docs/design/ui-refresh.md 3장·4장)

describe('PageHeader', () => {
  it('머리말(매장 이름)·화면 이름(h1)·한 줄 설명·주요 버튼', () => {
    const html = markup(<PageHeader eyebrow="한빛학원" title="오늘 출석" description="바로 반영돼요." action={<button type="button">추가</button>} />);
    expect(html).toMatch(/<h1[^>]*>오늘 출석<\/h1>/);
    expect(textOf(html)).toBe('한빛학원오늘 출석바로 반영돼요.추가');
    expect(html).toContain('print:hidden');
  });
});

describe('Section', () => {
  it('제목(h2)·설명·보조 동작·본문', () => {
    const html = markup(<Section title="오늘 수업" description="30초마다" action={<button type="button">새로고침</button>}>본문</Section>);
    expect(html).toMatch(/<h2[^>]*>오늘 수업<\/h2>/);
    expect(textOf(html)).toBe('오늘 수업30초마다새로고침본문');
  });
});

describe('EmptyState', () => {
  it('일러스트는 장식(aria-hidden), 제목·설명·다음 행동', () => {
    const html = markup(<EmptyState illustration={EmptyCalendar} title="아직 근무표가 없어요" description="근무를 추가해 보세요."
      action={<a href="/x">근무 추가</a>} />);
    expect(html).toMatch(/<svg[^>]*aria-hidden="true"/);
    expect(textOf(html)).toBe('아직 근무표가 없어요근무를 추가해 보세요.근무 추가');
  });

  it('권한이 없으면 행동 없이 안내만', () => {
    const html = markup(<EmptyState title="아직 학생이 없어요" description="원장님께 등록을 요청하세요." />);
    expect(html).not.toContain('<svg');
    expect(html).not.toContain('<a');
  });
});

describe('Stat', () => {
  it('숫자는 천 단위 쉼표·tabular-nums, 단위는 작게, 이름이 함께 보인다', () => {
    const html = markup(<StatRow label="요약"><Stat label="포인트" value={1200} unit="점" /></StatRow>);
    expect(textOf(html)).toBe('포인트1,200점');
    expect(html).toContain('tabular-nums');
    expect(html).toContain('aria-label="요약"');
    expect(html).toMatch(/<dl[\s\S]*<dt[\s\S]*<dd/);
  });
});

describe('LoadingBlock', () => {
  it('회색 블록은 숨기고 화면 읽기 프로그램에는 "불러오는 중"', () => {
    const html = markup(<LoadingBlock lines={2} />);
    expect(html).toContain('aria-busy="true"');
    expect(textOf(html)).toBe('불러오는 중');
    expect(html).toContain('motion-reduce:animate-none');
  });
});

describe('일러스트 세트 (설계 4장)', () => {
  const sources = import.meta.glob('./../illustrations/*.tsx', { query: '?raw', import: 'default', eager: true }) as Record<string, string>;
  const isScene = (path: string) => /\/scene-[^/]+\.tsx$/.test(path);
  // 앱 빈 화면·태블릿용 그림 (랜딩 장면 scene-*은 따로 본다)
  const drawings = Object.entries(sources).filter(([path]) => !path.endsWith('/illustration.tsx') && !isScene(path));
  const scenes = Object.entries(sources).filter(([path]) => isScene(path));

  it('빈 화면 6개 + 태블릿 2개', () => {
    expect(ILLUSTRATIONS).toHaveLength(8);
    expect(drawings).toHaveLength(8);
  });

  it('파일 1개 4KB 이하', () => {
    for (const [path, source] of drawings) {
      expect(new TextEncoder().encode(source).length, path).toBeLessThanOrEqual(4096);
    }
  });

  it('랜딩 장면 그림 2개: 1개 8KB 이하, 사람·얼굴 없이(원·눈 표현 없음) 선 1.5px', () => {
    expect(scenes.map(([path]) => path.split('/').pop())).toEqual(['scene-academy.tsx', 'scene-store.tsx']);
    for (const [path, source] of scenes) {
      expect(new TextEncoder().encode(source).length, path).toBeLessThanOrEqual(8 * 1024);
      expect(source, path).toContain('strokeWidth={1.5}');
      expect(source, path).toContain('il-scene');
      expect(source, path).not.toMatch(/gradient|filter|feGaussianBlur|drop-shadow/i);
    }
    for (const Scene of [SceneStore, SceneAcademy]) {
      expect(markup(<Scene />)).toContain('aria-hidden="true"');
    }
  });

  it('색을 직접 쓰지 않는다: 선은 currentColor, 면은 CSS 변수 클래스(il-*)', () => {
    for (const [path, source] of Object.entries(sources)) {
      expect(source, path).not.toMatch(/#[0-9a-fA-F]{3,8}\b/);
      expect(source, path).not.toMatch(/(fill|stroke)="(?!none|currentColor)[^"{]+"/);
      expect(source, path).not.toMatch(/rgb\(|hsl\(|oklch\(/);
    }
  });

  it('기본은 장식용(aria-hidden), label을 넘기면 의미 있는 그림(role="img")', () => {
    for (const { name, Component } of ILLUSTRATIONS) {
      const decorative = markup(<Component />);
      expect(decorative, name).toContain('aria-hidden="true"');
      expect(decorative, name).toContain('focusable="false"');
      expect(decorative, name).not.toContain('role="img"');

      const meaningful = markup(<Component label="등원 완료" />);
      expect(meaningful, name).toContain('role="img"');
      expect(meaningful, name).toContain('aria-label="등원 완료"');
      expect(meaningful, name).not.toContain('aria-hidden');
    }
  });
});
