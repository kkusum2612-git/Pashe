
import { ApiError, request } from '../auth/api';

export type UrgentStatus = 'OPEN' | 'RESERVED' | 'COLLECTED' | 'COMPLETED' | 'CANCELLED' | 'EXPIRED';

export interface UrgentLine {
  medicineId: string;
  medicineName: string;
  quantity: number;
  allowAlternative: boolean;
  alternativeEligible?: boolean;
  userMedicineId: string | null;
}

export interface UrgentOffer {
  requestedId: string;
  offeredId: string | null;
  offeredName: string | null;
  quantity: number;
  estimatedUnitPrice: number | null;
}

export interface PharmacyReply {
  pharmacyId: string;
  shopName: string;
  address: string;
  phone: string;
  distanceKm: number;
  open: boolean;
  openUntil: string | null;
  allAvailable: boolean;
  responseRate: number | null;
  items: UrgentOffer[];
}

export interface UrgentRequest {
  id: string;
  status: UrgentStatus;
  expiresAt: string;
  radiusKm: number;
  invitedCount: number;
  reservedPharmacyId: string | null;
  holdUntil: string | null;
  items: UrgentLine[];
  replies: PharmacyReply[];
  purchases: { requestedId: string; quantity: number; restocked: boolean }[];
}

export interface PharmacyInvitation {
  id: string;
  status: UrgentStatus;
  expiresAt: string;
  holdUntil: string | null;
  hasPrescription: boolean;
  distanceKm: number;
  patientName: string | null;
  patientPhone: string | null;
  items: UrgentLine[];
  reply: UrgentOffer[];
}

export interface AlternativeBrand {
  id: string;
  brandName: string;
  form: string;
}

const path = '/medicine/urgent-requests';

export function getUrgentRequests() {
  return request<UrgentRequest[]>(path);
}

export function createUrgentRequest(data: {
  eventId: string;
  latitude: number;
  longitude: number;
  prescriptionId: string | null;
  items: Omit<UrgentLine, 'medicineName'>[];
}) {
  return request<UrgentRequest>(path, 'POST', data);
}

export function updateUrgentRequest(id: string, action: 'expand' | 'allow-alternatives' | 'reserve' | 'confirm-pickup' | 'cancel', data?: unknown) {
  return request<UrgentRequest>(path + '/' + id + '/' + action, 'POST', data);
}

export function getPharmacyInvitations() {
  return request<PharmacyInvitation[]>(path + '/inbox');
}

export function getUrgentAlternatives(id: string, medicineId: string) {
  return request<AlternativeBrand[]>(path + '/inbox/' + id + '/alternatives/' + medicineId);
}

export function getUrgentPrescriptionPhoto(id: string) {
  return request<Blob>(path + '/inbox/' + id + '/prescription', 'GET', undefined, true, 'blob');
}

export function replyToUrgentRequest(id: string, items: { requestedId: string; offeredId: string | null; quantity: number }[]) {
  return request<PharmacyInvitation>(path + '/inbox/' + id + '/reply', 'PUT', { items });
}

export function markUrgentRequestPickedUp(id: string) {
  return request<PharmacyInvitation>(path + '/inbox/' + id + '/picked-up', 'POST');
}

export function urgentError(error: unknown, fallback: string) {
  if (error instanceof ApiError) {
    if (error.status === 429) return 'The request limit was reached. Try again later.';
    if (error.status === 409) return 'The request, stock, or pickup hold has changed. Check the latest status.';
    if (error.status === 404) return 'This request or pharmacy is no longer available to this account.';
  }
  return fallback;
}

export function pickupTime(value: string) {
  return new Date(value).toLocaleString('en-GB', {
    timeZone: 'Asia/Dhaka', day: 'numeric', month: 'short', hour: 'numeric', minute: '2-digit',
  });
}
