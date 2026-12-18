import { request } from '../../auth/api';
import type { BloodRequest } from '../request/types';

export interface DonationRecord {
  id: string;
  requestId: string;
  donationDate: string;
  confirmedAt: string;
  bloodGroup: string;
  hospitalName: string;
  units: number;
}
export interface DonationHistoryData {
  donations: DonationRecord[];
  lastDonationDate: string | null;
  nextEligibleDate: string | null;
  cooldownDays: number;
  hasProfile: boolean;
}
export function issueDonationCode(requestId: string) {
  return request<{ code: string }>(`/blood/donor-alerts/${encodeURIComponent(requestId)}/donation-code`, 'POST', {});
}
export function confirmDonation(requestId: string, code: string) {
  return request<BloodRequest>(`/blood/requests/${encodeURIComponent(requestId)}/confirm-donation`, 'POST', { code });
}
export function getDonationHistory() {
  return request<DonationHistoryData>('/blood/donations');
}
export function downloadCertificate(id: string) {
  return request<Blob>(`/blood/donations/${encodeURIComponent(id)}/certificate`, 'GET', undefined, true, 'blob');
}
