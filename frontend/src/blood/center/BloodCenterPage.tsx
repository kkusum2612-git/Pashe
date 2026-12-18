import { useState } from 'react';
import DonorProfilePage from '../donor/DonorProfilePage';
import DonorAlertInbox from '../matching/DonorAlertInbox';
import BloodRequestPage from '../request/BloodRequestPage';
import './bloodCenter.css';
import DonationHistory from '../donation/DonationHistory';

export type BloodCenterSection = 'requests' | 'alerts' | 'profile' | 'history';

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
    { id: 'requests', label: t('My requests', 'আমার অনুরোধ'), icon: 'requests' },
    { id: 'alerts', label: t('Donation alerts', 'রক্তদানের অনুরোধ'), icon: 'alerts' },
    { id: 'history', label: t('Donation history', 'রক্তদানের ইতিহাস'), icon: 'history' },
    { id: 'profile', label: t('Donor profile', 'রক্তদাতার প্রোফাইল'), icon: 'profile' },
  ] as const;

  function select(next: BloodCenterSection) {
    setSection(next);
    setVisited(previous => previous.includes(next) ? previous : [...previous, next]);
  }

  return (
    <div className="blood-center">
      <p className="blood-center-intro">{t('Request blood, respond to nearby donation requests and manage your donor profile.', 'রক্তের অনুরোধ করুন, কাছের রক্তদানের অনুরোধে সাড়া দিন এবং প্রোফাইল পরিচালনা করুন।')}</p>
      <nav className="blood-center-nav" aria-label={t('Blood Center sections', 'ব্লাড সেন্টারের বিভাগ')}>
        {entries.map(entry => (
          <button type="button" key={entry.id} aria-pressed={section === entry.id}
            onClick={() => select(entry.id)}>
            <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
              {entry.icon === 'requests' && <><rect x="5" y="4" width="14" height="17" rx="2"/><path d="M9 4V2h6v2M9 10h6M9 14h6M9 18h4"/></>}
              {entry.icon === 'alerts' && <><path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4"/></>}
              {entry.icon === 'history' && <><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></>}
              {entry.icon === 'profile' && <><circle cx="12" cy="8" r="4"/><path d="M4 21v-2a8 8 0 0 1 16 0v2"/></>}
            </svg>
            <span>{entry.label}</span>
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
      <section className="blood-center-panel blood-center-profile" hidden={section !== 'profile'}>
        {visited.includes('profile') && <>
          <h2>{t('Donor profile', 'রক্তদাতার প্রোফাইল')}</h2>
          <DonorProfilePage bn={bn} offline={offline} showAlerts={false} />
        </>}
      </section>
    </div>
  );
}
