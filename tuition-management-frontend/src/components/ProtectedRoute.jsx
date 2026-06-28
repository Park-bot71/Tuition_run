import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';

export default function ProtectedRoute({ roles }) {
  const { user, isAuthenticated, isCheckingSession } = useAuth();
  const location = useLocation();

  if (isCheckingSession) {
    return <div className="screen-loader">Checking session</div>;
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  if (roles?.length && !roles.includes(user?.role)) {
    const fallback = user?.role === 'TEACHER' ? '/teacher' : '/student';
    return <Navigate to={fallback} replace />;
  }

  return <Outlet />;
}
