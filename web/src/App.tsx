import { useState } from 'react';
import { Link, Navigate, Route, Routes } from 'react-router';

import { useAuth } from './auth';
import { ClaimDetailPage } from './pages/ClaimDetailPage';
import { ClaimListPage } from './pages/ClaimListPage';
import { AgentPage } from './pages/customer/AgentPage';
import { MyClaimPage } from './pages/customer/MyClaimPage';
import { MyClaimsPage } from './pages/customer/MyClaimsPage';
import { NewClaimPage } from './pages/customer/NewClaimPage';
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
        <Link to="/">{user.role === 'REVIEWER' ? 'ClaimFlow 심사' : 'ClaimFlow'}</Link>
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
      {user.role === 'CUSTOMER' && (
        <Routes>
          <Route path="/" element={<MyClaimsPage />} />
          <Route path="/new" element={<NewClaimPage />} />
          <Route path="/agent" element={<AgentPage />} />
          <Route path="/claims/:claimNo" element={<MyClaimPage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      )}
      {user.role === 'REVIEWER' && (
        <Routes>
          <Route path="/" element={<ClaimListPage />} />
          <Route path="/claims/:claimNo" element={<ClaimDetailPage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      )}
      {user.role === 'ADMIN' && (
        <main>
          <h1>관리자용 화면은 없습니다</h1>
          <p>로그아웃한 뒤 고객이나 심사자 계정으로 로그인해 주세요.</p>
        </main>
      )}
    </>
  );
}
