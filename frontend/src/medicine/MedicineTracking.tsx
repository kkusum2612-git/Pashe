
import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { addMedicineStock, getMedicineGrace, recordDose, saveMedicineGrace } from './api';
import type { DoseLog, DoseRecord, MedicineStock, ScheduledDose, SkipReason, UserMedicine } from './types';

const skipReasons: { value: SkipReason; label: string }[] = [
  { value: 'FORGOT', label: 'Forgot' },
  { value: 'SIDE_EFFECTS', label: 'Side effects' },
  { value: 'RAN_OUT', label: 'Ran out' },
  { value: 'DOCTOR_STOPPED', label: 'Doctor stopped it' },
  { value: 'OTHER', label: 'Other' },
];

const outcomeLabels = {
  TAKEN: 'Taken',
  TAKEN_LATE: 'Taken late',
  SKIPPED: 'Skipped',
};

export function DoseActions({ dose, medicine, log, available, disabled, pending, submit = recordDose, onSaved }: {
  dose?: ScheduledDose;
  medicine?: UserMedicine;
  log?: DoseLog;
  available?: boolean;
  pending?: boolean;
  submit?: (record: DoseRecord) => Promise<DoseLog | null>;
  disabled: boolean;
  onSaved: () => void;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [skip, setSkip] = useState(false);
  const [savedLog, setSavedLog] = useState<DoseLog>();
  const attempt = useRef<DoseRecord | null>(null);
  const result = log ?? savedLog;

  async function save(action: DoseRecord['action'], reason: SkipReason | null) {
    const medicineId = dose?.userMedicineId ?? medicine?.id;
    if (!medicineId || busy || disabled) return;
    const last = attempt.current;
    const record = last?.action === action && last.skipReason === reason ? last : {
      eventId: crypto.randomUUID(),
      medicineId,
      scheduleDate: dose?.scheduleDate ?? null,
      slot: dose?.slot ?? null,
      action,
      skipReason: reason,
      recordedAt: new Date().toISOString(),
    };
    attempt.current = record;
    setBusy(true);
    setError('');
    try {
      const saved = await submit(record);
      if (saved) {
        setSavedLog(saved);
        onSaved();
      } else if (dose) {
        setSkip(false);
      }
      attempt.current = null;
    } catch {
      setError('Unable to record this dose. Check the dose history before trying a different action.');
    } finally {
      setBusy(false);
    }
  }

  if (result && dose) {
    return <p role="status">
      {outcomeLabels[result.outcome]}
      {result.skipReason && ' · ' + skipReasons.find(reason => reason.value === result.skipReason)?.label}
    </p>;
  }

  if (pending) return <p role="status">Dose queued for sync.</p>;
  if (dose && !available) return null;

  return (
    <div className="medicine-actions">
      <button type="button" disabled={busy || disabled} onClick={() => void save('TAKEN', null)}>
        {dose ? 'Mark taken' : 'Took one now'}
      </button>
      {dose && !skip && <button type="button" disabled={busy || disabled} onClick={() => setSkip(true)}>Skip dose</button>}
      {dose && skip && (
        <form onSubmit={event => {
          event.preventDefault();
          const data = new FormData(event.currentTarget);
          void save('SKIPPED', data.get('reason') as SkipReason);
        }}>
          <label className="auth-field">Reason for skipping
            <select name="reason" required disabled={busy || disabled}>
              <option value="">Choose a reason</option>
              {skipReasons.map(reason => <option value={reason.value} key={reason.value}>{reason.label}</option>)}
            </select>
          </label>
          <button type="submit" disabled={busy || disabled}>Record skipped dose</button>
          <button type="button" disabled={busy} onClick={() => setSkip(false)}>Cancel</button>
        </form>
      )}
      {!dose && savedLog && <p role="status">Dose recorded.</p>}
      {error && <p role="alert" className="auth-alert">{error}</p>}
    </div>
  );
}

function Restock({ medicineId, disabled, onSaved }: {
  medicineId: string;
  disabled: boolean;
  onSaved: () => void;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(false);
  const attempt = useRef<{ eventId: string; quantity: number } | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy || disabled) return;
    const form = event.currentTarget;
    const quantity = Number(new FormData(form).get('quantity'));
    const payload = attempt.current?.quantity === quantity
      ? attempt.current : { quantity, eventId: crypto.randomUUID() };
    attempt.current = payload;
    setBusy(true);
    setError(false);
    try {
      await addMedicineStock(medicineId, payload);
      attempt.current = null;
      form.reset();
      onSaved();
    } catch {
      setError(true);
    } finally {
      setBusy(false);
    }
  }

  return <form onSubmit={submit}>
    <fieldset disabled={busy || disabled}>
      <label className="auth-field">
        Quantity to add
        <input type="number" name="quantity" min="0.001" max="999999999.999" step="0.001" required />
      </label>
      <button type="submit">Add to stock</button>
    </fieldset>
    {error && <p className="auth-alert" role="alert">Couldn’t add stock. Try again.</p>}
  </form>;
}

