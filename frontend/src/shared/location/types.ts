export interface Coordinates {
  latitude: number;
  longitude: number;
}

export interface LocationResult extends Coordinates {
  label: string;
}

export function coordinatesFrom(latitude: unknown, longitude: unknown): Coordinates | null {
  if (typeof latitude !== 'number' || typeof longitude !== 'number' ||
      !Number.isFinite(latitude) || !Number.isFinite(longitude) ||
      latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) return null;
  return { latitude, longitude };
}
