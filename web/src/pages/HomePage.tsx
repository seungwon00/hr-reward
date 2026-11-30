import { useState } from 'react';
import { useNavigate } from 'react-router';
import { logout } from '@/api/auth';

// 임시 홈 화면. 매장 선택 화면이 생기면 대체한다
export default function HomePage() {
  const navigate = useNavigate();
  const [loggingOut, setLoggingOut] = useState(false);

  const handleLogout = async () => {
    setLoggingOut(true);
    await logout();
    navigate('/login', { replace: true });
  };

  return (
    <main className="min-h-[100dvh] flex items-center justify-center p-8 font-geist">
      <div className="w-full max-w-md flex flex-col gap-6 text-center">
        <h1 className="text-4xl md:text-5xl font-light tracking-tighter">환영합니다</h1>
        <p className="text-muted-foreground">로그인되었습니다. 매장 선택 화면은 준비 중이에요.</p>
        <button
          type="button"
          onClick={handleLogout}
          disabled={loggingOut}
          className="w-full rounded-2xl bg-primary py-4 font-medium text-primary-foreground hover:bg-primary/90 transition-colors disabled:opacity-60"
        >
          {loggingOut ? '로그아웃 중...' : '로그아웃'}
        </button>
      </div>
    </main>
  );
}
