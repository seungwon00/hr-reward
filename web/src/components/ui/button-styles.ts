// 로그인 이후 화면 버튼 스타일. 로그인 화면과 같은 톤(rounded-2xl)을 쓴다
export const buttonStyles = {
  primary:
    'rounded-2xl bg-primary px-5 py-3 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60',
  // 목록 안의 주요 동작(승인 등)
  primarySmall:
    'rounded-2xl bg-primary px-4 py-2 text-sm font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60',
  secondary:
    'rounded-2xl border border-border px-4 py-2 text-sm font-medium hover:bg-foreground/5 transition-colors disabled:opacity-60',
  danger:
    'rounded-2xl border border-destructive/30 px-4 py-2 text-sm font-medium text-destructive hover:bg-destructive/10 transition-colors disabled:opacity-60',
};
