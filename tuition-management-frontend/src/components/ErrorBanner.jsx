export default function ErrorBanner({ error }) {
  if (!error) return null;

  return (
    <div className="error-banner" role="alert">
      <strong>Something needs attention</strong>
      <p>{error.message || String(error)}</p>
      {error.details?.length ? (
        <ul>
          {error.details.map((detail) => (
            <li key={detail}>{detail}</li>
          ))}
        </ul>
      ) : null}
    </div>
  );
}
