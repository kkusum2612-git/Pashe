
import type {
  Coordinates,
  FareResponse
} from '../fare/types';

export type BookingStatus =
  | 'SEARCHING'
  | 'ASSIGNED'
  | 'ARRIVED'
  | 'IN_PROGRESS'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'EXPIRED';

export type BookingOfferStatus =
  | 'PENDING'
  | 'ACCEPTED'
  | 'DECLINED'
  | 'EXPIRED'
  | 'WITHDRAWN';

export interface BookingLocation {
  address: string;
  coordinates: Coordinates;
}

export interface BookingEquipment {
  equipmentName: string;
  quantity: number;
}

export interface CreateBookingRequest {
  pickup: BookingLocation;
  destination: BookingLocation;
  requiredEquipment: BookingEquipment[];
  expectedTotalFare: number;
}

export interface CreatedBooking {
  id: string;
}

export interface AssignedAmbulance {
  ambulanceId: string;
  registrationNumber: string;
  vehicleName: string;
  vehicleType: string;
}

export interface BookingEvent {
  id: string;
  eventType: string;
  description: string;
  createdAt: string;
}

export interface BookingResponse {
  id: string;
  status: BookingStatus;

  pickup: BookingLocation;
  destination: BookingLocation;

  requiredEquipment: BookingEquipment[];

  fare: FareResponse;

  assignedAmbulance: AssignedAmbulance | null;

  broadcastRound: number;
  searchRadiusKm: number;
  nextBroadcastAt: string | null;

  createdAt: string;
  assignedAt: string | null;
  arrivedAt: string | null;
  startedAt: string | null;
  completedAt: string | null;
  cancelledAt: string | null;

  cancellationReason: string | null;

  events: BookingEvent[];
}

export interface BookingOffer {
  offerId: string;
  bookingId: string;
  ambulanceId: string;

  status: BookingOfferStatus;

  pickup: BookingLocation;
  destination: BookingLocation;

  requiredEquipment: BookingEquipment[];

  fare: FareResponse;

  distanceFromPickupKm: number;
  broadcastRound: number;

  offeredAt: string;
  expiresAt: string;
}

export interface AmbulanceLocation {
  ambulanceId: string;
  coordinates: Coordinates;
  updatedAt: string;
}

export interface BookingErrorResponse {
  code: string;
  message: string;
  currentFare: FareResponse | null;
}

export function isTerminalBooking(
  status: BookingStatus
): boolean {
  return (
    status === 'COMPLETED' ||
    status === 'CANCELLED' ||
    status === 'EXPIRED'
  );
}

export function canCancelBooking(
  status: BookingStatus
): boolean {
  return (
    status === 'SEARCHING' ||
    status === 'ASSIGNED' ||
    status === 'ARRIVED'
  );
}
