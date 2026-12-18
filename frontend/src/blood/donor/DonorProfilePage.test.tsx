// @vitest-environment jsdom

import {
  cleanup,
  fireEvent,
  render,
  screen,
} from '@testing-library/react';

import userEvent from '@testing-library/user-event';

import {
  afterEach,
  describe,
  expect,
  it,
  vi,
} from 'vitest';

import DonorProfilePage from './DonorProfilePage';
import type { DonorProfile } from './api';

const existingProfile: DonorProfile = {
  userId: 'test-user',
  bloodGroup: 'B+',
  area: 'Mirpur, Dhaka',
  latitude: 23.8,
  longitude: 90.36,
  lastDonationDate: '2020-01-15',
  available: true,
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
};

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      'Content-Type': 'application/json',
    },
  });
}

function installApi(
  respondTo: (url: string, init?: RequestInit) => Response
) {
  const fetchMock = vi.fn(
    (url: string, init?: RequestInit) =>
      Promise.resolve(respondTo(url, init))
  );

  vi.stubGlobal('fetch', fetchMock);

  return fetchMock;
}

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('donor profile', () => {

  it('loads and displays an existing profile', async () => {
    installApi(() => jsonResponse(existingProfile));

    render(<DonorProfilePage bloodGroup="B+" />);

    await screen.findByText('Blood group from medical information:');
    expect(screen.getByText('B+')).toBeTruthy();
    expect(screen.queryByRole('combobox', { name: /Blood group/i })).toBeNull();

    expect(screen.queryByLabelText('Area')).toBeNull();
    expect(screen.getByText('Mirpur, Dhaka')).toBeTruthy();

    expect(
      (screen.getByLabelText('Last donation date') as HTMLInputElement).value
    ).toBe('2020-01-15');

    expect(
      (screen.getByRole('checkbox') as HTMLInputElement).checked
    ).toBe(true);
  });

  it('creates a new donor profile', async () => {
    const user = userEvent.setup();

    const fetchMock = installApi((url, init) => {
      if (url.endsWith('/auth/csrf')) {
        return jsonResponse({ token: 'csrf-token' });
      }

      if (url.endsWith('/blood/donor-profile')) {
        if (init?.method === 'PATCH') {
          return jsonResponse({
            ...existingProfile,
            ...JSON.parse(String(init.body)),
          });
        }

        return new Response(null, { status: 404 });
      }

      throw new Error(`Unexpected API request: ${url}`);
    });

    render(<DonorProfilePage bloodGroup="O+" />);
    await screen.findByText('Blood group from medical information:');

    await user.click(screen.getByRole('button', { name: 'Enter coordinates' }));
    await user.type(screen.getByLabelText('Latitude'), '23.87');
    await user.type(screen.getByLabelText('Longitude'), '90.4');
    await user.click(screen.getByRole('button', { name: 'Use coordinates' }));

    await user.click(screen.getByRole('checkbox'));

    await user.click(
      screen.getByRole('button', {
        name: /Save donor profile/i,
      })
    );

    expect(
      await screen.findByText('Donor profile saved successfully.')
    ).toBeTruthy();

    const saveCall = fetchMock.mock.calls.find(
      ([url, init]) =>
        url.endsWith('/blood/donor-profile') &&
        init?.method === 'PATCH'
    );

    expect(saveCall).toBeDefined();

    expect(
      JSON.parse(String(saveCall?.[1]?.body))
    ).toEqual({
      bloodGroup: 'O+',
      area: '23.87000, 90.40000',
      lastDonationDate: null,
      available: true,
      latitude: 23.87,
      longitude: 90.4,
    });
  });

  it('replaces the saved area when a different search result is selected', async () => {
    const user = userEvent.setup();
    const fetchMock = installApi((url, init) => {
      if (url.endsWith('/auth/csrf')) return jsonResponse({ token: 'csrf-token' });
      if (url.includes('/ambulance/fare/locations?')) {
        return jsonResponse([{ label: 'Kafrul, Dhaka', latitude: 23.79, longitude: 90.38 }]);
      }
      if (init?.method === 'PATCH') {
        return jsonResponse({ ...existingProfile, ...JSON.parse(String(init.body)) });
      }
      return jsonResponse(existingProfile);
    });
    render(<DonorProfilePage bloodGroup="B+" />);
    await user.type(await screen.findByLabelText('Search location by name'), 'Kafrul');
    await user.click(screen.getByRole('button', { name: /^Search$/ }));
    await user.click(await screen.findByRole('button', { name: 'Kafrul, Dhaka' }));
    await user.click(screen.getByRole('button', { name: /Save donor profile/i }));
    expect(await screen.findByText('Donor profile saved successfully.')).toBeTruthy();
    const saveCall = fetchMock.mock.calls.find(([, init]) => init?.method === 'PATCH');
    expect(JSON.parse(String(saveCall?.[1]?.body))).toMatchObject({
      area: 'Kafrul, Dhaka', latitude: 23.79, longitude: 90.38,
    });
  });

  it('updates the donation date and availability', async () => {
    const user = userEvent.setup();

    const fetchMock = installApi((url, init) => {
      if (url.endsWith('/auth/csrf')) {
        return jsonResponse({ token: 'csrf-token' });
      }

      if (init?.method === 'PATCH') {
        return jsonResponse({
          ...existingProfile,
          ...JSON.parse(String(init.body)),
        });
      }

      return jsonResponse(existingProfile);
    });

    render(<DonorProfilePage bloodGroup="B+" />);

    fireEvent.change(
      await screen.findByLabelText('Last donation date'),
      { target: { value: '2021-02-15' } }
    );

    await user.click(screen.getByRole('checkbox'));

    await user.click(
      screen.getByRole('button', {
        name: /Save donor profile/i,
      })
    );

    expect(
      await screen.findByText('Donor profile saved successfully.')
    ).toBeTruthy();

    const saveCall = fetchMock.mock.calls.find(
      ([url, init]) =>
        url.endsWith('/blood/donor-profile') &&
        init?.method === 'PATCH'
    );

    expect(
      JSON.parse(String(saveCall?.[1]?.body))
    ).toEqual({
      bloodGroup: 'B+',
      area: 'Mirpur, Dhaka',
      lastDonationDate: '2021-02-15',
      available: false,
      latitude: 23.8,
      longitude: 90.36,
    });
  });

  it('displays an error when loading fails', async () => {
    installApi(() => new Response(null, { status: 500 }));

    render(<DonorProfilePage bloodGroup="B+" />);

    const alert = await screen.findByRole('alert');

    expect(alert.textContent).toContain(
      'Unable to load donor profile.'
    );

    expect(
      screen.getByRole('button', { name: 'Try again' })
    ).toBeTruthy();
  });

  it('displays an error when saving fails', async () => {
    const user = userEvent.setup();

    installApi((url, init) => {
      if (url.endsWith('/auth/csrf')) {
        return jsonResponse({ token: 'csrf-token' });
      }

      if (init?.method === 'PATCH') {
        return new Response(null, { status: 500 });
      }

      return jsonResponse(existingProfile);
    });

    render(<DonorProfilePage bloodGroup="B+" />);

    await user.click(
      await screen.findByRole('button', {
        name: /Save donor profile/i,
      })
    );

    expect(
      (await screen.findByRole('alert')).textContent
    ).toContain('Unable to save your profile.');
  });

  it('prevents submission while offline', async () => {
    installApi(() => jsonResponse(existingProfile));

    render(<DonorProfilePage bloodGroup="B+" offline />);

    const button = await screen.findByRole('button', {
      name: /Save donor profile/i,
    }) as HTMLButtonElement;

    expect(button.disabled).toBe(true);
  });
});