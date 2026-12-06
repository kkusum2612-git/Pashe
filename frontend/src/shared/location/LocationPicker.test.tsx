// @vitest-environment jsdom
import { cleanup, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, expect, it, vi } from 'vitest';
import LocationPicker from './LocationPicker';
import { searchLocations } from './api';
vi.mock('./api', () => ({ searchLocations: vi.fn() }));
vi.mock('./LocationMap', () => ({ default: () => null }));
const originalGeolocation = Object.getOwnPropertyDescriptor(navigator, 'geolocation');
afterEach(() => {
  cleanup(); vi.restoreAllMocks(); vi.unstubAllGlobals();
  if (originalGeolocation) Object.defineProperty(navigator, 'geolocation', originalGeolocation);
  else Reflect.deleteProperty(navigator, 'geolocation');
});

it('accepts manual coordinates and rejects out-of-range values', async () => {
  const user = userEvent.setup();
  const onChange = vi.fn();
  render(<LocationPicker value={null} onChange={onChange} />);
  await user.click(screen.getByRole('button', { name: 'Enter coordinates' }));
  await user.type(screen.getByLabelText('Latitude'), '91');
  await user.type(screen.getByLabelText('Longitude'), '90');
  await user.click(screen.getByRole('button', { name: 'Use coordinates' }));
  expect(onChange).not.toHaveBeenCalled();
  await user.clear(screen.getByLabelText('Latitude'));
  await user.type(screen.getByLabelText('Latitude'), '23.8');
  await user.click(screen.getByRole('button', { name: 'Use coordinates' }));
  expect(onChange).toHaveBeenCalledWith({ latitude: 23.8, longitude: 90 }, undefined);
});

it('selects a search result', async () => {
  const user = userEvent.setup();
  const onChange = vi.fn();
  vi.mocked(searchLocations).mockResolvedValue([{ label: 'Demo Hospital', latitude: 23.8, longitude: 90.4 }]);
  render(<LocationPicker value={null} onChange={onChange} />);
  await user.type(screen.getByLabelText('Search location by name'), 'Demo Hospital');
  await user.click(screen.getByRole('button', { name: /^Search$/ }));
  await user.click(await screen.findByRole('button', { name: 'Demo Hospital' }));
  expect(onChange).toHaveBeenCalledWith({ latitude: 23.8, longitude: 90.4 }, 'Demo Hospital');
});

it('uses browser coordinates after permission is granted', async () => {
  const user = userEvent.setup();
  const onChange = vi.fn();
  Object.defineProperty(navigator, 'geolocation', { configurable: true, value: {
    getCurrentPosition: (success: PositionCallback) => success({ coords: { latitude: 23.8, longitude: 90.4 } } as GeolocationPosition),
  }});
  render(<LocationPicker value={null} onChange={onChange} />);
  await user.click(screen.getByRole('button', { name: 'Use my current location' }));
  expect(onChange).toHaveBeenCalledWith({ latitude: 23.8, longitude: 90.4 });
});

it('offers other input methods if location permission is denied', async () => {
  const user = userEvent.setup();
  const onChange = vi.fn();
  Object.defineProperty(navigator, 'geolocation', { configurable: true, value: {
    getCurrentPosition: (_success: PositionCallback, failure: PositionErrorCallback) => failure({ code: 1 } as GeolocationPositionError),
  }});
  render(<LocationPicker value={null} onChange={onChange} />);
  await user.click(screen.getByRole('button', { name: 'Use my current location' }));
  expect(await screen.findByText(/permission denied/i)).toBeTruthy();
  await user.click(screen.getByRole('button', { name: 'Enter coordinates' }));
  expect(screen.getByLabelText('Latitude')).toBeTruthy();
  expect(onChange).not.toHaveBeenCalled();
});
