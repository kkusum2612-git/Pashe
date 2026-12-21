// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { request } from '../../auth/api';
import type { BookingResponse } from '../booking/types';
import TripHistory from './TripHistory';

vi.mock('../../shared/i18n/useLanguage', () => ({ useLanguage: () => ({ t: (en: string) => en }) }));
vi.mock('../../auth/api', () => ({ request: vi.fn(), ApiError: Error }));
afterEach(() => { cleanup(); vi.resetAllMocks(); });

const trip = {
  id: 'a', status: 'COMPLETED', createdAt: '2026-12-18T08:00:00Z',
  pickup: { address: 'Home' }, destination: { address: 'Clinic' },
  fare: { currency: 'BDT', totalFare: 640 }
} as BookingResponse;

it('lists cancelled trips without receipt or rating controls and skips active trips', () => {
  const cancelled = { ...trip, status: 'CANCELLED' as const };
  const select = vi.fn();
  render(<TripHistory bookings={[cancelled, { ...trip, id: 'b', status: 'ASSIGNED' }]}
    selected={cancelled} onSelect={select} disabled={false} />);
  fireEvent.click(screen.getByRole('button'));
  expect(select).toHaveBeenCalledWith('a');
  expect(request).not.toHaveBeenCalled();
});

it('submits once and displays the saved rating', async () => {
  vi.mocked(request).mockResolvedValueOnce({ stars: null }).mockResolvedValueOnce(undefined);
  render(<TripHistory bookings={[trip]} selected={trip} onSelect={vi.fn()} disabled={false} />);
  fireEvent.change(await screen.findByRole('combobox'), { target: { value: '5' } });
  fireEvent.click(screen.getByText('Submit rating'));
  expect(await screen.findByText(/5\/5/)).toBeTruthy();
  expect(request).toHaveBeenLastCalledWith('/ambulance/history/a/rating/5', 'POST');
  expect(screen.queryByRole('combobox')).toBeNull();
});

it('keeps a previous rating and offers a receipt', async () => {
  vi.mocked(request).mockResolvedValueOnce({ stars: 3 });
  render(<TripHistory bookings={[trip]} selected={trip} onSelect={vi.fn()} disabled={false} />);
  expect(await screen.findByText(/3\/5/)).toBeTruthy();
  expect(screen.getByText('Download receipt (PDF)')).toBeTruthy();
  expect(screen.queryByRole('combobox')).toBeNull();
});
