import { request } from '../../auth/api';

export interface DonorAlert {
  requestId: string;
  bloodGroup: string;
  requiredUnits: number;
  hospitalName: string;
  hospitalAddress: string | null;
  hospitalLatitude: number | null;
  hospitalLongitude: number | null;
  urgency: 'NORMAL' | 'URGENT' | 'CRITICAL';
  expiresAt: string;
  distanceKm: number;
  notifiedAt: string;
  responseStatus: 'PENDING' | 'ACCEPTED' | 'DECLINED';
  respondedAt: string | null;
  requestStatus: 'ACTIVE' | 'EXPIRED' | 'FULFILLED';
  canRespond: boolean;
  donationConfirmed?: boolean;
}

export function getDonorAlerts(): Promise<DonorAlert[]> {
  return request<DonorAlert[]>('/blood/donor-alerts');
}

export function respondToDonorAlert(requestId: string, action: 'accept' | 'decline'): Promise<DonorAlert> {
  return request<DonorAlert>(`/blood/donor-alerts/${encodeURIComponent(requestId)}/${action}`, 'POST', {});
}
