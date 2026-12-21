// @vitest-environment jsdom

import { cleanup, render, screen, within, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { request } from '../../auth/api';
import GuardianApp from './GuardianApp';

vi.mock('../../auth/api', () => ({ request: vi.fn() }));
vi.mock('./SosDashboard', () => ({ default: () => <h1>SOS dashboard</h1> }));
vi.mock('./CareCircle', () => ({ default: () => <h1>Care circle</h1> }));
vi.mock('./LocationSharing', () => ({ default: () => <div>Location sharing</div> }));
vi.mock('./IncidentPage', () => ({ default: () => <h1>Incident</h1> }));

const user = {
  id: 'test-user', fullName: 'Test User', email: 'user@example.test', phone: '01700000000',
  roles: ['USER'], emailVerified: true,
};

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

describe('Guardian shared layout', () => {
  it('uses the shared navigation without issuing an SOS request on opening the route', async () => {
    vi.mocked(request).mockImplementation(async path => path === '/auth/session' ? user : []);
    const { container, rerender } = render(<GuardianApp />);
    await screen.findByRole('heading', { name: 'SOS dashboard' });
    const bottom = container.querySelector<HTMLElement>('.app-mobile-nav')!;
    expect(within(bottom).getByRole('link', { name: 'Guardian SOS' }).getAttribute('aria-current')).toBe('page');
    expect(screen.getAllByRole('main')).toHaveLength(1);
    expect(screen.getByText('Location sharing')).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Check-in' }).getAttribute('href')).toBe('#/guardian/check-ins');
    expect(screen.getByRole('link', { name: 'Alerts' }).getAttribute('href')).toBe('#/guardian/alerts');
    expect(request).toHaveBeenCalledExactlyOnceWith('/auth/session');
    rerender(<GuardianApp route="/care-circle" />);
    expect(screen.getByRole('heading', { name: 'Care circle' })).toBeTruthy();
    expect(await screen.findByRole('heading', { name: 'Medicine alerts' })).toBeTruthy();
    expect(request).toHaveBeenCalledWith('/medicine/tracking/circle/permissions');
    expect(request).toHaveBeenCalledWith('/medicine/tracking/circle/alerts');
    expect(request).toHaveBeenCalledTimes(3);
  });

  it('keeps the verified-account gate for visitors', async () => {
    vi.mocked(request).mockResolvedValue({ ...user, emailVerified: false });
    const { container } = render(<GuardianApp />);
    await waitFor(() => expect(screen.getByText(/Sign in with a verified account/)).toBeTruthy());
    expect(container.querySelector('.app-mobile-nav')).toBeNull();
    expect(screen.queryByRole('heading', { name: 'SOS dashboard' })).toBeNull();
  });
});
