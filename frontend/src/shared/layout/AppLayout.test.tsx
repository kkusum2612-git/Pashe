// @vitest-environment jsdom

import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { ComponentProps } from 'react';
import type { User } from '../../auth/api';
import AppLayout from './AppLayout';
import DashboardPage from './DashboardPage';
import { getNavigation } from './navigation';

const user: User = {
  id: 'user-1',
  fullName: 'Test User',
  email: 'tester@example.test',
  phone: '01712345678',
  emailVerified: true,
  roles: ['USER'],
};

const quickHrefs = [
  '#/guardian', '#/auth/health-passport', '#/auth/verified-ambulances',
  '#/auth/blood-center', '#/auth/medicine',
];

function renderLayout(overrides: Partial<ComponentProps<typeof AppLayout>> = {}) {
  const props = {
    user, activePage: 'dashboard', bn: false,
    onToggleLanguage: vi.fn(), onSignOut: vi.fn(),
    children: <p>Page content</p>,
    ...overrides,
  };
  const view = render(<AppLayout {...props} />);
  const sidebar = view.container.querySelector<HTMLElement>('.app-sidebar')!;
  const mobileNav = view.container.querySelector<HTMLElement>('.app-mobile-nav')!;
  const drawer = view.container.querySelector<HTMLDialogElement>('.app-drawer')!;
  // jsdom does not implement the modal focus/backdrop behavior of the browser.
  Object.defineProperty(drawer, 'showModal', {
    configurable: true, value: vi.fn(() => drawer.setAttribute('open', '')),
  });
  Object.defineProperty(drawer, 'close', {
    configurable: true, value: vi.fn(() => {
      drawer.removeAttribute('open');
      drawer.dispatchEvent(new Event('close'));
    }),
  });
  return { ...view, props, sidebar, mobileNav, drawer };
}

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  location.hash = '';
});

