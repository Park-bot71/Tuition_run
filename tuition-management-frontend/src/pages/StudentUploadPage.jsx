import { FileText, Upload } from 'lucide-react';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api/client.js';
import ErrorBanner from '../components/ErrorBanner.jsx';

export default function StudentUploadPage() {
  const navigate = useNavigate();
  const [title, setTitle] = useState('');
  const [type, setType] = useState('homework');
  const [file, setFile] = useState(null);
  const [error, setError] = useState(null);
  const [isUploading, setUploading] = useState(false);
  const [isDragging, setDragging] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    setError(null);

    if (!file) {
      setError(new Error('Choose a PDF file'));
      return;
    }

    const formData = new FormData();
    formData.append('title', title);
    formData.append('type', type);
    formData.append('file', file);

    setUploading(true);
    try {
      const submission = await api.uploadSubmission(formData);
      navigate(`/submissions/${submission.id}`, { state: { submission } });
    } catch (requestError) {
      setError(requestError);
    } finally {
      setUploading(false);
    }
  }

  function handleDrop(event) {
    event.preventDefault();
    setDragging(false);
    const nextFile = event.dataTransfer.files?.[0];
    if (nextFile) setFile(nextFile);
  }

  return (
    <section className="page-stack narrow-page">
      <header className="page-header">
        <div>
          <h1>Upload Submission</h1>
          <p>Send homework, exam work, or punishment writing as a PDF.</p>
        </div>
      </header>

      <ErrorBanner error={error} />

      <form className="surface form-grid upload-card" onSubmit={handleSubmit}>
        <label>
          <span>Title</span>
          <input onChange={(event) => setTitle(event.target.value)} placeholder="Example: Algebra worksheet" required value={title} />
        </label>

        <label>
          <span>Submission type</span>
          <select onChange={(event) => setType(event.target.value)} value={type}>
            <option value="homework">Homework</option>
            <option value="exam">Exam</option>
            <option value="punishment">Punishment</option>
          </select>
        </label>

        <label>
          <span>PDF file</span>
          <div
            className={`dropzone ${isDragging ? 'dragging' : ''}`}
            onDragEnter={(event) => {
              event.preventDefault();
              setDragging(true);
            }}
            onDragOver={(event) => event.preventDefault()}
            onDragLeave={() => setDragging(false)}
            onDrop={handleDrop}
          >
            <FileText size={28} aria-hidden="true" />
            <strong>{file ? file.name : 'Drop your PDF here'}</strong>
            <p>{file ? `${Math.round(file.size / 1024)} KB selected` : 'or choose a file from your device'}</p>
            <input
              accept="application/pdf,.pdf"
              onChange={(event) => setFile(event.target.files?.[0] ?? null)}
              required
              type="file"
            />
          </div>
        </label>

        {isUploading ? (
          <div className="upload-progress" aria-live="polite">
            <span />
            <strong>Uploading file</strong>
          </div>
        ) : null}

        <button className="primary-button" disabled={isUploading} type="submit">
          <Upload size={18} aria-hidden="true" />
          <span>{isUploading ? 'Uploading' : 'Upload'}</span>
        </button>
      </form>
    </section>
  );
}
