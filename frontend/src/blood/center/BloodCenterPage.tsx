import { useState } from 'react';
import DonorAlertInbox from '../matching/DonorAlertInbox';
import BloodRequestPage from '../request/BloodRequestPage';
import './bloodCenter.css';
import DonationHistory from '../donation/DonationHistory';

export type BloodCenterSection = 'requests' | 'alerts' | 'history';

export default function BloodCenterPage({ bn = false, offline = false, initialSection = 'requests' }: {
  bn?: boolean;
  offline?: boolean;
  initialSection?: BloodCenterSection;
}) {
  const t = (en: string, bangla: string) => bn ? bangla : en;
  const [section, setSection] = useState<BloodCenterSection>(initialSection);
  const [visited, setVisited] = useState<BloodCenterSection[]>([initialSection]);
  const [pendingCount, setPendingCount] = useState(0);
  const entries = [
    { id: 'requests', label: t('My requests', 'আমার অনুরোধ'), short: t('Requests', 'অনুরোধ'), icon: 'requests' },
    { id: 'alerts', label: t('Donation alerts', 'রক্তদানের অনুরোধ'), short: t('Alerts', 'সতর্কতা'), icon: 'alerts' },
    { id: 'history', label: t('Donation history', 'রক্তদানের ইতিহাস'), short: t('History', 'ইতিহাস'), icon: 'history' },
  ] as const;

  function select(next: BloodCenterSection) {
    setSection(next);
    setVisited(previous => previous.includes(next) ? previous : [...previous, next]);
  }

  return (
    <div className="blood-center">
      <div className="blood-center-heading">
      <p className="blood-center-intro">{t('Request blood and respond to nearby donation requests.', 'রক্তের অনুরোধ করুন এবং কাছের রক্তদানের অনুরোধে সাড়া দিন।')}</p>
      <a className="blood-center-profile-link" href="#/auth/profile">{t('Manage donor preferences in My Profile', 'আমার প্রোফাইলে রক্তদানের পছন্দ পরিবর্তন করুন')}</a>
      </div>
      <nav className="blood-center-nav app-module-tabs" aria-label={t('Blood Center sections', 'ব্লাড সেন্টারের বিভাগ')}>
        {entries.map(entry => (
          <button type="button" key={entry.id} aria-pressed={section === entry.id}
            aria-label={entry.id === 'alerts' && pendingCount > 0
              ? `${entry.label} (${t(`${pendingCount} new alerts`, `${pendingCount} নতুন অনুরোধ`)})`
              : entry.label}
            onClick={() => select(entry.id)}>
            <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
              {entry.icon === 'requests' && <><rect x="5" y="4" width="14" height="17" rx="2"/><path d="M9 4V2h6v2M9 10h6M9 14h6M9 18h4"/></>}
              {entry.icon === 'alerts' && <><path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4"/></>}
              {entry.icon === 'history' && <><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></>}
            </svg>
            <span className="blood-tab-full">{entry.label}</span>
            <span className="blood-tab-short" aria-hidden="true">{entry.short}</span>
            {entry.id === 'alerts' && pendingCount > 0 && <span className="blood-center-alert-count" aria-label={t(`${pendingCount} new alerts`, `${pendingCount} নতুন অনুরোধ`)}>{pendingCount}</span>}
          </button>
        ))}
      </nav>
      <div className="blood-center-panel" hidden={section !== 'requests'}>
        {visited.includes('requests') && <BloodRequestPage bn={bn} offline={offline} />}
      </div>
      <div className="blood-center-panel blood-center-alerts" hidden={section !== 'alerts'}>
        <DonorAlertInbox bn={bn} offline={offline} onPendingCountChange={setPendingCount} />
      </div>
      <div className="blood-center-panel" hidden={section !== 'history'}>
        {section === 'history' && <DonationHistory bn={bn} offline={offline} />}
      </div>
    </div>
  );
}
