// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import BloodRequestPage from './BloodRequestPage';
import { createBloodRequest, getBloodRequests } from './api';
import type { BloodRequest } from './types';

vi.mock('../contact/ContactPanel', () => ({ default: () => <div data-testid="requester-contact-panel" /> }));
vi.mock('./api', () => ({ createBloodRequest: vi.fn(), getBloodRequests: vi.fn() }));
vi.mock('../../shared/location/LocationPicker', () => ({
  default: ({ onChange }: { onChange: (value: { latitude: number; longitude: number }, label: string) => void }) => (
    <button type="button" onClick={() => onChange({ latitude: 23.8, longitude: 90.4 }, 'Test Hospital')}>Select test hospital</button>
  ),
}));

afterEach(() => { cleanup(); vi.resetAllMocks(); });

describe('detailed hospital address', () => {
  it('sends the address, displays it and reloads it from the API', async () => {
    const address = 'Road 5, Building B, Floor 3, Room 302';
    const deadline = new Date(Date.now() + 86400000);
    const localDeadline = new Date(deadline.getTime() - deadline.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
    const saved: BloodRequest = {
      id: 'test-request', requesterUserId: 'test-user', bloodGroup: 'O+', requiredUnits: 1,
      hospitalName: 'Test Hospital', hospitalAddress: address, hospitalLatitude: 23.8, hospitalLongitude: 90.4,
      urgency: 'URGENT', expiresAt: deadline.toISOString(), acceptedDonorsCount: 0, confirmedUnits: 0,
      status: 'ACTIVE', createdAt: new Date().toISOString(), updatedAt: new Date().toISOString(),
    };
    vi.mocked(getBloodRequests).mockResolvedValue([]);
    vi.mocked(createBloodRequest).mockResolvedValue(saved);
    const { unmount } = render(<BloodRequestPage />);
    await screen.findByText('No requests yet');
    fireEvent.click(screen.getByRole('button', { name: 'New request' }));
    fireEvent.click(screen.getByRole('button', { name: 'Select test hospital' }));
    fireEvent.change(screen.getByLabelText('Needed before'), { target: { value: localDeadline } });
    const input = screen.getByRole('textbox', { name: /Detailed hospital address/i });
    fireEvent.change(input, { target: { value: `  ${address}  ` } });
    fireEvent.click(screen.getByRole('button', { name: 'Create blood request' }));
    await waitFor(() => expect(createBloodRequest).toHaveBeenCalledWith(expect.objectContaining({ hospitalAddress: address })));
    await screen.findByText(address, { exact: false });
    expect(screen.queryByRole('textbox', { name: /Detailed hospital address/i })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'New request' }));
    expect((screen.getByRole('textbox', { name: /Detailed hospital address/i }) as HTMLTextAreaElement).value).toBe('');
    unmount();
    vi.mocked(getBloodRequests).mockResolvedValue([saved]);
    render(<BloodRequestPage />);
    await screen.findByText(address, { exact: false });
  });
});


describe('request workspace navigation', () => {
  it('separates active requests, past requests and the creation form', async () => {
    const base: BloodRequest = {
      id: 'active-1', requesterUserId: 'test-user', bloodGroup: 'B+', requiredUnits: 2,
      hospitalName: 'Active Hospital', urgency: 'URGENT', status: 'ACTIVE',
      expiresAt: new Date(Date.now() + 86400000).toISOString(),
      acceptedDonorsCount: 0, confirmedUnits: 0,
      createdAt: new Date().toISOString(), updatedAt: new Date().toISOString(),
    };
    vi.mocked(getBloodRequests).mockResolvedValue([
      base,
      { ...base, id: 'expired-1', hospitalName: 'Expired Hospital', status: 'EXPIRED' },
      { ...base, id: 'fulfilled-1', hospitalName: 'Fulfilled Hospital', status: 'FULFILLED', confirmedUnits: 2 },
    ]);
    render(<BloodRequestPage />);
    await screen.findByText('Active Hospital');
    expect(screen.queryByTestId('requester-contact-panel')).toBeTruthy();
    expect(screen.queryByText('Expired Hospital')).toBeNull();
    expect(screen.queryByLabelText('Hospital name')).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: /Past requests/ }));
    expect(screen.queryByText('Active Hospital')).toBeNull();
    expect(screen.getByText('Expired Hospital')).toBeTruthy();
    expect(screen.getByText('Fulfilled Hospital')).toBeTruthy();
    expect(screen.getByRole('table', { name: 'Past blood requests' })).toBeTruthy();
    expect(screen.getAllByRole('row')).toHaveLength(3);
    expect(screen.getByText('2 / 2')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'New request' }));
    expect(screen.queryByText('Expired Hospital')).toBeNull();
    fireEvent.change(screen.getByLabelText('Hospital name'), { target: { value: 'Draft Hospital' } });
    fireEvent.click(screen.getByRole('button', { name: 'Back to requests' }));
    expect(screen.getByText('Expired Hospital')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'New request' }));
    expect((screen.getByLabelText('Hospital name') as HTMLInputElement).value).toBe('Draft Hospital');
  });
});
