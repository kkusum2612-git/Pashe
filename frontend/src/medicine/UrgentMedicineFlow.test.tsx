
// @vitest-environment jsdom

import { cleanup, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, expect, it, vi } from 'vitest';
import type { Coordinates } from '../shared/location/types';
import UrgentMedicinePage from './UrgentMedicinePage';
import UrgentPharmacyInbox from './UrgentPharmacyInbox';
import type { UrgentOffer, UrgentStatus } from './urgentMedicineApi';

vi.mock('../shared/location/LocationPicker', () => ({
  default: ({ onChange }: { onChange: (value: Coordinates) => void }) => (
    <button type="button" onClick={() => onChange({ latitude: 23.7, longitude: 90.4 })}>Select demo location</button>
  ),
}));

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

it('lets a patient request medicine, a pharmacy reply, and both accounts complete pickup', async () => {
  const user = userEvent.setup();
  const path = '/api/v1/medicine/urgent-requests';
  const lines = [{
    medicineId: 'catalog-rx', medicineName: 'Demo Rx', quantity: 3,
    allowAlternative: true, userMedicineId: 'user-medicine',
  }];
  const expires = '2026-12-18T16:00:00+06:00';
  const hold = '2026-12-18T16:30:00+06:00';
  let sent = false;
  let status: UrgentStatus = 'OPEN';
  let reply: UrgentOffer[] = [];
  const patientView = () => ({
    id: 'urgent-1', status, expiresAt: expires, holdUntil: hold,
    reservedPharmacyId: status === 'OPEN' ? null : 'shop-1', radiusKm: 2, invitedCount: 1,
    items: lines,
    replies: reply.length ? [{
      pharmacyId: 'shop-1', shopName: 'Demo Pharmacy', address: 'Demo address', phone: '01712345678',
      distanceKm: 0.5, open: true, openUntil: hold, allAvailable: false, responseRate: 100, items: reply,
    }] : [],
    purchases: status === 'COMPLETED' ? [{ requestedId: 'catalog-rx', quantity: 2, restocked: true }] : [],
  });
  const inbox = () => ({
    id: 'urgent-1', status, expiresAt: expires, holdUntil: hold, distanceKm: 0.5,
    hasPrescription: true, patientName: status !== 'OPEN' ? 'Demo Patient' : null,
    items: lines, reply,
  });
  const fetcher = vi.fn(async (url: string, init?: RequestInit) => {
    const method = init?.method ?? 'GET';
    if (url.endsWith('/auth/csrf')) return json({ token: 'synthetic' });
    if (url.includes('/catalog?')) return json([{
      id: 'catalog-rx', brandName: 'Demo Rx', form: 'Tablet', prescriptionOnly: true,
    }]);
    if (url.endsWith('/my-medicines')) return json([{
      id: 'user-medicine', medicineId: 'catalog-rx', medicineName: 'Demo Rx', status: 'ACTIVE', prescriptionId: null,
    }]);
    if (url.endsWith('/prescriptions')) return json([{ id: 'rx-1', doctorName: 'Demo Doctor', prescriptionDate: '2026-12-18' }]);
    if (url === path && method === 'GET') return json(sent ? [patientView()] : []);
    if (url === path && method === 'POST') {
      sent = true;
      return json(patientView(), 201);
    }
    if (url === path + '/inbox') return json([inbox()]);
    if (url === path + '/inbox/urgent-1/alternatives/catalog-rx') {
      return json([{ id: 'alternate', brandName: 'Equivalent Demo Brand', form: 'Tablet' }]);
    }
    if (url === path + '/inbox/urgent-1/reply' && method === 'PUT') {
      const input = JSON.parse(String(init?.body)).items[0];
      reply = [{ ...input, offeredName: 'Equivalent Demo Brand', estimatedUnitPrice: 10 }];
      return json(inbox());
    }
    if (url === path + '/urgent-1/reserve') {
      status = 'RESERVED';
      return json(patientView());
    }
    if (url === path + '/inbox/urgent-1/picked-up') {
      status = 'COLLECTED';
      return json(inbox());
    }
    if (url === path + '/urgent-1/confirm-pickup') {
      status = 'COMPLETED';
      return json(patientView());
    }
    throw new Error('Unexpected request ' + method + ' ' + url);
  });
  vi.stubGlobal('fetch', fetcher);

  const send = render(<UrgentMedicinePage offline={false} />);
  const refillOption = await screen.findByRole('option', { name: /^Demo Rx$/ });
  await user.selectOptions(screen.getByLabelText('Refill from My Medicines'), refillOption);
  await user.click(screen.getByRole('button', { name: 'Add for refill' }));
  const quantity = screen.getByLabelText('Quantity of Demo Rx');
  await user.clear(quantity);
  await user.type(quantity, '3');
  await user.click(screen.getByLabelText('Accept an equivalent brand'));
  await user.selectOptions(screen.getByLabelText('Prescription', { exact: true }), 'rx-1');
  await user.click(screen.getByRole('button', { name: 'Select demo location' }));
  await user.click(screen.getByRole('button', { name: 'Send urgent request' }));
  expect(await screen.findByText('Waiting for pharmacy replies')).toBeTruthy();
  const sentRequest = fetcher.mock.calls.find(([url, init]) => url === path && init?.method === 'POST');
  expect(JSON.parse(String(sentRequest?.[1]?.body))).toMatchObject({
    latitude: 23.7, longitude: 90.4, prescriptionId: 'rx-1',
    items: [{ medicineId: 'catalog-rx', userMedicineId: 'user-medicine', quantity: 3, allowAlternative: true }],
  });
  send.unmount();

  const pharmacy = render(<UrgentPharmacyInbox offline={false} />);
  const available = await screen.findByLabelText('Available quantity for Demo Rx');
  await user.clear(available);
  await user.type(available, '2');
  await user.click(screen.getByRole('button', { name: 'Find equivalent brands for Demo Rx' }));
  const brand = await screen.findByRole('option', { name: 'Equivalent Demo Brand · Tablet' });
  await user.selectOptions(screen.getByLabelText('Brand offered for Demo Rx'), brand);
  await user.click(screen.getByRole('button', { name: 'Send pharmacy reply' }));
  expect(await screen.findByText('Reply sent. The patient can now view availability.')).toBeTruthy();
  expect(reply[0]).toMatchObject({ offeredId: 'alternate', quantity: 2 });
  pharmacy.unmount();

  const reserve = render(<UrgentMedicinePage offline={false} />);
  await user.click(await screen.findByRole('button', { name: 'Reserve for pickup' }));
  expect(await screen.findByText('Pickup reserved')).toBeTruthy();
  reserve.unmount();

  const pickup = render(<UrgentPharmacyInbox offline={false} />);
  expect(await screen.findByText('Demo Patient')).toBeTruthy();
  await user.click(screen.getByRole('button', { name: 'Mark picked up' }));
  expect(await screen.findByText('Pickup recorded. The patient can confirm their quantities.')).toBeTruthy();
  pickup.unmount();

  render(<UrgentMedicinePage offline={false} />);
  await user.click(await screen.findByRole('button', { name: 'Confirm pickup' }));
  expect(await screen.findByText(/2 collected.*Updated in My Medicines/)).toBeTruthy();
});
