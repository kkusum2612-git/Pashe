
import { useEffect, useState } from 'react';
import { request } from '../auth/api';

interface Permission {
  membershipId: string;
  owner: boolean;
  name: string;
  shareEnabled: boolean;
  alertsEnabled: boolean;
}

interface Alert {
  id: string;
  ownerName: string;
  medicineName: string;
  scheduledAt: string;
  detection: 'MISSED' | 'UNKNOWN';
  checkingName: string | null;
  resolved: boolean;
}

const base = '/medicine/tracking/circle';

export default function MedicineCirclePanel() {
  const [permissions, setPermissions] = useState<Permission[]>([]);
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [busy, setBusy] = useState(false);
  const [revision, setRevision] = useState(0);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const [settings, inbox] = await Promise.all([
          request<Permission[]>(base + '/permissions'), request<Alert[]>(base + '/alerts'),
        ]);
        if (active) {
          setPermissions(settings);
          setAlerts(inbox);
        }
      } catch {
        if (active) setError('Unable to refresh medicine alerts.');
      }
    }
    void load();
    const timer = window.setInterval(() => void load(), 30_000);
    return () => {
      active = false;
      window.clearInterval(timer);
    };
  }, [revision]);

  async function change(path: string, method: string, body?: unknown) {
    setBusy(true);
    setError('');
    try {
      await request<void>(base + path, method, body);
      setRevision(previous => previous + 1);
    } catch {
      setError('Unable to update the medicine alert.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="g-card">
      <h2>Medicine alerts</h2>
      {error && <p role="alert">{error}</p>}
      <p>Critical-dose alerts appear here after the patient shares them and the guardian opts in.</p>
      {permissions.length === 0 && <p>Accept a Guardian invitation in Care Circle to configure alerts.</p>}
      {permissions.map(permission => (
        <div key={permission.membershipId}>
          <label>
            <input type="checkbox" disabled={busy}
              checked={permission.owner ? permission.shareEnabled : permission.alertsEnabled}
              onChange={event => void change('/permissions/' + permission.membershipId, 'PUT',
                { enabled: event.target.checked })} />
            {permission.owner
              ? ' Share critical-dose alerts with ' + permission.name + ' and let them record doses given'
              : ' Receive critical-dose alerts for ' + permission.name}
          </label>
        </div>
      ))}
      {alerts.length === 0 && <p>No critical-dose alerts.</p>}
      {alerts.map(alert => (
        <article className="g-card" key={alert.id}>
          <h3>{alert.ownerName} · {alert.medicineName}</h3>
          <p>{new Date(alert.scheduledAt).toLocaleString()}</p>
          <p>{alert.resolved ? 'Dose recorded' : alert.detection === 'UNKNOWN'
            ? 'No confirmation. The patient’s device may be offline.'
            : 'Dose unrecorded after the grace period. The patient’s app checked in.'}</p>
          {alert.checkingName && <p>{alert.checkingName} is checking.</p>}
          {!alert.resolved && (
            <div className="g-actions">
              {!alert.checkingName && <button type="button" disabled={busy}
                onClick={() => void change('/alerts/' + alert.id + '/checking', 'POST')}>I’ll check</button>}
              <button type="button" disabled={busy}
                onClick={() => void change('/alerts/' + alert.id + '/given', 'POST')}>Record as given now</button>
            </div>
          )}
        </article>
      ))}
    </section>
  );
}
