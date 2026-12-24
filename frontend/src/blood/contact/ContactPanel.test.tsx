// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import ContactPanel from './ContactPanel';
import { getContacts, setContactConsent } from './api';
import type { ContactView } from './api';

vi.mock('./api', () => ({ getContacts: vi.fn(), setContactConsent: vi.fn() }));
const clipboardDescriptor = Object.getOwnPropertyDescriptor(navigator, 'clipboard');
afterEach(() => {
  cleanup();
  vi.resetAllMocks();
  if (clipboardDescriptor) Object.defineProperty(navigator, 'clipboard', clipboardDescriptor);
  else Reflect.deleteProperty(navigator, 'clipboard');
});

const base: ContactView = {
  sharingEnabled: false, canShare: true,
  contacts: [
    { name: 'First donor', phone: '01700000002', confirmed: false },
    { name: 'Second donor', phone: null, confirmed: false },
    { name: null, phone: null, confirmed: true },
    { name: null, phone: null, confirmed: false },
  ],
};

describe('consent-based contact sharing', () => {
  it('lists accepted donors individually and supports copy and phone links', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText } });
    vi.mocked(getContacts).mockResolvedValue(base);
    render(<ContactPanel role="requester" requestId="request-1" />);
    expect(await screen.findByText('First donor')).toBeTruthy();
    expect(screen.getByText('Second donor')).toBeTruthy();
    expect(screen.getByText('Donor 3')).toBeTruthy();
    expect(screen.getByText('Confirmed')).toBeTruthy();
    expect(screen.getByText('Phone number not available.')).toBeTruthy();
    expect(screen.getByText('Contact details have not been shared.')).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Call' }).getAttribute('href')).toBe('tel:01700000002');
    fireEvent.click(screen.getByRole('button', { name: 'Copy number' }));
    await waitFor(() => expect(writeText).toHaveBeenCalledWith('01700000002'));
    expect(await screen.findByText('Number copied')).toBeTruthy();
  });

  it('allows each donor to opt in and revoke without changing acceptance', async () => {
    const initial: ContactView = { sharingEnabled: false, canShare: true, contacts: [{ name: 'Requester name', phone: '01700000001', confirmed: false }] };
    vi.mocked(getContacts).mockResolvedValue(initial);
    vi.mocked(setContactConsent).mockImplementation(async (_role, _id, enabled) => {
      const updated = { ...initial, sharingEnabled: enabled };
      vi.mocked(getContacts).mockResolvedValue(updated);
      return updated;
    });
    render(<ContactPanel role="donor" requestId="request-2" />);
    await screen.findByText('Requester name');
    const consent = screen.getByRole('checkbox') as HTMLInputElement;
    expect(consent.checked).toBe(false);
    fireEvent.click(consent);
    await waitFor(() => expect(consent.checked).toBe(true));
    expect(setContactConsent).toHaveBeenCalledWith('donor', 'request-2', true);
    await waitFor(() => expect(consent.disabled).toBe(false));
    fireEvent.click(consent);
    await waitFor(() => expect(consent.checked).toBe(false));
    expect(setContactConsent).toHaveBeenCalledWith('donor', 'request-2', false);
  });

  it('removes contact data immediately when the user goes offline', async () => {
    vi.mocked(getContacts).mockResolvedValue(base);
    const { rerender } = render(<ContactPanel role="requester" requestId="request-1" />);
    await screen.findByText('01700000002');
    rerender(<ContactPanel role="requester" requestId="request-1" offline />);
    expect(screen.queryByText('01700000002')).toBeNull();
    expect(screen.queryByRole('button', { name: 'Copy number' })).toBeNull();
  });

  it('shows no contact actions after sharing has ended', async () => {
    vi.mocked(getContacts).mockResolvedValue({ sharingEnabled: false, canShare: false, contacts: [{ name: null, phone: null, confirmed: true }] });
    render(<ContactPanel role="requester" requestId="request-3" />);
    expect(await screen.findByText('Contact sharing has ended.')).toBeTruthy();
    expect(screen.queryByRole('checkbox')).toBeNull();
    expect(screen.queryByRole('link', { name: 'Call' })).toBeNull();
  });
});