describe('shared application layout', () => {
  it('uses the same emergency-first destinations on desktop and phone, with exactly five mobile links', () => {
    const { sidebar, mobileNav, container } = renderLayout();
    const quick = within(sidebar).getByRole('navigation', { name: 'Quick services' });
    expect(within(quick).getAllByRole('link').map(link => link.getAttribute('href'))).toEqual(quickHrefs);
    expect(within(mobileNav).getAllByRole('link').map(link => link.getAttribute('href'))).toEqual(quickHrefs);
    expect(within(mobileNav).getAllByRole('link').map(link => link.textContent)).toEqual([
      'SOS', 'Passport', 'Ambulance', 'Blood', 'Medicine',
    ]);
    expect(within(mobileNav).getByRole('link', { name: 'Guardian SOS' }).classList.contains('app-sos-access')).toBe(true);
    expect(within(sidebar).queryByText('Blood Requests')).toBeNull();
    expect(within(sidebar).queryByText('Blood Network')).toBeNull();
    expect(container.querySelector<HTMLDialogElement>('.app-drawer')?.open).toBe(false);
    expect(within(sidebar).getByRole('link', { name: 'Dashboard' }).getAttribute('aria-current')).toBe('page');
    expect(container.querySelector('.app-mobile-brand a')?.getAttribute('href')).toBe('#/auth/dashboard');
    expect(screen.getByText('Page content')).toBeTruthy();
  });

  it.each(['blood-center', 'donor', 'blood-requests'])('highlights Blood Center on both layouts for %s', activePage => {
    const { sidebar, mobileNav, container } = renderLayout({ activePage });
    for (const nav of [sidebar, mobileNav]) {
      expect(within(nav).getByRole('link', { name: 'Blood Center' }).getAttribute('aria-current')).toBe('page');
      expect(within(nav).queryByRole('link', { name: 'Blood Requests' })).toBeNull();
    }
    expect(container.querySelector('.app-breadcrumb strong')?.textContent).toBe('Blood Center');
  });

  it('keeps role-only destinations in the shared drawer and account actions in the avatar menu', () => {
    const adminUser: User = { ...user, roles: ['USER', 'ADMIN'] };
    const { container, sidebar, drawer, mobileNav } = renderLayout({ user: adminUser });
    const menu = container.querySelector<HTMLDetailsElement>('.app-account-menu')!;
    menu.open = true;
    expect(within(menu).getByRole('link', { name: 'My Profile' }).getAttribute('href')).toBe('#/auth/profile');
    expect(within(menu).queryByRole('link', { name: 'Trip History & Reviews' })).toBeNull();
    expect(within(menu).queryByRole('link', { name: 'Administration' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'Open navigation' }));
    expect(menu.open).toBe(false);
    expect(within(drawer).getByRole('link', { name: 'Trip History & Reviews' }).getAttribute('href')).toBe('#/auth/trip-history');
    expect(within(drawer).getByRole('link', { name: 'Administration' })).toBeTruthy();
    expect(within(sidebar).getByRole('link', { name: 'Administration' })).toBeTruthy();
    expect(within(drawer).queryByRole('link', { name: 'Ambulance Workspace' })).toBeNull();
    expect(within(drawer).queryByRole('link', { name: 'Pharmacy Workspace' })).toBeNull();
    expect(within(mobileNav).getAllByRole('link')).toHaveLength(5);
    expect(getNavigation({ ...user, emailVerified: false })).toEqual([]);
  });

  it('opens the drawer with the same service order and closes it when selecting a page', () => {
    const { drawer, sidebar } = renderLayout({ activePage: 'blood-center' });
    const toggle = screen.getByRole('button', { name: 'Open navigation' });
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    fireEvent.click(toggle);
    expect(drawer.open).toBe(true);
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    expect(within(drawer).getByRole('link', { name: 'Blood Center' }).getAttribute('aria-current')).toBe('page');
    const drawerLinks = Array.from(drawer.querySelectorAll('nav a')).map(link => link.getAttribute('href'));
    const sidebarLinks = Array.from(sidebar.querySelectorAll('nav a')).map(link => link.getAttribute('href'));
    expect(drawerLinks).toEqual(sidebarLinks);
    fireEvent.click(within(drawer).getByRole('link', { name: 'Dashboard' }));
    expect(drawer.open).toBe(false);
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
  });

  it('dismisses the drawer with its close button, backdrop, Escape cancel or a route change', () => {
    const { drawer, props, rerender } = renderLayout();
    const toggle = screen.getByRole('button', { name: 'Open navigation' });
    fireEvent.click(toggle);
    fireEvent.click(within(drawer).getByRole('button', { name: 'Close navigation' }));
    expect(drawer.open).toBe(false);
    fireEvent.click(toggle);
    fireEvent.click(drawer);
    expect(drawer.open).toBe(false);
    fireEvent.click(toggle);
    fireEvent(drawer, new Event('cancel', { cancelable: true }));
    expect(drawer.open).toBe(false);
    fireEvent.click(toggle);
    rerender(<AppLayout {...props} activePage="trip-history" />);
    expect(drawer.open).toBe(false);
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
  });

  it('localizes the drawer control and links in Bengali', () => {
    const { drawer } = renderLayout({ bn: true });
    fireEvent.click(screen.getByRole('button', { name: 'মেনু খুলুন' }));
    expect(within(drawer).getByRole('link', { name: 'ট্রিপের ইতিহাস ও রিভিউ' })).toBeTruthy();
    fireEvent.click(within(drawer).getByRole('button', { name: 'মেনু বন্ধ করুন' }));
    expect(drawer.open).toBe(false);
  });

  it('closes the account menu after selecting a destination, toggling language or pressing Escape', () => {
    const { container, props } = renderLayout();
    const menu = container.querySelector<HTMLDetailsElement>('.app-account-menu')!;
    menu.open = true;
    fireEvent.click(within(menu).getByRole('link', { name: 'My Profile' }));
    expect(menu.open).toBe(false);
    menu.open = true;
    fireEvent.click(within(menu).getByRole('button', { name: 'বাংলা' }));
    expect(props.onToggleLanguage).toHaveBeenCalledTimes(1);
    expect(menu.open).toBe(false);
    menu.open = true;
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(menu.open).toBe(false);
  });

  it('calls sign out and disables it when offline in all menus', () => {
    const { sidebar, props, rerender, container, drawer } = renderLayout();
    const button = within(sidebar).getByText('Sign out') as HTMLButtonElement;
    fireEvent.click(button);
    expect(props.onSignOut).toHaveBeenCalledTimes(1);
    rerender(<AppLayout {...props} offline />);
    expect(button.disabled).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: 'Open navigation' }));
    expect((within(drawer).getByRole('button', { name: 'Sign out' }) as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(within(drawer).getByRole('button', { name: 'Close navigation' }));
    const menu = container.querySelector<HTMLDetailsElement>('.app-account-menu')!;
    menu.open = true;
    expect((within(menu).getByRole('button', { name: 'Sign out' }) as HTMLButtonElement).disabled).toBe(true);
  });

  it('uses one canonical Blood Center link on the dashboard with emergency services first', () => {
    const { container } = render(<DashboardPage user={user} bn={false} />);
    const links = Array.from(container.querySelectorAll('a'));
    expect(links.slice(0, 5).map(link => link.getAttribute('href'))).toEqual(quickHrefs);
    expect(links.filter(link => link.getAttribute('href') === '#/auth/blood-center')).toHaveLength(1);
    expect(links.some(link => link.getAttribute('href') === '#/auth/blood-requests')).toBe(false);
  });
});
