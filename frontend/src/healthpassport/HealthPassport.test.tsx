// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import HealthPassportPage from './HealthPassportPage';
import ProfileHealthSection from './ProfileHealthSection';
import EmergencyPassportPage from './EmergencyPassportPage';
import { getEmergencyPassport, getPassport, issuePassportToken, revokePassportToken, savePassport } from './api';
import type { HealthPassport, PassportOwnerView } from './types';

vi.mock('./api', async importOriginal => {
  const actual = await importOriginal<typeof import('./api')>();
  return { ...actual, getPassport: vi.fn(), savePassport: vi.fn(), issuePassportToken: vi.fn(), revokePassportToken: vi.fn(), getEmergencyPassport: vi.fn() };
});
vi.mock('../blood/donor/DonorProfilePage', () => ({
  default: ({ bloodGroup }: { bloodGroup: string }) => <p>Donor group: {bloodGroup}</p>,
}));
vi.mock('qrcode', () => ({ toDataURL: vi.fn().mockResolvedValue('data:image/png;base64,AAAA') }));
const passport: HealthPassport = { bloodGroup: 'B+', allergies: 'Demo allergy', medicalConditions: '', currentMedicines: '', emergencyContacts: 'Demo contact', updatedAt: '2026-12-18T06:00:00Z' };
const owner: PassportOwnerView = { passport, tokenActive: false, token: null };
const token = 'a'.repeat(43);

beforeEach(() => { vi.clearAllMocks(); vi.mocked(getPassport).mockResolvedValue(owner); });
afterEach(cleanup);

describe('Health Passport owner', () => {
  it('creates medical information in My Profile after a 404', async () => {
    vi.mocked(getPassport).mockRejectedValueOnce({ status: 404 });
    vi.mocked(savePassport).mockResolvedValueOnce(owner);
    render(<ProfileHealthSection />);
    fireEvent.change(await screen.findByLabelText('Blood group'), { target: { value: 'B+' } });
    fireEvent.change(screen.getByLabelText('Allergies'), { target: { value: 'Demo allergy' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save medical information' }));
    await screen.findByText('Medical information saved.');
    expect(screen.getByText('Donor group: B+')).toBeTruthy();
    expect(savePassport).toHaveBeenCalledWith(expect.objectContaining({ bloodGroup: 'B+', allergies: 'Demo allergy' }));
  });
  it('requires consent before generating a QR and clears it on revocation', async () => {
    vi.mocked(issuePassportToken).mockResolvedValueOnce({ token });
    vi.mocked(revokePassportToken).mockResolvedValueOnce(undefined);
    render(<HealthPassportPage />);
    const generate = await screen.findByRole('button', { name: 'Generate QR' }) as HTMLButtonElement;
    expect(generate.disabled).toBe(true);
    fireEvent.click(screen.getByRole('checkbox'));
    expect(generate.disabled).toBe(false);
    fireEvent.click(generate);
    await screen.findByRole('img', { name: 'Emergency Health Passport QR code' });
    expect((screen.getByLabelText('Emergency link') as HTMLInputElement).value).toContain(`#/emergency-passport/${token}`);
    fireEvent.click(screen.getByRole('button', { name: 'Revoke link' }));
    await screen.findByText('Emergency link revoked.');
    expect(screen.queryByLabelText('Emergency link')).toBeNull();
  });
  it('restores the same QR and link on a new mount without issuing another token', async () => {
    vi.mocked(getPassport).mockResolvedValue({ ...owner, tokenActive: true, token });
    const first = render(<HealthPassportPage />);
    await screen.findByRole('img', { name: 'Emergency Health Passport QR code' });
    const oldLink = (screen.getByLabelText('Emergency link') as HTMLInputElement).value;
    first.unmount();
    render(<HealthPassportPage />);
    await screen.findByRole('img', { name: 'Emergency Health Passport QR code' });
    expect((screen.getByLabelText('Emergency link') as HTMLInputElement).value).toBe(oldLink);
    expect(issuePassportToken).not.toHaveBeenCalled();
    expect(screen.queryByLabelText('Blood group')).toBeNull();
    expect(screen.getByRole('link', { name: 'Edit in My Profile' }).getAttribute('href')).toBe('#/auth/profile');
  });

  it('requires explicit regeneration for a legacy hash-only active link', async () => {
    vi.mocked(getPassport).mockResolvedValueOnce({ ...owner, tokenActive: true });
    render(<HealthPassportPage />);
    await screen.findByText(/previous link is active but cannot be recovered/);
    expect(screen.queryByLabelText('Emergency link')).toBeNull();
    expect((screen.getByRole('button', { name: 'Regenerate QR' }) as HTMLButtonElement).disabled).toBe(true);
    expect(issuePassportToken).not.toHaveBeenCalled();
  });

  it('uses only the saved medical group for donor preferences', async () => {
    const updated = { ...owner, passport: { ...passport, bloodGroup: 'O-' as const } };
    vi.mocked(savePassport).mockResolvedValueOnce(updated);
    render(<ProfileHealthSection />);
    await screen.findByText('Donor group: B+');
    fireEvent.change(screen.getByLabelText('Blood group'), { target: { value: 'O-' } });
    expect(screen.getByText('Donor group: B+')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Save medical information' }));
    await screen.findByText('Donor group: O-');
  });

  it('does not offer a blank editor on an unexpected load failure', async () => {
    vi.mocked(getPassport).mockRejectedValueOnce({ status: 500 });
    render(<ProfileHealthSection />);
    await screen.findByRole('alert');
    expect(screen.queryByLabelText('Blood group')).toBeNull();
  });
});

describe('Public emergency view', () => {
  it('renders a limited summary and distinguishes missing information', async () => {
    vi.mocked(getEmergencyPassport).mockResolvedValueOnce(passport);
    render(<EmergencyPassportPage token={token} />);
    await screen.findByText('Demo allergy');
    expect(screen.getByText('B+')).toBeTruthy();
    expect(screen.getAllByText('Not provided')).toHaveLength(2);
    expect(getEmergencyPassport).toHaveBeenCalledWith(token, expect.any(AbortSignal));
  });
  it('removes the summary after a refresh finds a revoked token', async () => {
    vi.mocked(getEmergencyPassport).mockResolvedValueOnce(passport).mockResolvedValueOnce(null);
    render(<EmergencyPassportPage token={token} />);
    await screen.findByText('Demo allergy');
    fireEvent.click(screen.getByRole('button', { name: 'Refresh emergency summary' }));
    await waitFor(() => expect(screen.queryByText('Demo allergy')).toBeNull());
    await screen.findByText('This emergency link is invalid or no longer available.');
  });
});
