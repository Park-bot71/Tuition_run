export default function EmptyState({ title, children }) {
  return (
    <div className="empty-state">
      <span aria-hidden="true" />
      <strong>{title}</strong>
      {children ? <p>{children}</p> : null}
    </div>
  );
}
