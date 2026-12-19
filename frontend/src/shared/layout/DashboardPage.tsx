import type { User } from '../../auth/api';
import { getWorkspaceNavigation, isQuickAccess } from './navigation';
import AppIcon from './AppIcon';

const descriptions: Record<string, [string, string]> = {
  guardian: [
    'Open SOS and manage your care circle.',
    'SOS, কেয়ার সার্কেল পরিচালনা করুন।'
  ],
  'health-passport': [
    'Access your emergency QR and medical information.',
    'জরুরি কিউআর ও স্বাস্থ্য তথ্য দেখুন।'
  ],
  medicine: [
    'Manage medicines and daily schedules.',
    'ওষুধ ও দৈনিক সময়সূচি পরিচালনা করুন।'
  ],
  donor: [
    'Request blood, respond to donation alerts and view donation history.',
    'রক্তের অনুরোধ করুন, রক্তদানের অনুরোধে সাড়া দিন এবং ইতিহাস দেখুন।'
  ],
  ambulance: [
    'Manage ambulance-related services.',
    'অ্যাম্বুলেন্স সংক্রান্ত সেবা পরিচালনা করুন।'
  ],
  'trip-history': [
    'Download receipts and rate completed ambulance trips.',
    'রসিদ ডাউনলোড করুন ও সম্পন্ন ট্রিপের রেটিং দিন।'
  ],
  'verified-ambulances': [
    'Browse verified ambulance providers.',
    'যাচাইকৃত অ্যাম্বুলেন্স সেবা প্রদানকারীদের খুঁজুন।'
  ],
  pharmacy: [
    'Access your pharmacy workspace.',
    'ফার্মেসি কর্মক্ষেত্রে প্রবেশ করুন।'
  ],
  admin: [
    'Manage administrative operations.',
    'প্রশাসনিক কার্যক্রম পরিচালনা করুন।'
  ],
  profile: [
    'Update your personal, medical and donor information.',
    'ব্যক্তিগত, স্বাস্থ্য ও রক্তদানের তথ্য পরিবর্তন করুন।'
  ],
};

export default function DashboardPage({ user, bn }: {
  user: User;
  bn: boolean;
}) {
  const t = (en: string, bangla: string) => bn ? bangla : en;

  const items = getWorkspaceNavigation(user).filter(item => item.page !== 'dashboard');

  function services(quick: boolean) {
    return <div className="app-dashboard-grid">
      {items.filter(item => isQuickAccess(item.page) === quick).map(item => (
        <a key={item.page} href={item.href ?? `#/auth/${item.page}`}
          className={`app-service-card${item.page === 'guardian' || item.page === 'health-passport' ? ' app-emergency-card' : ''}`}>
          <span className="app-service-icon"><AppIcon name={item.page} size={24} /></span>
          <div className="app-service-copy">
            <strong>{bn ? item.bn : item.en}</strong>
            <p>{descriptions[item.page]?.[bn ? 1 : 0]}</p>
          </div>
          <span className="app-service-arrow"><AppIcon name="arrow" size={18} /></span>
        </a>
      ))}
    </div>;
  }

  return <>
    <div className="app-welcome">
      <h2>{t('Welcome', 'স্বাগতম')}, {user.fullName}</h2>
    </div>
    <h2 className="app-dashboard-heading">{t('Quick access', 'দ্রুত সেবা')}</h2>
    {services(true)}
    <h2 className="app-dashboard-heading">{t('Your account and services', 'আপনার অ্যাকাউন্ট ও সেবাসমূহ')}</h2>
    {services(false)}
  </>;
}
