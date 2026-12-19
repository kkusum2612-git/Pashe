// @vitest-environment jsdom
import { cleanup, render, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { User } from '../auth/api';
import AppLayout from '../shared/layout/AppLayout';
import { getNavigation } from '../shared/layout/navigation';

const user: User = {
  id: 'passport-test-user', fullName: 'Demo User', email: 'demo@example.test',
  phone: '01700000000', emailVerified: true, roles: ['USER'],
};

afterEach(cleanup);

describe('Health Passport navigation', () => {
  it('is an independent workspace for verified users without a donor role', () => {
    const items = getNavigation(user);
    expect(items.filter(item => item.page === 'health-passport')).toHaveLength(1);
    expect(getNavigation({ ...user, emailVerified: false })).toEqual([]);
  });

  it.each([{ bn: false, label: 'Health Passport' }, { bn: true, label: 'হেলথ পাসপোর্ট' }])(
    'links to and highlights the independent passport page ($label)', ({ bn, label }) => {
      const { container } = render(<AppLayout user={user} activePage="health-passport"
        bn={bn} onToggleLanguage={vi.fn()} onSignOut={vi.fn()}>
        <p>Passport content</p>
      </AppLayout>);
      const sidebar = container.querySelector<HTMLElement>('.app-sidebar')!;
      const link = within(sidebar).getByRole('link', { name: label });
      expect(link.classList.contains('app-passport-access')).toBe(true);
      expect(link.closest('nav')?.getAttribute('aria-label')).toBe(bn ? 'জরুরি ও দ্রুত সেবা' : 'Quick services');
      expect(link.querySelector('svg rect')).toBeTruthy();
      expect(link.getAttribute('href')).toBe('#/auth/health-passport');
      expect(link.getAttribute('aria-current')).toBe('page');
      expect(container.querySelector('.app-breadcrumb strong')?.textContent?.trim()).toBe(label);
      const mobileLink = container.querySelector('.app-mobile-nav a[href="#/auth/health-passport"]');
      expect(mobileLink?.getAttribute('aria-label')).toBe(label);
      expect(mobileLink?.getAttribute('aria-current')).toBe('page');
      expect(mobileLink?.classList.contains('app-passport-access')).toBe(true);
      expect(mobileLink?.querySelector('svg rect')).toBeTruthy();
    },
  );
});