function MedicineGrace({ id, disabled }: { id: string; disabled: boolean }) {
  const [minutes, setMinutes] = useState<number | null>(null);
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (disabled) return;
    let active = true;
    void getMedicineGrace(id).then(value => { if (active) setMinutes(value.minutes); })
      .catch(() => { if (active) setNotice('Unable to load grace period.'); });
    return () => { active = false; };
  }, [id, disabled]);

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setNotice('');
    try {
      await saveMedicineGrace(id, Number(new FormData(event.currentTarget).get('minutes')));
      setNotice('Grace period saved.');
    } catch {
      setNotice('Unable to save grace period.');
    } finally {
      setBusy(false);
    }
  }

  return <details>
    <summary>Critical dose grace period</summary>
    {minutes !== null && <form onSubmit={event => void save(event)}>
      <label className="auth-field">Minutes after scheduled time
        <input name="minutes" type="number" min="30" max="180" defaultValue={minutes} required />
      </label>
      <button type="submit" disabled={busy || disabled}>Save grace period</button>
    </form>}
    {notice && <p role="status">{notice}</p>}
  </details>;
}

export function MedicineTrackingPanel({ medicines, stocks, logs, timezone, today, offline, submit, onSaved }: {
  medicines: UserMedicine[];
  stocks: MedicineStock[];
  logs: DoseLog[] | null;
  timezone: string;
  today: string;
  offline: boolean;
  submit?: (record: DoseRecord) => Promise<DoseLog | null>;
  onSaved: () => void;
}) {
  const active = medicines.filter(medicine => medicine.status === 'ACTIVE');

  const formatter = new Intl.DateTimeFormat(undefined, {
    timeZone: timezone, dateStyle: 'medium', timeStyle: 'short',
  });

  return (
    <>
      {active.length > 0 && (
        <section className="medicine-panel">
          <h2>Medicine stock and as-needed doses</h2>
          {active.map(medicine => {
            const stock = stocks.find(item => item.medicineId === medicine.id);
            const remaining = stock ? stock.remainingQuantity : medicine.remainingQuantity;
            return <article className="medicine-item" key={medicine.id}>
              <h3>{medicine.medicineName}</h3>
              {remaining === null ? <p>Stock quantity unknown</p> : <p>{remaining} {medicine.doseUnit} remaining</p>}
              {stock?.low && <>
                <p className="medicine-warning" role="status">Low stock</p>
                {medicine.medicineId && <a href={'#/auth/urgent-medicine?refill=' + encodeURIComponent(medicine.id)}>
                  Request a refill from nearby pharmacies
                </a>}
              </>}
              {medicine.asNeeded && medicine.startDate <= today && (
                <DoseActions medicine={medicine} disabled={offline && !submit} submit={submit} onSaved={onSaved} />
              )}
              {medicine.critical && <MedicineGrace id={medicine.id} disabled={offline} />}
              <details>
                <summary>Record a refill</summary>
                <Restock medicineId={medicine.id} disabled={offline} onSaved={onSaved} />
              </details>
            </article>;
          })}
        </section>
      )}

      <section className="medicine-panel">
        <h2>Dose history</h2>
        <p>Showing records for the selected schedule date.</p>
        {logs?.length === 0 && <p>No doses recorded for this date.</p>}
        {logs && logs.length > 0 && <p>{logs.filter(log => log.outcome === 'TAKEN').length} taken ·{' '}
          {logs.filter(log => log.outcome === 'TAKEN_LATE').length} late ·{' '}
          {logs.filter(log => log.outcome === 'SKIPPED').length} skipped</p>}
        {logs?.length ? (
          <ul>
            {logs.map(log => <li key={log.eventId}>
              <strong>{log.medicineName}</strong> · {log.quantity} {log.unit} · {outcomeLabels[log.outcome]} ·{' '}
              {formatter.format(new Date(log.recordedAt))}
              {log.skipReason && ' · ' + skipReasons.find(reason => reason.value === log.skipReason)?.label}
            </li>)}
          </ul>
        ) : null}
      </section>
    </>
  );
}
