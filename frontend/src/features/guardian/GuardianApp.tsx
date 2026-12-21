import { useEffect, useRef, useState } from 'react';
import { request } from '../../auth/api';
import type { User } from '../../auth/api';
import AppLayout from '../../shared/layout/AppLayout';
import { useLanguage } from '../../shared/i18n/useLanguage';
import CareCircle from './CareCircle';
import type { Membership } from './CareCircle';
import type { Incident } from './SosDashboard';
import SosDashboard from './SosDashboard';
import IncidentPage from './IncidentPage';
import CheckIns from './CheckIns';
import Alerts from './Alerts';
import LocationSharing from './LocationSharing';
import MedicineCirclePanel from '../../medicine/MedicineCirclePanel';
import './guardian.css';

export default function GuardianApp({ route = '' }: { route?: string }) {
  const { bn, t, toggleLanguage } = useLanguage();
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);
  const [offline, setOffline] = useState(!navigator.onLine);
  const [busy, setBusy] = useState(false);
  const [remote, setRemote] = useState<Membership | null>(null);
  const [remoteBusy, setRemoteBusy] = useState(false);
  const [remoteError, setRemoteError] = useState('');
  const [signOutFailed, setSignOutFailed] = useState(false);
  const remoteKey = useRef(crypto.randomUUID());

  useEffect(() => {
    let active = true;
    void request<User>('/auth/session').then(value => { if (active) setUser(value); })
      .catch(() => {}).finally(() => { if (active) setLoading(false); });
    const expire = () => setUser(null);
    const connectivity = () => setOffline(!navigator.onLine);
    window.addEventListener('pashe:session-expired', expire);
    window.addEventListener('online', connectivity);
    window.addEventListener('offline', connectivity);
    return () => {
      active = false;
      window.removeEventListener('pashe:session-expired', expire);
      window.removeEventListener('online', connectivity);
      window.removeEventListener('offline', connectivity);
    };
  }, []);

  async function signOut() {
    setBusy(true); setSignOutFailed(false);
    try { await request('/auth/logout', 'POST'); setUser(null); location.hash = '/auth/login'; }
    catch { setSignOutFailed(true); } finally { setBusy(false); }
  }

  async function confirmRemote() {
    if (!remote) return;
    setRemoteBusy(true); setRemoteError('');
    try {
      const result = await request<Incident>(`/guardian/care-circle/memberships/${remote.id}/remote-sos`, 'POST',
        { idempotencyKey: remoteKey.current, confirmed: true });
      setRemote(null); remoteKey.current = crypto.randomUUID();
      location.hash = `/guardian/incidents/${result.id}`;
    } catch {
      setRemoteError('Could not confirm SOS. Refresh the incident log before retrying. / SOS নিশ্চিত হয়নি।');
    } finally { setRemoteBusy(false); }
  }

  if (!loading && user?.emailVerified) return (
    <AppLayout user={user} activePage="guardian" bn={bn} onToggleLanguage={toggleLanguage}
      onSignOut={() => { void signOut(); }} busy={busy} offline={offline}>
      <div className="guardian guardian-workspace">
        <nav className="g-actions app-module-tabs" aria-label={t('Guardian sections', 'জরুরি সহায়তার বিভাগ')}>
          <a href="#/guardian" aria-current={route === '' ? 'page' : undefined}>{t('SOS', 'SOS')}</a>
          <a href="#/guardian/care-circle" aria-current={route === '/care-circle' ? 'page' : undefined}>{t('Care Circle', 'কেয়ার সার্কেল')}</a>
          <a href="#/guardian/check-ins" aria-current={route === '/check-ins' ? 'page' : undefined}>{t('Check-in', 'চেক-ইন')}</a>
          <a href="#/guardian/alerts" aria-current={route === '/alerts' ? 'page' : undefined}>{t('Alerts', 'সতর্কতা')}</a>
        </nav>
        {signOutFailed && <p role="alert">{t('Could not sign out. Please try again.', 'লগআউট করা যায়নি। আবার চেষ্টা করুন।')}</p>}
        {remote && <section className="g-card" role="alertdialog" aria-labelledby="remote-title">
          <h2 id="remote-title">Open SOS for {remote.recipientName}? / এই সদস্যের জন্য SOS খুলবেন?</h2>
          <p>This opens immediately using their location if available, not yours. / এটি সাথে সাথে চালু হবে; আপনার অবস্থান পাঠানো হবে না।</p>
          {remoteError && <p role="alert">{remoteError}</p>}
          <button disabled={remoteBusy} onClick={() => void confirmRemote()}>Confirm SOS / নিশ্চিত করুন</button>
          <button disabled={remoteBusy} onClick={() => setRemote(null)}>Cancel / বাতিল</button>
        </section>}
        {route.startsWith('/incidents/') ? <IncidentPage key={route} id={route.slice(11)} />
          : route === '/check-ins' ? <CheckIns />
            : route === '/alerts' ? <Alerts />
              : route === '/care-circle' ? <>
                <CareCircle userId={user.id} remote={member => {
                  remoteKey.current = crypto.randomUUID(); setRemoteError(''); setRemote(member);
                }} />
                <MedicineCirclePanel key={user.id} />
              </>
                : <SosDashboard />}
        <LocationSharing />
      </div>
    </AppLayout>
  );

  return <main className="guardian">
    {loading ? <p role="status">{t('Checking account…', 'অ্যাকাউন্ট যাচাই হচ্ছে…')}</p>
      : <p><a href="#/auth/login">{t('Sign in with a verified account', 'যাচাইকৃত অ্যাকাউন্টে প্রবেশ করুন')}</a></p>}
  </main>;
}
