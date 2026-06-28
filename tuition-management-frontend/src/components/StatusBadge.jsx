import { labelFromEnum, statusTone } from '../utils/formatters.js';

export default function StatusBadge({ status }) {
  return <span className={`status-badge ${statusTone(status)}`}>{labelFromEnum(status)}</span>;
}
