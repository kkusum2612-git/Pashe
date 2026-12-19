import { useEffect, useState } from 'react';
import { request } from '../../auth/api';
import type { User } from '../../auth/api';
import AppLayout from '../../shared/layout/AppLayout';
import { useLanguage } from '../../shared/i18n/useLanguage';
import CareCircle from './CareCircle';
import SosDashboard from './SosDashboard';
import IncidentPage from './IncidentPage';
import LocationSharing from './LocationSharing';
import './guardian.css';

export default function GuardianApp({ route = '' }: { route?: string }) {
  const { bn, t, toggleLanguage } = useLanguage();
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);
  const [offline, setOffline] = useState(!navigator.onLine);
  const [busy, setBusy] = useState(false);
  const [signOutFailed, setSignOutFailed] = useState(false);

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
    setBusy(true);
    setSignOutFailed(false);
    try {
      await request('/auth/logout', 'POST');
      setUser(null);
      location.hash = '/auth/login';
    } catch {
      setSignOutFailed(true);
    } finally {
      setBusy(false);
    }
  }

  if (!loading && user?.emailVerified) return (
    <AppLayout user={user} activePage="guardian" bn={bn} onToggleLanguage={toggleLanguage}
      onSignOut={() => { void signOut(); }} busy={busy} offline={offline}>
      <div className="guardian guardian-workspace">
        <nav className="g-actions app-module-tabs" aria-label={t('Guardian sections', 'জরুরি সহায়তার বিভাগ')}>
          <a href="#/guardian" aria-current={route === '' ? 'page' : undefined}>SOS</a>
          <a href="#/guardian/care-circle" aria-current={route === '/care-circle' ? 'page' : undefined}>
            {t('Care Circle', 'কেয়ার সার্কেল')}
          </a>
        </nav>
        {signOutFailed && <p role="alert">{t('Could not sign out. Please try again.', 'লগআউট করা যায়নি। আবার চেষ্টা করুন।')}</p>}
        {route.startsWith('/incidents/') ? <IncidentPage key={route} id={route.slice(11)} />
          : route === '/care-circle' ? <CareCircle userId={user.id} />
            : route === '' ? <SosDashboard /> : <p>Page unavailable / পাতা পাওয়া যায়নি</p>}
        <LocationSharing />
      </div>
    </AppLayout>
  );

  return <main className="guardian">
    <header><a href="#/auth/dashboard">✚ Pashe / পাশে</a><a href="#/auth/profile">Account / অ্যাকাউন্ট</a></header>
    {loading ? <p role="status">Checking account / অ্যাকাউন্ট যাচাই হচ্ছে…</p>
      : <p><a href="#/auth/login">Sign in with a verified account / যাচাইকৃত অ্যাকাউন্টে প্রবেশ করুন</a></p>}
  </main>;
}
