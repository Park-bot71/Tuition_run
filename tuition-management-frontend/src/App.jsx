import { Navigate, Route, Routes } from 'react-router-dom';
import AppLayout from './components/AppLayout.jsx';
import ProtectedRoute from './components/ProtectedRoute.jsx';
import LoginPage from './pages/LoginPage.jsx';
import NotificationsPage from './pages/NotificationsPage.jsx';
import StudentDashboard from './pages/StudentDashboard.jsx';
import StudentRemarksPage from './pages/StudentRemarksPage.jsx';
import StudentUploadPage from './pages/StudentUploadPage.jsx';
import SubmissionDetailPage from './pages/SubmissionDetailPage.jsx';
import SubmissionListPage from './pages/SubmissionListPage.jsx';
import TeacherDashboard from './pages/TeacherDashboard.jsx';
import TeacherStudentManagementPage from './pages/TeacherStudentManagementPage.jsx';

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />

      <Route element={<ProtectedRoute roles={['TEACHER', 'STUDENT']} />}>
        <Route element={<AppLayout />}>
          <Route element={<ProtectedRoute roles={['TEACHER']} />}>
            <Route path="/teacher" element={<TeacherDashboard />} />
            <Route path="/teacher/students" element={<TeacherStudentManagementPage />} />
            <Route path="/teacher/submissions/homework" element={<SubmissionListPage fixedType="HOMEWORK" />} />
            <Route path="/teacher/submissions/exam" element={<SubmissionListPage fixedType="EXAM" />} />
            <Route path="/teacher/submissions/punishment" element={<SubmissionListPage fixedType="PUNISHMENT" />} />
          </Route>

          <Route element={<ProtectedRoute roles={['STUDENT']} />}>
            <Route path="/student" element={<StudentDashboard />} />
            <Route path="/student/upload" element={<StudentUploadPage />} />
            <Route path="/student/remarks" element={<StudentRemarksPage />} />
          </Route>

          <Route path="/submissions" element={<SubmissionListPage />} />
          <Route path="/submissions/:submissionId" element={<SubmissionDetailPage />} />
          <Route path="/notifications" element={<NotificationsPage />} />
        </Route>
      </Route>

      <Route path="/" element={<Navigate to="/login" replace />} />
      <Route path="*" element={<Navigate to="/login" replace />} />
    </Routes>
  );
}
