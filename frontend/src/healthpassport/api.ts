import { request } from '../auth/api';
import type { HealthPassport, PassportInput, PassportOwnerView } from './types';

const ownerPath = '/health-passport/me';
export const getPassport = () => request<PassportOwnerView>(ownerPath);
export const savePassport = (input: PassportInput) => request<PassportOwnerView>(ownerPath, 'PUT', input);
export const issuePassportToken = () => request<{ token: string }>(`${ownerPath}/token`, 'POST', {});
export const revokePassportToken = () => request<void>(`${ownerPath}/token`, 'DELETE');

export function isNotFound(error: unknown): boolean {
  return typeof error === 'object' && error !== null && 'status' in error && error.status === 404;
}

export async function getEmergencyPassport(token: string, signal: AbortSignal): Promise<HealthPassport | null> {
  if (!/^[A-Za-z0-9_-]{43}$/.test(token)) return null;
  const response = await fetch('/api/v1/health-passport/emergency', {
    method: 'GET', credentials: 'omit', cache: 'no-store', referrerPolicy: 'no-referrer',
    headers: { Accept: 'application/json', 'X-Passport-Token': token }, signal,
  });
  if (response.status === 404) return null;
  if (!response.ok || !response.headers.get('content-type')?.includes('application/json')) {
    throw new Error('Emergency passport unavailable');
  }
  return response.json() as Promise<HealthPassport>;
}
