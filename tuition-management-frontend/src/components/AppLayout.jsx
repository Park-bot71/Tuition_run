import {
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
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';

const teacherLinks = [
  { to: '/teacher', label: 'Dashboard', icon: PanelLeft },
  { to: '/teacher/students', label: 'Students', icon: UsersRound },
  { to: '/teacher/submissions/homework', label: 'Homework', icon: ClipboardList },
  { to: '/teacher/submissions/exam', label: 'Exams', icon: BookOpenCheck },
  { to: '/teacher/submissions/punishment', label: 'Punishment', icon: FileWarning }
];

const studentLinks = [
  { to: '/student', label: 'Dashboard', icon: PanelLeft },
  { to: '/student/upload', label: 'Upload', icon: FilePlus2 },
  { to: '/submissions', label: 'My Work', icon: BookOpenCheck },
  { to: '/student/remarks', label: 'Remarks', icon: MessageSquareText }
];

export default function AppLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const links = user?.role === 'TEACHER' ? teacherLinks : studentLinks;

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
          {links.map(({ to, label, icon: Icon }) => (
            <NavLink key={to} to={to} end={to === '/teacher' || to === '/student'}>
              <Icon size={18} aria-hidden="true" />
              <span>{label}</span>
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
