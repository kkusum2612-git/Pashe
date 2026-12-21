// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import TripHistoryPage from './TripHistoryPage';

vi.mock('../../shared/i18n/useLanguage', () => ({ useLanguage: () => ({ t: (en: string) => en }) }));
vi.mock('../booking/api', () => ({ bookingApi: { getMyBookings: vi.fn() } }));
vi.mock('../../auth/api', () => ({ request: async () => ({ stars: 4 }), ApiError: Error }));
vi.mock('../booking/useBookingPolling', () => ({
  useBookingPolling: () => ({
    data: ['COMPLETED', 'CANCELLED', 'ASSIGNED'].map(status => ({
      id: status, status, pickup: { address: 'Home' }, destination: { address: status },
      createdAt: '2026-12-18T08:00:00Z',
      fare: { currency: 'BDT', baseFare: 500, distanceCharge: 140, totalFare: 640 }
    })),
    stale: false
  })
}));
afterEach(cleanup);

it('filters past trips and removes completed trip actions when cancelled is selected', async () => {
  render(<TripHistoryPage offline={false} />);
  expect(await screen.findByText(/4\/5/)).toBeTruthy();
  expect(screen.queryByText(/Home → ASSIGNED/)).toBeNull();
  fireEvent.change(screen.getByLabelText('Trip status'), { target: { value: 'CANCELLED' } });
  expect(screen.getByText(/Home → CANCELLED/)).toBeTruthy();
  expect(screen.queryByText(/Download receipt/)).toBeNull();
  fireEvent.change(screen.getByLabelText('Trip status'), { target: { value: 'EXPIRED' } });
  expect(screen.getByText('No trips match this status.')).toBeTruthy();
});
