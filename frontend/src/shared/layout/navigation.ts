import type { Role, User } from '../../auth/api';

export interface NavigationItem {
  page: string;
  en: string;
  bn: string;
  role?: Role;
  href?: string;
}

export const workspaceRoles = {
  admin: 'ADMIN',
  ambulance: 'AMBULANCE_OPERATOR',
  pharmacy: 'PHARMACY_STAFF',
} as const;

export const navigationItems: NavigationItem[] = [
  {
    page: 'guardian',
    en: 'Guardian SOS',
    bn: 'জরুরি সহায়তা',
    href: '#/guardian',
  },
  {
    page: 'dashboard',
    en: 'Dashboard',
    bn: 'ড্যাশবোর্ড',
  },
  {
    page: 'health-passport',
    en: 'Health Passport',
    bn: 'হেলথ পাসপোর্ট',
  },
  {
    page: 'medicine',
    en: 'Medicine Care',
    bn: 'ওষুধ সেবা',
  },
  {
    page: 'donor',
    en: 'Blood Network',
    bn: 'রক্তদান নেটওয়ার্ক',
  },
  {
    page: 'blood-requests',
    en: 'Blood Requests',
    bn: 'রক্তের অনুরোধ',
  },
  {
    page: 'verified-ambulances',
    en: 'Find an Ambulance',
    bn: 'অ্যাম্বুলেন্স খুঁজুন',
  },
  {
    page: 'trip-history',
    en: 'Trip History & Reviews',
    bn: 'ট্রিপের ইতিহাস ও রিভিউ',
  },
  {
    page: 'ambulance',
    en: 'Ambulance Workspace',
    bn: 'অ্যাম্বুলেন্স কর্মক্ষেত্র',
    role: workspaceRoles.ambulance,
  },
  {
    page: 'pharmacy',
    en: 'Pharmacy Workspace',
    bn: 'ফার্মেসি কর্মক্ষেত্র',
    role: workspaceRoles.pharmacy,
  },
  {
    page: 'admin',
    en: 'Administration',
    bn: 'প্রশাসন',
    role: workspaceRoles.admin,
  },
  {
    page: 'profile',
    en: 'My Profile',
    bn: 'আমার প্রোফাইল',
  },
];

export function getNavigation(user: User): NavigationItem[] {
  if (!user.emailVerified) return [];

  return navigationItems.filter(
    item => !item.role || user.roles.includes(item.role)
  );
}

// One canonical order and route for both desktop and mobile.
export const quickAccessPages = [
  'guardian', 'health-passport', 'verified-ambulances', 'donor', 'medicine',
] as const;

export const quickAccessLabels: Record<string, [string, string]> = {
  guardian: ['SOS', 'SOS'],
  'health-passport': ['Passport', 'পাসপোর্ট'],
  'verified-ambulances': ['Ambulance', 'অ্যাম্বুলেন্স'],
  donor: ['Blood', 'রক্ত'],
  medicine: ['Medicine', 'ওষুধ'],
};

export function getWorkspaceNavigation(user: User): NavigationItem[] {
  const items = getNavigation(user)
    .filter(item => item.page !== 'blood-requests')
    .map(item => item.page === 'donor'
      ? { ...item, en: 'Blood Center', bn: 'ব্লাড সেন্টার', href: '#/auth/blood-center' }
      : item);
  const quick = quickAccessPages.flatMap(page => items.filter(item => item.page === page));
  return [...quick, ...items.filter(item => !quick.some(entry => entry.page === item.page))];
}

export function isQuickAccess(page: string): boolean {
  return quickAccessPages.some(entry => entry === page);
}
