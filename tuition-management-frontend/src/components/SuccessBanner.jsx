export default function SuccessBanner({ message }) {
  if (!message) {
    return null;
  }

  return (
    <div className="success-banner" role="status">
      <strong>Saved</strong>
      <p>{message}</p>
    </div>
  );
}
