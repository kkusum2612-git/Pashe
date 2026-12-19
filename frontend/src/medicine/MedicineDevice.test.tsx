
// @vitest-environment jsdom
import { act, cleanup, render, renderHook, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, expect, it, vi } from 'vitest';
import { confirmMedicineSync, getReminderPlan, recordDose } from './api';
import type { DoseRecord, ScheduledDose } from './types';
import { readQueuedDoses } from './medicineDeviceStore';
import { useMedicineDevice } from './useMedicineDevice';
import MedicineReminderPanel from './MedicineReminderPanel';

vi.mock('./api', () => ({
  confirmMedicineSync: vi.fn(async () => {}),
  getReminderPlan: vi.fn(async () => ({ timezone: 'Asia/Dhaka', doses: [] })),
  recordDose: vi.fn(async () => ({ eventId: 'event' })),
}));

afterEach(() => {
  cleanup();
  localStorage.clear();
  vi.clearAllMocks();
});

it('keeps offline actions for the original account and sends each saved event after reconnecting', async () => {
  const onSync = vi.fn();
  const record: DoseRecord = {
    eventId: 'event', medicineId: 'medicine', scheduleDate: '2026-12-18', slot: 'MORNING',
    action: 'TAKEN', skipReason: null, recordedAt: '2026-12-18T08:00:00+06:00',
  };
  const first = renderHook(() => useMedicineDevice('patient', true, 0, onSync));
  await act(async () => { await first.result.current.submit(record); });
  expect(readQueuedDoses('patient')).toEqual([{ record }]);
  expect(recordDose).not.toHaveBeenCalled();
  first.unmount();

  const other = renderHook(() => useMedicineDevice('different-account', false, 0, onSync));
  await waitFor(() => expect(getReminderPlan).toHaveBeenCalled());
  expect(recordDose).not.toHaveBeenCalled();
  other.unmount();

  renderHook(() => useMedicineDevice('patient', false, 0, onSync));
  await waitFor(() => expect(readQueuedDoses('patient')).toHaveLength(0));
  expect(recordDose).toHaveBeenCalledExactlyOnceWith(record);
  expect(onSync).toHaveBeenCalledOnce();
  expect(confirmMedicineSync).toHaveBeenCalled();
});

it('groups reminders in the same slot and holds them for ten minutes on snooze', async () => {
  const user = userEvent.setup();
  const scheduledAt = '2026-12-18T08:00:00+06:00';
  const now = Date.parse(scheduledAt);
  const first: ScheduledDose = {
    doseId: 'first', userMedicineId: 'm1', medicineName: 'Synthetic Alpha',
    scheduleDate: '2026-12-18', slot: 'MORNING', scheduledAt, fastingConflict: false,
    quantity: 1, unit: 'tablet', mealTiming: 'AFTER_MEAL', critical: false,
  };
  const plan = { timezone: 'Asia/Dhaka', doses: [first, {
    ...first, doseId: 'second', userMedicineId: 'm2', medicineName: 'Synthetic Beta',
  }], savedAt: now };
  const props = { account: 'patient', plan, queued: [], syncedDoses: [], submit: vi.fn(), onSaved: vi.fn() };
  const view = render(<MedicineReminderPanel {...props} now={now} />);
  expect(screen.getAllByRole('button', { name: 'Snooze 10 minutes' })).toHaveLength(1);
  expect(screen.getByText(/Synthetic Alpha/)).toBeTruthy();
  expect(screen.getByText(/Synthetic Beta/)).toBeTruthy();
  await user.click(screen.getByRole('button', { name: 'Snooze 10 minutes' }));
  expect(screen.queryByText(/Synthetic Alpha/)).toBeNull();
  view.rerender(<MedicineReminderPanel {...props} now={now + 600_000} />);
  expect(screen.getByText(/Synthetic Alpha/)).toBeTruthy();
});
