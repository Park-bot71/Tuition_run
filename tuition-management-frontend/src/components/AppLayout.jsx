import {
  Bell,
  BookOpenCheck,
  ClipboardList,
  FileWarning,
  FilePlus2,
  GraduationCap,
  LogOut,
  MessageSquareText,
  PanelLeft,
  UsersRound
} from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { api } from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';

const teacherLinks = [
  { to: '/teacher', label: 'Dashboard', icon: PanelLeft },
  { to: '/teacher/students', label: 'Students', icon: UsersRound },
  { to: '/teacher/submissions/homework', label: 'Homework', icon: ClipboardList },
  { to: '/teacher/submissions/exam', label: 'Exams', icon: BookOpenCheck },
  { to: '/teacher/submissions/punishment', label: 'Punishment', icon: FileWarning },
  { to: '/notifications', label: 'Notifications', icon: Bell, showBadge: true }
];

const studentLinks = [
  { to: '/student', label: 'Dashboard', icon: PanelLeft },
  { to: '/student/upload', label: 'Upload', icon: FilePlus2 },
  { to: '/submissions', label: 'My Work', icon: BookOpenCheck },
  { to: '/student/remarks', label: 'Remarks', icon: MessageSquareText },
  { to: '/notifications', label: 'Notifications', icon: Bell, showBadge: true }
];

export default function AppLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [unreadCount, setUnreadCount] = useState(0);
  const links = user?.role === 'TEACHER' ? teacherLinks : studentLinks;

  const fetchUnreadCount = useCallback(async () => {
    try {
      const data = await api.getUnreadNotificationCount();
      setUnreadCount(Number(data?.unreadCount ?? 0));
    } catch {
      // Non-blocking badge refresh
    }
  }, []);

  useEffect(() => {
    fetchUnreadCount();
    const interval = window.setInterval(fetchUnreadCount, 15000);
    const handler = () => fetchUnreadCount();
    window.addEventListener('tuition:notifications-updated', handler);
    return () => {
      window.clearInterval(interval);
      window.removeEventListener('tuition:notifications-updated', handler);
    };
  }, [fetchUnreadCount]);

  async function handleLogout() {
    await logout();
    navigate('/login', { replace: true });
  }

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="sidebar-header">
          <div className="brand-block">
            <div className="brand-mark">
              <GraduationCap size={24} aria-hidden="true" />
            </div>
            <div>
              <strong>Tuition Desk</strong>
              <span>{user?.role === 'TEACHER' ? 'Teacher Workspace' : 'Student Portal'}</span>
            </div>
          </div>
          <button type="button" className="icon-button mobile-logout" onClick={handleLogout} aria-label="Log out" title="Log out">
            <LogOut size={18} aria-hidden="true" />
          </button>
        </div>

        <nav className="nav-list" aria-label="Primary">
          {links.map(({ to, label, icon: Icon, showBadge }) => (
            <NavLink key={to} to={to} end={to === '/teacher' || to === '/student'}>
              <Icon size={18} aria-hidden="true" />
              <span>{label}</span>
              {showBadge && unreadCount > 0 ? (
                <span className="nav-badge" aria-label={`${unreadCount} unread notifications`}>
                  {unreadCount > 99 ? '99+' : unreadCount}
                </span>
              ) : null}
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-user">
          <div className="user-avatar" aria-hidden="true">
            <GraduationCap size={24} aria-hidden="true" />
          </div>
          <div>
            <strong>{user?.fullName}</strong>
            <span>{user?.email}</span>
          </div>
          <button type="button" className="icon-button" onClick={handleLogout} aria-label="Log out" title="Log out">
            <LogOut size={18} aria-hidden="true" />
          </button>
        </div>
      </aside>

      <main className="main-panel">
        <Outlet />
      </main>
    </div>
  );
}
