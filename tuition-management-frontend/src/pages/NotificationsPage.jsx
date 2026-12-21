import { Bell, CheckCheck, RefreshCw } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client.js';
import EmptyState from '../components/EmptyState.jsx';
import ErrorBanner from '../components/ErrorBanner.jsx';
import LoadingState from '../components/LoadingState.jsx';
import { formatDateTime } from '../utils/formatters.js';

export default function NotificationsPage() {
  const [notifications, setNotifications] = useState([]);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [error, setError] = useState(null);
  const [isLoading, setLoading] = useState(true);
  const [isUpdating, setUpdating] = useState(false);

  const loadNotifications = useCallback(
    async (silent = false) => {
      if (!silent) setLoading(true);
      setError(null);
      try {
        const page = await api.listNotifications({ unreadOnly, page: 0, size: 50 });
        setNotifications(page.content ?? []);
      } catch (requestError) {
        setError(requestError);
      } finally {
        if (!silent) setLoading(false);
      }
    },
    [unreadOnly]
  );

  useEffect(() => {
    loadNotifications(false);
    const interval = window.setInterval(() => loadNotifications(true), 15000);
    return () => window.clearInterval(interval);
  }, [loadNotifications]);

  async function handleMarkRead(notificationId) {
    setUpdating(true);
    try {
      await api.markNotificationRead(notificationId);
      setNotifications((current) =>
        current
          .map((item) => (item.id === notificationId ? { ...item, read: true } : item))
          .filter((item) => (unreadOnly ? !item.read : true))
      );
      window.dispatchEvent(new Event('tuition:notifications-updated'));
    } catch (requestError) {
      setError(requestError);
    } finally {
      setUpdating(false);
    }
  }

  async function handleMarkAllRead() {
    setUpdating(true);
    try {
      await api.markAllNotificationsRead();
      await loadNotifications(true);
      window.dispatchEvent(new Event('tuition:notifications-updated'));
    } catch (requestError) {
      setError(requestError);
    } finally {
      setUpdating(false);
    }
  }

  const hasUnread = notifications.some((item) => !item.read);

  return (
    <section className="page-stack">
      <header className="page-header">
        <div>
          <h1>Notifications</h1>
          <p>Real-time alerts for submissions, grades, remarks, and retention updates.</p>
        </div>
        <div className="header-actions">
          <button
            className="secondary-button compact"
            onClick={() => loadNotifications(false)}
            type="button"
          >
            <RefreshCw size={16} aria-hidden="true" />
            <span>Refresh</span>
          </button>
          <button
            className="primary-button compact"
            disabled={!hasUnread || isUpdating}
            onClick={handleMarkAllRead}
            type="button"
          >
            <CheckCheck size={16} aria-hidden="true" />
            <span>Mark all read</span>
          </button>
        </div>
      </header>

      <ErrorBanner error={error} />

      <div className="toolbar surface slim">
        <div className="segmented">
          <button
            className={!unreadOnly ? 'active' : ''}
            onClick={() => setUnreadOnly(false)}
            type="button"
          >
            All
          </button>
          <button
            className={unreadOnly ? 'active' : ''}
            onClick={() => setUnreadOnly(true)}
            type="button"
          >
            Unread only
          </button>
        </div>
      </div>

      <section className="surface">
        {isLoading ? (
          <LoadingState label="Loading notifications" />
        ) : notifications.length === 0 ? (
          <EmptyState title={unreadOnly ? 'No unread notifications' : 'No notifications yet'} />
        ) : (
          <div className="notification-list">
            {notifications.map((item) => (
              <article
                className={`notification-card ${item.read ? 'read' : 'unread'}`}
                key={item.id}
              >
                <div className="notification-icon" aria-hidden="true">
                  <Bell size={18} />
                </div>
                <div className="notification-body">
                  <div className="notification-title-row">
                    <strong>{item.title}</strong>
                    {!item.read ? <span className="status-badge info">New</span> : null}
                  </div>
                  <p>{item.message}</p>
                  <div className="note-footer">
                    <span>{formatDateTime(item.createdAt)}</span>
                    <div className="notification-actions">
                      {item.relatedSubmissionId ? (
                        <Link className="text-link" to={`/submissions/${item.relatedSubmissionId}`}>
                          View submission
                        </Link>
                      ) : null}
                      {!item.read ? (
                        <button
                          className="text-button"
                          disabled={isUpdating}
                          onClick={() => handleMarkRead(item.id)}
                          type="button"
                        >
                          Mark read
                        </button>
                      ) : null}
                    </div>
                  </div>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>
    </section>
  );
}
