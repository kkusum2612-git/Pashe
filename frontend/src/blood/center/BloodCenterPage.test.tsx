// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import BloodCenterPage from './BloodCenterPage';

vi.mock('../request/BloodRequestPage', () => ({ default: () => <div><h2>Request workspace</h2><input aria-label="Draft hospital" /></div> }));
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
    expect(within(nav).queryByRole('button', { name: 'Donor profile' })).toBeNull();
    expect(screen.getByRole('link', { name: 'Manage donor preferences in My Profile' }).getAttribute('href')).toBe('#/auth/profile');
    fireEvent.click(within(nav).getByRole('button', { name: 'My requests' }));
    expect((screen.getByRole('textbox', { name: 'Draft hospital' }) as HTMLInputElement).value).toBe('Test Hospital');
  });
  it('has no separate medical or donor information editor', () => {
    render(<BloodCenterPage />);
    expect(screen.queryByRole('combobox', { name: 'Blood group' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Health Passport' })).toBeNull();
    expect(screen.getByRole('link', { name: 'Manage donor preferences in My Profile' })).toBeTruthy();
  });
});
