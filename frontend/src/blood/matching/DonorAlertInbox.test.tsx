// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import DonorAlertInbox from './DonorAlertInbox';
import { getDonorAlerts, respondToDonorAlert } from './api';
import type { DonorAlert } from './api';

vi.mock('../../shared/location/LocationMap', () => ({ default: ({ readOnly, value }: { readOnly: boolean; value: { latitude: number; longitude: number } }) => <div data-testid="hospital-map">{readOnly ? 'Read-only' : 'Editable'} {value.latitude},{value.longitude}</div> }));
vi.mock('../contact/ContactPanel', () => ({ default: () => <div data-testid="donor-contact-panel" /> }));
vi.mock('./api', () => ({ getDonorAlerts: vi.fn(), respondToDonorAlert: vi.fn() }));
afterEach(() => { cleanup(); vi.resetAllMocks(); });
const pending: DonorAlert = {
  requestId: 'request-1', bloodGroup: 'O+', requiredUnits: 1, hospitalName: 'Test Hospital', hospitalAddress: null,
  hospitalLatitude: 23.8, hospitalLongitude: 90.4,
  urgency: 'URGENT', expiresAt: new Date(Date.now() + 3600000).toISOString(), distanceKm: 1.5,
  notifiedAt: new Date().toISOString(), responseStatus: 'PENDING', respondedAt: null, requestStatus: 'ACTIVE', canRespond: true,
};

describe('donor alert inbox', () => {
  it('shows matching alerts and accepts a request', async () => {
    vi.mocked(getDonorAlerts).mockResolvedValue([pending]);
    const accepted: DonorAlert = { ...pending, responseStatus: 'ACCEPTED', canRespond: false, hospitalAddress: 'Floor 3, Room 302' };
    vi.mocked(respondToDonorAlert).mockImplementation(async () => {
      vi.mocked(getDonorAlerts).mockResolvedValue([accepted]);
      return accepted;
    });
    render(<DonorAlertInbox />);
    expect(await screen.findByText('Test Hospital')).toBeTruthy();
    expect(screen.queryByText(/Floor 3/)).toBeNull();
    expect(screen.queryByTestId('donor-contact-panel')).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'Accept' }));
    await waitFor(() => expect(respondToDonorAlert).toHaveBeenCalledWith('request-1', 'accept'));
    expect(await screen.findByText(/Floor 3, Room 302/)).toBeTruthy();
    expect(screen.queryByTestId('donor-contact-panel')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Accept' })).toBeNull();
    const link = screen.getByRole('link', { name: 'Get directions in Google Maps' });
    expect(link.getAttribute('href')).toBe('https://www.google.com/maps/dir/?api=1&destination=23.8%2C90.4');
    expect(link.getAttribute('rel')).toBe('noopener noreferrer');
  });

  it('can decline a request', async () => {
    vi.mocked(getDonorAlerts).mockResolvedValue([pending]);
    const declined: DonorAlert = { ...pending, responseStatus: 'DECLINED', canRespond: false };
    vi.mocked(respondToDonorAlert).mockImplementation(async () => {
      vi.mocked(getDonorAlerts).mockResolvedValue([declined]);
      return declined;
    });
    render(<DonorAlertInbox />);
    fireEvent.click(await screen.findByRole('button', { name: 'Decline' }));
    await waitFor(() => expect(respondToDonorAlert).toHaveBeenCalledWith('request-1', 'decline'));
    expect(await screen.findByText('Declined')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'View hospital location' })).toBeNull();
    expect(screen.queryByRole('link', { name: 'Get directions in Google Maps' })).toBeNull();
  });

  it('does not allow responding to a closed request', async () => {
    vi.mocked(getDonorAlerts).mockResolvedValue([{ ...pending, requestStatus: 'EXPIRED', canRespond: false }]);
    render(<DonorAlertInbox />);
    expect(await screen.findByText('Request expired')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Accept' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Decline' })).toBeNull();
  });

  it('loads a read-only map only when a pending donor expands it', async () => {
    vi.mocked(getDonorAlerts).mockResolvedValue([pending]);
    render(<DonorAlertInbox />);
    const button = await screen.findByRole('button', { name: 'View hospital location' });
    expect(screen.queryByTestId('hospital-map')).toBeNull();
    expect(screen.queryByRole('link', { name: 'Get directions in Google Maps' })).toBeNull();
    fireEvent.click(button);
    expect(screen.getByTestId('hospital-map').textContent).toContain('Read-only 23.8,90.4');
    fireEvent.click(screen.getByRole('button', { name: 'Hide hospital location' }));
    expect(screen.queryByTestId('hospital-map')).toBeNull();
  });

  it('handles old alerts without hospital coordinates', async () => {
    vi.mocked(getDonorAlerts).mockResolvedValue([{ ...pending, hospitalLatitude: null, hospitalLongitude: null }]);
    render(<DonorAlertInbox />);
    expect(await screen.findByText('Hospital map unavailable.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'View hospital location' })).toBeNull();
  });

  it('hides travel controls after a request expires even if accepted', async () => {
    vi.mocked(getDonorAlerts).mockResolvedValue([{ ...pending, responseStatus: 'ACCEPTED', requestStatus: 'EXPIRED', canRespond: false }]);
    render(<DonorAlertInbox />);
    expect(await screen.findByText('Request expired')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'View hospital location' })).toBeNull();
    expect(screen.queryByRole('link', { name: 'Get directions in Google Maps' })).toBeNull();
  });

  it('does not request alerts while offline', () => {
    render(<DonorAlertInbox offline />);
    expect(screen.getByText(/Reconnect to receive/)).toBeTruthy();
    expect(getDonorAlerts).not.toHaveBeenCalled();
  });
});
