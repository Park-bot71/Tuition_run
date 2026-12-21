import { ArrowUpRight, BookOpenCheck, ClipboardList, FileWarning, UsersRound } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client.js';
import ErrorBanner from '../components/ErrorBanner.jsx';
import LoadingState from '../components/LoadingState.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import { formatDateTime, labelFromEnum } from '../utils/formatters.js';

export default function TeacherDashboard() {
  const [stats, setStats] = useState(null);
  const [recentSubmissions, setRecentSubmissions] = useState([]);
  const [error, setError] = useState(null);
  const [isLoading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    Promise.all([
      api.getTeacherDashboardStats(),
      api.listTeacherSubmissionsPaged({ page: 0, size: 5 })
    ])
      .then(([dashboardStats, submissionPage]) => {
        if (!active) return;
        setStats(dashboardStats);
        setRecentSubmissions(submissionPage?.content ?? []);
      })
      .catch((requestError) => {
        if (active) setError(requestError);
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, []);

  const pendingCount = stats?.pendingCount ?? 0;
  const homeworkPending = stats?.homeworkPending ?? 0;
  const examPending = stats?.examPending ?? 0;
  const punishmentPending = stats?.punishmentPending ?? 0;
  const gradedCount = stats?.gradedCount ?? 0;
  const classNineCount = stats?.classNineStudents ?? 0;
  const classTenCount = stats?.classTenStudents ?? 0;
  const totalStudents = stats?.totalStudents ?? 0;
  const totalSubmissions = stats?.totalSubmissions ?? 0;

  return (
    <section className="page-stack">
      <header className="page-header">
        <div>
          <h1>Teacher Dashboard</h1>
          <p>Review queue, class coverage, and the latest student activity.</p>
        </div>
        <Link className="secondary-button compact" to="/submissions">
          <span>All submissions</span>
          <ArrowUpRight size={17} aria-hidden="true" />
        </Link>
      </header>

      <ErrorBanner error={error} />

      {isLoading ? <LoadingState label="Loading dashboard" /> : null}

      <div className="metric-grid">
        <Link className="metric-tile accent-blue" to="/teacher/submissions/homework">
          <span className="metric-icon"><ClipboardList size={20} aria-hidden="true" /></span>
          <span>Homework Pending</span>
          <strong>{homeworkPending}</strong>
          <small>Open queue</small>
        </Link>
        <Link className="metric-tile accent-amber" to="/teacher/submissions/exam">
          <span className="metric-icon"><BookOpenCheck size={20} aria-hidden="true" /></span>
          <span>Exams Pending</span>
          <strong>{examPending}</strong>
          <small>Needs review</small>
        </Link>
        <Link className="metric-tile accent-red" to="/teacher/submissions/punishment">
          <span className="metric-icon"><FileWarning size={20} aria-hidden="true" /></span>
          <span>Punishment Pending</span>
          <strong>{punishmentPending}</strong>
          <small>Awaiting action</small>
        </Link>
        <Link className="metric-tile" to="/teacher/students">
          <span className="metric-icon"><UsersRound size={20} aria-hidden="true" /></span>
          <span>Students in Class 9</span>
          <strong>{classNineCount}</strong>
          <small>Active roster</small>
        </Link>
        <Link className="metric-tile" to="/teacher/students">
          <span className="metric-icon"><UsersRound size={20} aria-hidden="true" /></span>
          <span>Students in Class 10</span>
          <strong>{classTenCount}</strong>
          <small>Active roster</small>
        </Link>
        <Link className="metric-tile" to="/submissions">
          <span className="metric-icon"><ClipboardList size={20} aria-hidden="true" /></span>
          <span>Total Pending</span>
          <strong>{pendingCount}</strong>
          <small>{gradedCount} graded</small>
        </Link>
      </div>

      <div className="dashboard-grid">
        <section className="surface page-stack">
          <div className="section-heading">
            <div>
              <h2>Recent activity</h2>
              <p>Latest submissions across all classes.</p>
            </div>
          </div>
          <div className="table-list">
            {recentSubmissions.map((submission) => (
              <Link className="list-row submission-row" key={submission.id} state={{ submission }} to={`/submissions/${submission.id}`}>
                <div>
                  <strong>{submission.title}</strong>
                  <span>{submission.studentName || 'Student'} · {labelFromEnum(submission.type)}</span>
                  <span>{formatDateTime(submission.submittedAt)}</span>
                </div>
                <div className="row-meta">
                  <StatusBadge status={submission.status} />
                  <span>{submission.grade || 'No grade'}</span>
                </div>
              </Link>
            ))}
          </div>
        </section>

        <section className="surface page-stack">
          <div className="section-heading">
            <div>
              <h2>Quick statistics</h2>
              <p>Cached snapshot of review progress.</p>
            </div>
          </div>
          <div className="stat-list">
            <div><span>Total students</span><strong>{totalStudents}</strong></div>
            <div><span>Total submissions</span><strong>{totalSubmissions}</strong></div>
            <div><span>Pending review</span><strong>{pendingCount}</strong></div>
            <div><span>Graded work</span><strong>{gradedCount}</strong></div>
          </div>
        </section>
      </div>
    </section>
  );
}
