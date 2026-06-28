export function formatDateTime(value) {
  if (!value) return 'Not set';
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: 'medium',
    timeStyle: 'short'
  }).format(new Date(value));
}

export function labelFromEnum(value) {
  if (!value) return 'All';
  return String(value)
    .toLowerCase()
    .replaceAll('_', ' ')
    .replace(/\b\w/g, (letter) => letter.toUpperCase());
}

export function statusTone(status) {
  if (status === 'GRADED') return 'success';
  if (status === 'REVIEWED') return 'info';
  if (status === 'UNDER_REVIEW') return 'warning';
  return 'neutral';
}
