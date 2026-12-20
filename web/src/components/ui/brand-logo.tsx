import { Link } from 'react-router';
import { Store } from 'lucide-react';

/** HR Reward 로고. 랜딩·로그인·회원가입에서 쓰고, 누르면 랜딩(/)으로 간다. plain: 그라데이션 없는 단색 (랜딩) */
export const BrandLogo = ({ className = '', plain = false }: { className?: string; plain?: boolean }) => (
  <Link to="/" aria-label="HR Reward 홈" className={`flex items-center gap-2 font-semibold ${className}`}>
    <span className={`flex h-8 w-8 items-center justify-center rounded-lg ${plain
      ? 'bg-foreground text-background' : 'bg-gradient-to-br from-violet-600 to-sky-400 text-white'}`}>
      <Store className="h-4 w-4" />
    </span>
    HR Reward
  </Link>
);
