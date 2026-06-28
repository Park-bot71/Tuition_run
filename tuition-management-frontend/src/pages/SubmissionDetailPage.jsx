import { CheckCircle2, Download, FileText, FileUp, MessageSquarePlus, Save } from 'lucide-react';
import { useEffect, useMemo, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { api } from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import EmptyState from '../components/EmptyState.jsx';
import ErrorBanner from '../components/ErrorBanner.jsx';
import LoadingState from '../components/LoadingState.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import SuccessBanner from '../components/SuccessBanner.jsx';
import { formatDateTime, labelFromEnum } from '../utils/formatters.js';

export default function SubmissionDetailPage() {
  const { submissionId } = useParams();
  const { state } = useLocation();
  const { user } = useAuth();
  const [submission, setSubmission] = useState(state?.submission ?? null);
  const [remark, setRemark] = useState('');
  const [grade, setGrade] = useState('');
  const [responseFile, setResponseFile] = useState(null);
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(null);
  const [isLoading, setLoading] = useState(!state?.submission);
  const [isBusy, setBusy] = useState(false);

  const isTeacher = user?.role === 'TEACHER';

  useEffect(() => {
    loadSubmission();
  }, [submissionId, isTeacher]);

  async function loadSubmission() {
    setError(null);
    setLoading(true);
    try {
      if (isTeacher) {
        const data = await api.getTeacherSubmission(submissionId);
        setSubmission(data);
        setGrade(data.grade ?? '');
        return;
      }

      const ownSubmissions = await api.listOwnSubmissions();
      const ownSubmission = ownSubmissions.find((item) => String(item.id) === String(submissionId));
      setSubmission(ownSubmission ?? null);
    } catch (requestError) {
      setError(requestError);
    } finally {
      setLoading(false);
    }
  }

  const remarks = useMemo(() => submission?.remarks ?? [], [submission]);
  const responseFiles = useMemo(() => submission?.responseFiles ?? [], [submission]);

  async function runTeacherAction(action, successMessage) {
    setBusy(true);
    setError(null);
    setSuccess(null);
    try {
      await action();
      await loadSubmission();
      setSuccess(successMessage);
    } catch (requestError) {
      setError(requestError);
    } finally {
      setBusy(false);
    }
  }

  function handleRemark(event) {
    event.preventDefault();
    runTeacherAction(async () => {
      await api.addRemark(submissionId, { message: remark });
      setRemark('');
    }, 'Remark added.');
  }

  function handleGrade(event) {
    event.preventDefault();
    runTeacherAction(() => api.assignGrade(submissionId, { grade }), 'Grade saved.');
  }

  function handleResponseFile(event) {
    event.preventDefault();
    if (!responseFile) {
      setError(new Error('Choose a response file'));
      return;
    }

    runTeacherAction(async () => {
      const formData = new FormData();
      formData.append('file', responseFile);
      await api.uploadResponseFile(submissionId, formData);
      setResponseFile(null);
      event.target.reset();
    }, 'Response file uploaded.');
  }

  if (isLoading && !submission) {
    return (
      <section className="page-stack">
        <LoadingState label="Loading submission" />
      </section>
    );
  }

  if (!submission && !error) {
    return (
      <section className="page-stack">
        <EmptyState title="Submission not found" />
      </section>
    );
  }

  return (
    <section className="page-stack">
      <header className="page-header">
        <div>
          <h1>{submission?.title ?? 'Submission detail'}</h1>
          <p>{submission ? `${labelFromEnum(submission.type)} · ${formatDateTime(submission.submittedAt)}` : ''}</p>
        </div>
        {submission?.status ? <StatusBadge status={submission.status} /> : null}
      </header>

      <ErrorBanner error={error} />
      <SuccessBanner message={success} />

      {submission ? (
        <div className="detail-grid">
          <section className="surface page-stack detail-primary">
            <div className="section-heading">
              <div>
                <h2>Submission file</h2>
                <p>{submission.originalFilename || 'Uploaded document'}</p>
              </div>
              <FileText size={22} aria-hidden="true" />
            </div>
            <a className="pdf-preview" href={submission.fileUrl} rel="noreferrer" target="_blank">
              <FileText size={36} aria-hidden="true" />
              <div>
                <strong>Open submitted file</strong>
                <span>View or download the original PDF</span>
              </div>
            </a>
            <dl className="detail-list">
              <div>
                <dt>Student</dt>
                <dd>{submission.studentName ?? user?.fullName}</dd>
              </div>
              <div>
                <dt>Class</dt>
                <dd>{labelFromEnum(submission.classLevel ?? user?.classLevel)}</dd>
              </div>
              <div>
                <dt>Grade</dt>
                <dd className="grade-value">{submission.grade || 'No grade'}</dd>
              </div>
              <div>
                <dt>Reviewed</dt>
                <dd>{formatDateTime(submission.reviewedAt)}</dd>
              </div>
            </dl>
            <a className="secondary-button" href={submission.fileUrl} rel="noreferrer" target="_blank">
              <Download size={17} aria-hidden="true" />
              <span>Download file</span>
            </a>
          </section>

          {isTeacher ? (
            <section className="surface page-stack">
              <h2>Review</h2>
              <form className="inline-form" onSubmit={handleGrade}>
                <input
                  aria-label="Grade"
                  onChange={(event) => setGrade(event.target.value)}
                  placeholder="Grade"
                  required
                  value={grade}
                />
                <button className="primary-button compact" disabled={isBusy} type="submit">
                  <Save size={17} aria-hidden="true" />
                  <span>Save</span>
                </button>
              </form>
              <form className="form-grid" onSubmit={handleRemark}>
                <label>
                  <span>Remark</span>
                  <textarea onChange={(event) => setRemark(event.target.value)} required rows="4" value={remark} />
                </label>
                <button className="secondary-button" disabled={isBusy} type="submit">
                  <MessageSquarePlus size={17} aria-hidden="true" />
                  <span>Add remark</span>
                </button>
              </form>
              <form className="form-grid" onSubmit={handleResponseFile}>
                <label>
                  <span>Response file</span>
                  <input onChange={(event) => setResponseFile(event.target.files?.[0] ?? null)} type="file" />
                </label>
                <button className="secondary-button" disabled={isBusy} type="submit">
                  <FileUp size={17} aria-hidden="true" />
                  <span>Upload reply</span>
                </button>
              </form>
              <button
                className="secondary-button"
                disabled={isBusy}
                onClick={() => runTeacherAction(() => api.markReviewed(submissionId), 'Submission marked reviewed.')}
                type="button"
              >
                <CheckCircle2 size={17} aria-hidden="true" />
                <span>Mark reviewed</span>
              </button>
            </section>
          ) : null}
        </div>
      ) : null}

      <section className="surface page-stack">
        <div className="section-heading">
          <div>
            <h2>Remarks</h2>
            <p>Feedback and correction notes.</p>
          </div>
        </div>
        {remarks.length === 0 ? (
          <EmptyState title="No remarks yet" />
        ) : (
          <div className="note-list">
            {remarks.map((item) => (
              <article className="note" key={item.id}>
                <strong>{item.teacherName}</strong>
                <p>{item.message}</p>
                <span>{formatDateTime(item.createdAt)}</span>
              </article>
            ))}
          </div>
        )}
      </section>

      {responseFiles.length ? (
        <section className="surface page-stack">
          <div className="section-heading">
            <div>
              <h2>Teacher files</h2>
              <p>Response documents uploaded by your teacher.</p>
            </div>
          </div>
          <div className="file-card-grid">
            {responseFiles.map((file) => (
              <a className="file-card" href={file.fileUrl} key={file.id} rel="noreferrer" target="_blank">
                <Download size={18} aria-hidden="true" />
                <div>
                  <strong>{file.originalFilename || file.originalFileName}</strong>
                  <span>{formatDateTime(file.uploadedAt)}</span>
                </div>
              </a>
            ))}
          </div>
        </section>
      ) : null}

      <Link className="text-link" to="/submissions">Back to submissions</Link>
    </section>
  );
}
