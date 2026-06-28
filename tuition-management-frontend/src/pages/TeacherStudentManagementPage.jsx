import { Plus, Search, Trash2 } from 'lucide-react';
import { useEffect, useState } from 'react';
import { api } from '../api/client.js';
import EmptyState from '../components/EmptyState.jsx';
import ErrorBanner from '../components/ErrorBanner.jsx';
import LoadingState from '../components/LoadingState.jsx';
import SuccessBanner from '../components/SuccessBanner.jsx';
import { labelFromEnum } from '../utils/formatters.js';

const emptyForm = {
  fullName: '',
  email: '',
  password: '',
  classLevel: 'CLASS_9',
  rollNumber: '',
  guardianPhone: ''
};

export default function TeacherStudentManagementPage() {
  const [classLevel, setClassLevel] = useState('CLASS_9');
  const [students, setStudents] = useState([]);
  const [form, setForm] = useState(emptyForm);
  const [search, setSearch] = useState('');
  const [error, setError] = useState(null);
  const [success, setSuccess] = useState(null);
  const [isLoading, setLoading] = useState(true);
  const [isSaving, setSaving] = useState(false);

  useEffect(() => {
    loadStudents(classLevel);
  }, [classLevel]);

  async function loadStudents(nextClassLevel) {
    setError(null);
    setLoading(true);
    try {
      const data = await api.listClassStudents(nextClassLevel);
      setStudents(data);
    } catch (requestError) {
      setError(requestError);
    } finally {
      setLoading(false);
    }
  }

  function updateField(event) {
    setForm((current) => ({ ...current, [event.target.name]: event.target.value }));
  }

  async function handleCreate(event) {
    event.preventDefault();
    setSaving(true);
    setError(null);
    setSuccess(null);

    try {
      await api.createStudent(form);
      setForm({ ...emptyForm, classLevel });
      await loadStudents(classLevel);
      setSuccess('Student account created.');
    } catch (requestError) {
      setError(requestError);
    } finally {
      setSaving(false);
    }
  }

  async function handleSearch(event) {
    event.preventDefault();
    if (search.trim().length < 2) {
      await loadStudents(classLevel);
      return;
    }

    setError(null);
    setSuccess(null);
    setLoading(true);
    try {
      setStudents(await api.searchStudents(search.trim()));
    } catch (requestError) {
      setError(requestError);
    } finally {
      setLoading(false);
    }
  }

  async function handleRemove(studentId) {
    setError(null);
    setSuccess(null);
    try {
      await api.removeStudent(studentId);
      setStudents((current) => current.filter((student) => student.id !== studentId));
      setSuccess('Student removed.');
    } catch (requestError) {
      setError(requestError);
    }
  }

  return (
    <section className="page-stack">
      <header className="page-header">
        <div>
          <h1>Student Management</h1>
          <p>Add students and check today’s submission status</p>
        </div>
      </header>

      <ErrorBanner error={error} />
      <SuccessBanner message={success} />

      <div className="two-column">
        <form className="surface form-grid" onSubmit={handleCreate}>
          <h2>Add student</h2>
          <label>
            <span>Full name</span>
            <input name="fullName" onChange={updateField} required value={form.fullName} />
          </label>
          <label>
            <span>Email</span>
            <input name="email" onChange={updateField} required type="email" value={form.email} />
          </label>
          <label>
            <span>Temporary password</span>
            <input name="password" onChange={updateField} required type="password" value={form.password} />
          </label>
          <label>
            <span>Class</span>
            <select name="classLevel" onChange={updateField} value={form.classLevel}>
              <option value="CLASS_9">Class 9</option>
              <option value="CLASS_10">Class 10</option>
            </select>
          </label>
          <label>
            <span>Roll number</span>
            <input name="rollNumber" onChange={updateField} value={form.rollNumber} />
          </label>
          <label>
            <span>Guardian phone</span>
            <input name="guardianPhone" onChange={updateField} value={form.guardianPhone} />
          </label>
          <button className="primary-button" disabled={isSaving} type="submit">
            <Plus size={18} aria-hidden="true" />
            <span>{isSaving ? 'Adding' : 'Add student'}</span>
          </button>
        </form>

        <div className="surface page-stack">
          <div className="toolbar">
            <div className="segmented">
              <button
                className={classLevel === 'CLASS_9' ? 'active' : ''}
                onClick={() => setClassLevel('CLASS_9')}
                type="button"
              >
                Class 9
              </button>
              <button
                className={classLevel === 'CLASS_10' ? 'active' : ''}
                onClick={() => setClassLevel('CLASS_10')}
                type="button"
              >
                Class 10
              </button>
            </div>
            <form className="search-box" onSubmit={handleSearch}>
              <Search size={17} aria-hidden="true" />
              <input
                aria-label="Search students by name"
                onChange={(event) => setSearch(event.target.value)}
                placeholder="Search name"
                value={search}
              />
            </form>
          </div>

          {isLoading ? (
            <LoadingState label="Loading students" />
          ) : students.length === 0 ? (
            <EmptyState title="No students found" />
          ) : (
            <div className="table-list">
              {students.map((student) => (
                <article className="list-row student-row" key={student.id}>
                  <div>
                    <strong>{student.fullName}</strong>
                    <span>{student.email}</span>
                    <span>{labelFromEnum(student.classLevel)} · {student.rollNumber || 'No roll number'}</span>
                  </div>
                  <div className="submission-flags" aria-label="Today submissions">
                    <span className={student.todaySubmissions?.homeworkSubmitted ? 'done' : ''}>HW</span>
                    <span className={student.todaySubmissions?.examSubmitted ? 'done' : ''}>EX</span>
                    <span className={student.todaySubmissions?.punishmentSubmitted ? 'done' : ''}>PN</span>
                  </div>
                  <button
                    aria-label={`Remove ${student.fullName}`}
                    className="icon-button danger"
                    onClick={() => handleRemove(student.id)}
                    title="Remove student"
                    type="button"
                  >
                    <Trash2 size={17} aria-hidden="true" />
                  </button>
                </article>
              ))}
            </div>
          )}
        </div>
      </div>
    </section>
  );
}
