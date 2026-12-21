import { BookOpenCheck, Download, FilePlus2, MessageSquareText } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client.js';
import EmptyState from '../components/EmptyState.jsx';
import ErrorBanner from '../components/ErrorBanner.jsx';
import LoadingState from '../components/LoadingState.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import { formatDateTime, labelFromEnum } from '../utils/formatters.js';

export default function StudentDashboard() {
  const [submissions, setSubmissions] = useState([]);
  const [remarks, setRemarks] = useState([]);
  const [graded, setGraded] = useState([]);
  const [summary, setSummary] = useState(null);
  const [error, setError] = useState(null);
  const [isLoading, setLoading] = useState(true);
  const responseFiles = submissions.flatMap((submission) =>
    (submission.responseFiles ?? []).map((file) => ({ ...file, submissionTitle: submission.title }))
  );

  useEffect(() => {
    let active = true;
    Promise.all([
      api.getStudentDashboardSummary(),
      api.listOwnSubmissions(),
      api.listRecentRemarks(),
      api.listGradedSubmissions()
    ])
      .then(([dashboardSummary, ownSubmissions, recentRemarks, gradedSubmissions]) => {
        if (!active) return;
        setSummary(dashboardSummary);
        setSubmissions(ownSubmissions);
        setRemarks(recentRemarks);
        setGraded(gradedSubmissions);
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

  return (
    <section className="page-stack">
      <header className="page-header">
        <div>
          <h1>Student Dashboard</h1>
          <p>Your submissions, grades, teacher remarks, and response files.</p>
        </div>
        <Link className="primary-button compact" to="/student/upload">
          <FilePlus2 size={18} aria-hidden="true" />
          <span>Upload</span>
        </Link>
      </header>

      <ErrorBanner error={error} />

      {isLoading ? <LoadingState label="Loading dashboard" /> : null}

      <div className="metric-grid">
        <Link className="metric-tile" to="/submissions">
          <span className="metric-icon"><BookOpenCheck size={20} aria-hidden="true" /></span>
          <span>Submitted files</span>
          <strong>{summary?.totalSubmissions ?? submissions.length}</strong>
          <small>All work</small>
        </Link>
        <Link className="metric-tile" to="/submissions">
          <span className="metric-icon"><BookOpenCheck size={20} aria-hidden="true" /></span>
          <span>Graded</span>
          <strong>{summary?.gradedSubmissions ?? graded.length}</strong>
          <small>Reviewed work</small>
        </Link>
        <Link className="metric-tile" to="/student/remarks">
          <span className="metric-icon"><MessageSquareText size={20} aria-hidden="true" /></span>
          <span>Recent remarks</span>
          <strong>{summary?.recentRemarksCount ?? remarks.length}</strong>
          <small>Last 10 days</small>
        </Link>
      </div>

      <div className="dashboard-grid">
        <section className="surface page-stack">
          <div className="section-heading">
            <div>
              <h2>Submission history</h2>
              <p>Recent uploads and review status.</p>
            </div>
            <Link className="text-link" to="/submissions">View all</Link>
          </div>
          <div className="timeline-list">
            {submissions.slice(0, 5).map((submission) => (
              <Link className="timeline-item" key={submission.id} state={{ submission }} to={`/submissions/${submission.id}`}>
                <span aria-hidden="true" />
                <div>
                  <strong>{submission.title}</strong>
                  <p>{labelFromEnum(submission.type)} · {formatDateTime(submission.submittedAt)}</p>
                </div>
                <StatusBadge status={submission.status} />
              </Link>
            ))}
          </div>
        </section>

        <section className="surface page-stack">
          <div className="section-heading">
            <div>
              <h2>Teacher remarks</h2>
              <p>Recent feedback from your teacher.</p>
            </div>
          </div>
          {remarks.length === 0 ? (
            <EmptyState title="No remarks yet" />
          ) : (
            <div className="note-list">
              {remarks.slice(0, 3).map((remark) => (
              <article className="note conversation-card" key={remark.id}>
                <strong>{remark.teacherName}</strong>
                <p>{remark.message}</p>
                <div className="note-footer">
                  <Link to={`/submissions/${remark.submissionId}`}>{remark.submissionTitle}</Link>
                  <span>{formatDateTime(remark.createdAt)}</span>
                </div>
              </article>
              ))}
            </div>
          )}
        </section>
      </div>

      <section className="surface page-stack">
        <div className="section-heading">
          <div>
            <h2>Teacher response files</h2>
            <p>Download documents your teacher has attached to reviewed submissions.</p>
          </div>
        </div>
        {responseFiles.length === 0 ? (
          <EmptyState title="No teacher files yet" />
        ) : (
          <div className="file-card-grid">
            {responseFiles.map((file) => (
              <a className="file-card" href={file.fileUrl} key={file.id} rel="noreferrer" target="_blank">
                <Download size={18} aria-hidden="true" />
                <div>
                  <strong>{file.originalFilename || file.originalFileName}</strong>
                  <span>{file.submissionTitle} · {formatDateTime(file.uploadedAt)}</span>
                </div>
              </a>
            ))}
          </div>
        )}
      </section>
    </section>
  );
}
