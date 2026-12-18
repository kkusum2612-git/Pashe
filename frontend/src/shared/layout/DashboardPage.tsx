import type { User } from '../../auth/api';
import { getNavigation } from './navigation';
import AppIcon from './AppIcon';

const descriptions: Record<string, [string, string]> = {
  guardian: [
    'Open SOS and manage your care circle.',
    'SOS, কেয়ার সার্কেল পরিচালনা করুন।'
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

  const items = getNavigation(user)
    .filter(item => item.page !== 'dashboard');
  const passport = items.find(item => item.page === 'health-passport');

  return (
    <>
      <div className="app-welcome">
        <h2>
          {t('Welcome', 'স্বাগতম')}, {user.fullName}
        </h2>

        <p>
          {t(
            'Access your healthcare services from one place.',
            'এক জায়গা থেকে আপনার স্বাস্থ্যসেবা ব্যবহার করুন।'
          )}
        </p>
      </div>

      {passport && <a href="#/auth/health-passport" className="app-dashboard-passport">
        <AppIcon name="health-passport" size={28} />
        <span><strong>{bn ? passport.bn : passport.en}</strong>
          <small>{t('Emergency QR access', 'জরুরি কিউআর অ্যাক্সেস')}</small></span>
        <AppIcon name="arrow" />
      </a>}

      <h2 className="app-dashboard-heading">
        {t('Your services', 'আপনার সেবাসমূহ')}
      </h2>

      <div className="app-dashboard-grid">
        {items.filter(item => item.page !== 'health-passport').map(item => (
          <a
            key={item.page}
            href={item.href ?? `#/auth/${item.page}`}
            className="app-service-card"
          >
            <span className="app-service-icon">
              <AppIcon name={item.page} size={24} />
            </span>

            <strong>{bn ? item.bn : item.en}</strong>

            <p>
              {descriptions[item.page]?.[bn ? 1 : 0] ??
                t('Open this service.', 'সেবাটি ব্যবহার করুন।')}
            </p>

            <span className="app-service-arrow">
              <AppIcon name="arrow" size={18} />
            </span>
          </a>
        ))}
      </div>
    </>
  );
}
