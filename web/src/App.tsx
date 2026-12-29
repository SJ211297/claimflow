import { useState } from 'react';
import { Link, Navigate, Route, Routes } from 'react-router';

import { useAuth } from './auth';
import { ClaimDetailPage } from './pages/ClaimDetailPage';
import { ClaimListPage } from './pages/ClaimListPage';
import { LoginPage } from './pages/LoginPage';

export function App() {
  const { user, logout } = useAuth();
  const [error, setError] = useState<string | null>(null);

  if (user === undefined) {
    return null;
  }
  if (user === null) {
    return <LoginPage />;
  }
  return (
    <>
      <header className="topbar">
        <Link to="/">ClaimFlow 심사</Link>
        <span>{user.username}</span>
        <button type="button" onClick={() => logout().catch((e: Error) => setError(e.message))}>
          로그아웃
        </button>
      </header>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      {/* 화면을 가리는 것은 안내일 뿐이고, 실제 권한은 서버가 검사한다. */}
      {user.role === 'REVIEWER' ? (
        <Routes>
          <Route path="/" element={<ClaimListPage />} />
          <Route path="/claims/:claimNo" element={<ClaimDetailPage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      ) : (
        <main>
          <h1>심사자 계정이 필요합니다</h1>
          <p>이 화면은 심사자만 쓸 수 있습니다. 로그아웃한 뒤 심사자 계정으로 로그인해 주세요.</p>
        </main>
      )}
    </>
  );
}
