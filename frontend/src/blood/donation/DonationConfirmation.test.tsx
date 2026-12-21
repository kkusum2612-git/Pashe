// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import DonationConfirmation from './DonationConfirmation';
import DonationCodePanel from './DonationCodePanel';
import DonationHistory from './DonationHistory';
import { confirmDonation, getDonationHistory, issueDonationCode } from './api';
import { ApiError } from '../../auth/api';
import type { BloodRequest } from '../request/types';

vi.mock('./api', () => ({ confirmDonation: vi.fn(), issueDonationCode: vi.fn(), getDonationHistory: vi.fn(), downloadCertificate: vi.fn() }));
afterEach(() => { cleanup(); vi.resetAllMocks(); });
const code = '550e8400-e29b-41d4-a716-446655440000';

describe('donation confirmation', () => {
  it('reveals an accepted donors code on request', async () => {
    vi.mocked(issueDonationCode).mockResolvedValue({ code });
    render(<DonationCodePanel requestId="r1" />);
    fireEvent.click(screen.getByRole('button', { name: 'Show donation code' }));
    expect((await screen.findByLabelText('Donation code') as HTMLInputElement).value).toBe(code);
    expect(issueDonationCode).toHaveBeenCalledWith('r1');
  });
  it('submits valid code and returns updated progress', async () => {
    const updated = { id: 'r1', status: 'FULFILLED', confirmedUnits: 1 } as BloodRequest;
    vi.mocked(confirmDonation).mockResolvedValue(updated);
    const onConfirmed = vi.fn();
    render(<DonationConfirmation requestId="r1" onConfirmed={onConfirmed} />);
    fireEvent.change(screen.getByLabelText('Donation confirmation code'), { target: { value: code } });
    fireEvent.click(screen.getByRole('button', { name: 'Confirm donation' }));
    await waitFor(() => expect(onConfirmed).toHaveBeenCalledWith(updated));
    expect(confirmDonation).toHaveBeenCalledWith('r1', code);
  });
  it('shows invalid-code error without updating progress', async () => {
    vi.mocked(confirmDonation).mockRejectedValue(new ApiError(404));
    const onConfirmed = vi.fn();
    render(<DonationConfirmation requestId="r1" onConfirmed={onConfirmed} />);
    fireEvent.change(screen.getByLabelText('Donation confirmation code'), { target: { value: code } });
    fireEvent.click(screen.getByRole('button', { name: 'Confirm donation' }));
    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(onConfirmed).not.toHaveBeenCalled();
  });
  it('shows confirmed history and eligibility', async () => {
    vi.mocked(getDonationHistory).mockResolvedValue({ donations: [{ id: 'd1', requestId: 'r1', donationDate: '2026-12-18', confirmedAt: '2026-12-18T10:00:00Z', bloodGroup: 'O+', hospitalName: 'Test Hospital', units: 1 }], lastDonationDate: '2026-12-18', nextEligibleDate: '2027-04-17', cooldownDays: 120, hasProfile: true });
    render(<DonationHistory />);
    expect(await screen.findByText('Test Hospital')).toBeTruthy();
    expect(screen.getByText(/2027-04-17/)).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Download certificate (PDF)' })).toBeTruthy();
  });
});
