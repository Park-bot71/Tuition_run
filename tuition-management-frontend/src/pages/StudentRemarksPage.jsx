import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client.js';
import EmptyState from '../components/EmptyState.jsx';
import ErrorBanner from '../components/ErrorBanner.jsx';
import LoadingState from '../components/LoadingState.jsx';
import { formatDateTime } from '../utils/formatters.js';

export default function StudentRemarksPage() {
  const [remarks, setRemarks] = useState([]);
  const [error, setError] = useState(null);
  const [isLoading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    api
      .listRecentRemarks()
      .then((data) => {
        if (active) setRemarks(data);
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
          <h1>Recent Remarks</h1>
          <p>Teacher comments from the last 10 days</p>
        </div>
      </header>

      <ErrorBanner error={error} />

      <section className="surface">
        {isLoading ? (
          <LoadingState label="Loading remarks" />
        ) : remarks.length === 0 ? (
          <EmptyState title="No recent remarks" />
        ) : (
          <div className="note-list">
            {remarks.map((remark) => (
              <article className="note" key={remark.id}>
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
    </section>
  );
}
