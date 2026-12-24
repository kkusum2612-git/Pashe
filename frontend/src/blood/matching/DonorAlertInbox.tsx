import { useEffect, useState } from 'react';
import { getDonorAlerts, respondToDonorAlert } from './api';
import type { DonorAlert } from './api';
import HospitalLocation from './HospitalLocation';
import DonationCodePanel from '../donation/DonationCodePanel';
import ContactPanel from '../contact/ContactPanel';
import './donorAlerts.css';

export default function DonorAlertInbox({ bn = false, offline = false, onPendingCountChange }: {
  bn?: boolean;
  offline?: boolean;
  onPendingCountChange?: (count: number) => void;
}) {
  const t = (en: string, bangla: string) => bn ? bangla : en;
  const [alerts, setAlerts] = useState<DonorAlert[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  const [responseFailed, setResponseFailed] = useState(false);
  const [busy, setBusy] = useState<string | null>(null);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    if (offline || busy) return;
    let active = true;
    let fetching = false;
    async function refresh() {
      if (fetching) return;
      fetching = true;
      try {
        const data = await getDonorAlerts();
        if (!Array.isArray(data)) throw new Error('Invalid alert response');
        if (active) { setAlerts(data); setLoadFailed(false); }
      } catch {
        if (active) setLoadFailed(true);
      } finally {
        fetching = false;
        if (active) setLoading(false);
      }
    }
    void refresh();
    const timer = window.setInterval(() => { void refresh(); }, 15000);
    return () => { active = false; window.clearInterval(timer); };
  }, [offline, busy, revision]);

  async function respond(id: string, action: 'accept' | 'decline') {
    if (busy || offline) return;
    setBusy(id);
    setResponseFailed(false);
    try {
      const updated = await respondToDonorAlert(id, action);
      setAlerts(previous => previous.map(alert => alert.requestId === id ? updated : alert));
    } catch {
      setResponseFailed(true);
    } finally {
      setBusy(null);
    }
  }

  const pending = alerts.filter(alert => alert.canRespond).length;
  useEffect(() => { onPendingCountChange?.(pending); }, [onPendingCountChange, pending]);
  return (
    <section className="blood-alert-inbox" aria-label={t('Donation alerts', 'রক্তদানের অনুরোধ')}>
      <header className="blood-alert-header">
        <div>
          <h3>{t('Donation alerts', 'রক্তদানের অনুরোধ')}</h3>
          <p className="auth-hint">{t('Nearby requests matching your donor profile.', 'আপনার প্রোফাইলের সাথে মিলে যাওয়া কাছের অনুরোধ।')}</p>
        </div>
        <span className="blood-alert-count" aria-live="polite">{pending} {t('new', 'নতুন')}</span>
      </header>
      {offline && <p className="auth-hint">{t('Reconnect to receive and respond to alerts.', 'অনুরোধ পেতে ও উত্তর দিতে ইন্টারনেটে সংযোগ করুন।')}</p>}
      {!offline && loading && <p role="status">{t('Loading donation alerts…', 'অনুরোধ লোড হচ্ছে…')}</p>}
      {loadFailed && !offline && <p className="auth-hint">{t('Unable to refresh alerts.', 'অনুরোধ আপডেট করা যায়নি।')} <button type="button" className="blood-alert-link" onClick={() => setRevision(value => value + 1)}>{t('Retry alerts', 'আবার চেষ্টা করুন')}</button></p>}
      {responseFailed && <p className="auth-hint" role="status">{t('Unable to respond. The request may be full, expired, or you may no longer be eligible.', 'উত্তর দেওয়া যায়নি। অনুরোধ পূর্ণ বা মেয়াদোত্তীর্ণ হতে পারে, অথবা আপনি আর যোগ্য নন।')}</p>}
      {!loading && !loadFailed && !offline && alerts.length === 0 && <p className="auth-hint">{t('No matching donation requests yet.', 'এখনও কোনো মিলে যাওয়া অনুরোধ নেই।')}</p>}
      <div className="blood-alert-list">
        {alerts.map(alert => (
          <article className="blood-alert-card" key={alert.requestId}>
            <div className="blood-alert-card-top">
              <span className="blood-alert-group">{alert.bloodGroup}</span>
              <div className="blood-alert-info">
                <h4>{alert.hospitalName}</h4>
                <p>{alert.requiredUnits} {t('units requested', 'ইউনিট প্রয়োজন')} · {alert.distanceKm.toFixed(1)} {t('km at matching', 'কিমি (ম্যাচিংয়ের সময়)')}</p>
              </div>
              <span className={`blood-alert-urgency urgency-${alert.urgency.toLowerCase()}`}>{alert.urgency === 'CRITICAL' ? t('Critical', 'জরুরি সংকট') : alert.urgency === 'URGENT' ? t('Urgent', 'জরুরি') : t('Normal', 'সাধারণ')}</span>
            </div>
            <p className="blood-alert-deadline">{t('Needed before:', 'প্রয়োজনের সময়:')} {new Date(alert.expiresAt).toLocaleString(bn ? 'bn-BD' : 'en-BD', { year: 'numeric', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' })}</p>
            {alert.responseStatus === 'ACCEPTED' && alert.hospitalAddress && <p className="blood-alert-address"><strong>{t('Hospital directions:', 'হাসপাতালের ঠিকানা:')}</strong> {alert.hospitalAddress}</p>}
            {alert.requestStatus === 'ACTIVE' && (alert.canRespond || alert.responseStatus === 'ACCEPTED') &&
              <HospitalLocation alert={alert} bn={bn} offline={offline} />}
            {alert.canRespond && <div className="blood-alert-actions">
              <button type="button" className="blood-alert-accept" disabled={offline || busy !== null} onClick={() => { void respond(alert.requestId, 'accept'); }}>{busy === alert.requestId ? t('Responding…', 'উত্তর দেওয়া হচ্ছে…') : t('Accept', 'গ্রহণ করুন')}</button>
              <button type="button" className="blood-alert-decline" disabled={offline || busy !== null} onClick={() => { void respond(alert.requestId, 'decline'); }}>{t('Decline', 'প্রত্যাখ্যান করুন')}</button>
            </div>}
            {alert.responseStatus === 'ACCEPTED' && <p className="blood-alert-response">{alert.donationConfirmed ? t('Donation confirmed — certificate available in Donation history.', 'রক্তদান নিশ্চিত — ইতিহাসে সনদ পাওয়া যাবে।') : t('Accepted — donation is not yet confirmed.', 'গ্রহণ করা হয়েছে — রক্তদান এখনও নিশ্চিত হয়নি।')}</p>}
            {alert.responseStatus === 'ACCEPTED' && alert.requestStatus === 'ACTIVE' && !alert.donationConfirmed && <ContactPanel role="donor" requestId={alert.requestId} bn={bn} offline={offline || loadFailed} expiresAt={alert.expiresAt} />}
            {alert.responseStatus === 'ACCEPTED' && alert.requestStatus === 'ACTIVE' && !alert.donationConfirmed && <DonationCodePanel requestId={alert.requestId} bn={bn} offline={offline} />}
            {alert.responseStatus === 'DECLINED' && <p className="blood-alert-response">{t('Declined', 'প্রত্যাখ্যান করা হয়েছে')}</p>}
            {alert.requestStatus !== 'ACTIVE' && <p className="blood-alert-response">{alert.requestStatus === 'EXPIRED' ? t('Request expired', 'অনুরোধের মেয়াদ শেষ') : t('Request fulfilled', 'অনুরোধ পূরণ হয়েছে')}</p>}
            {alert.responseStatus === 'PENDING' && alert.requestStatus === 'ACTIVE' && !alert.canRespond && <p className="blood-alert-response">{t('Enough donors have responded.', 'পর্যাপ্ত রক্তদাতা সাড়া দিয়েছেন।')}</p>}
          </article>
        ))}
      </div>
    </section>
  );
}
