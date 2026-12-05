import { request } from '../../auth/api';
import type { LocationResult } from './types';

// Reuse Pashe's authenticated geocoder until the team extracts a shared endpoint.
export function searchLocations(query: string): Promise<LocationResult[]> {
  return request<LocationResult[]>(
    `/ambulance/fare/locations?query=${encodeURIComponent(query)}`
  );
}
