import { ORDER_STATUS_LABELS } from '../lib/format';

const TONE_CLASSES: Record<string, string> = {
  emerald: 'bg-emerald-50 text-emerald-800 border-emerald-200',
  amber: 'bg-amber-50 text-amber-800 border-amber-200',
  orange: 'bg-orange-50 text-orange-800 border-orange-200',
  red: 'bg-red-50 text-red-800 border-red-200',
  slate: 'bg-slate-100 text-slate-700 border-slate-200',
};

export function StatusBadge({ status }: { status: string }) {
  const entry = ORDER_STATUS_LABELS[status] ?? { label: status, tone: 'slate' };
  const classes = TONE_CLASSES[entry.tone] ?? TONE_CLASSES.slate;
  return (
    <span className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold ${classes}`}>
      {entry.label}
    </span>
  );
}
