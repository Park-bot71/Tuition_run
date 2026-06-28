import { Filter, Search } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import EmptyState from '../components/EmptyState.jsx';
import ErrorBanner from '../components/ErrorBanner.jsx';
import LoadingState from '../components/LoadingState.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import { formatDateTime, labelFromEnum } from '../utils/formatters.js';

export default function SubmissionListPage({ fixedType = '' }) {
  const { user } = useAuth();
  const [submissions, setSubmissions] = useState([]);
  const [filters, setFilters] = useState({ classLevel: '', type: fixedType });
  const [error, setError] = useState(null);
  const [isLoading, setLoading] = useState(true);

  useEffect(() => {
    const nextFilters = { classLevel: '', type: fixedType };
    setFilters(nextFilters);
    loadSubmissions(nextFilters);
  }, [user?.role, fixedType]);

  async function loadSubmissions(nextFilters = filters) {
    setError(null);
    setLoading(true);
    try {
      const data =
        user?.role === 'TEACHER'
          ? await api.listTeacherSubmissions(nextFilters)
          : await api.listOwnSubmissions();
      setSubmissions(data);
    } catch (requestError) {
      setError(requestError);
    } finally {
      setLoading(false);
    }
  }

  function updateFilter(event) {
    const nextFilters = { ...filters, [event.target.name]: event.target.value };
    setFilters(nextFilters);
    loadSubmissions(nextFilters);
  }

  return (
    <section className="page-stack">
      <header className="page-header">
        <div>
          <h1>
            {user?.role === 'TEACHER' && fixedType
              ? `${labelFromEnum(fixedType)} Submission Dashboard`
              : user?.role === 'TEACHER'
                ? 'Submission Review'
                : 'My Submissions'}
          </h1>
          <p>
            {user?.role === 'TEACHER'
              ? 'Open a submission to grade it and leave comments'
              : 'Track uploaded work and grades'}
          </p>
        </div>
      </header>

      <ErrorBanner error={error} />

      {user?.role === 'TEACHER' ? (
        <div className="toolbar surface slim">
          <Filter size={18} aria-hidden="true" />
          <select aria-label="Filter by class" name="classLevel" onChange={updateFilter} value={filters.classLevel}>
            <option value="">All classes</option>
            <option value="CLASS_9">Class 9</option>
            <option value="CLASS_10">Class 10</option>
          </select>
          {!fixedType ? (
            <select aria-label="Filter by type" name="type" onChange={updateFilter} value={filters.type}>
              <option value="">All types</option>
              <option value="HOMEWORK">Homework</option>
              <option value="EXAM">Exam</option>
              <option value="PUNISHMENT">Punishment</option>
            </select>
          ) : null}
          <Search size={18} aria-hidden="true" />
        </div>
      ) : null}

      <div className="surface">
        {isLoading ? (
          <LoadingState label="Loading submissions" />
        ) : submissions.length === 0 ? (
          <EmptyState title="No submissions found" />
        ) : (
          <div className="table-list">
            {submissions.map((submission) => (
              <Link
                className="list-row submission-row"
                key={submission.id}
                state={{ submission }}
                to={`/submissions/${submission.id}`}
              >
                <div>
                  <strong>{submission.title}</strong>
                  <span>
                    {labelFromEnum(submission.type)}
                    {submission.studentName ? ` · ${submission.studentName}` : ''}
                  </span>
                  <span>{formatDateTime(submission.submittedAt)}</span>
                </div>
                <div className="row-meta">
                  {submission.classLevel ? <span>{labelFromEnum(submission.classLevel)}</span> : null}
                  <StatusBadge status={submission.status} />
                  <span>{submission.grade || 'No grade'}</span>
                </div>
              </Link>
            ))}
          </div>
        )}
      </div>
    </section>
  );
}
