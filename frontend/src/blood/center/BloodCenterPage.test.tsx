// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import BloodCenterPage from './BloodCenterPage';

vi.mock('../request/BloodRequestPage', () => ({ default: () => <div><h2>Request workspace</h2><input aria-label="Draft hospital" /></div> }));
vi.mock('../donor/DonorProfilePage', () => ({ default: ({ showAlerts }: { showAlerts?: boolean }) => <div><h3>Profile fields</h3>{showAlerts && <h3>Embedded inbox</h3>}</div> }));
vi.mock('../matching/DonorAlertInbox', () => ({ default: () => <section><h3>Alert inbox</h3></section> }));
afterEach(cleanup);

describe('Blood Center workspace', () => {
  it('separates the three functions while retaining a request draft', () => {
    render(<BloodCenterPage />);
    const nav = screen.getByRole('navigation', { name: 'Blood Center sections' });
    expect(screen.getByRole('heading', { name: 'Request workspace' })).toBeTruthy();
    expect(screen.queryByRole('heading', { name: 'Alert inbox' })).toBeNull();
    fireEvent.change(screen.getByRole('textbox', { name: 'Draft hospital' }), { target: { value: 'Test Hospital' } });
    fireEvent.click(within(nav).getByRole('button', { name: 'Donation alerts' }));
    expect(screen.getByRole('heading', { name: 'Alert inbox' })).toBeTruthy();
    expect(screen.queryByRole('heading', { name: 'Request workspace' })).toBeNull();
    fireEvent.click(within(nav).getByRole('button', { name: 'Donor profile' }));
    expect(screen.getByRole('heading', { name: 'Profile fields' })).toBeTruthy();
    expect(screen.queryByRole('heading', { name: 'Embedded inbox' })).toBeNull();
    expect(screen.queryByRole('heading', { name: 'Alert inbox' })).toBeNull();
    fireEvent.click(within(nav).getByRole('button', { name: 'My requests' }));
    expect((screen.getByRole('textbox', { name: 'Draft hospital' }) as HTMLInputElement).value).toBe('Test Hospital');
  });
  it('can open a legacy route directly into the donor profile', () => {
    render(<BloodCenterPage initialSection="profile" />);
    expect(screen.getByRole('heading', { name: 'Profile fields' })).toBeTruthy();
    expect(screen.queryByRole('heading', { name: 'Request workspace' })).toBeNull();
  });
});
