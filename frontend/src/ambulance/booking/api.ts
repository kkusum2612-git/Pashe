
import { ApiError, request } from '../../auth/api';

import type {
  Coordinates,
  FareResponse
} from '../fare/types';

import type {
  AmbulanceLocation,
  BookingOffer,
  BookingResponse,
  CreateBookingRequest,
  CreatedBooking
} from './types';

const bookings = '/ambulance/bookings';
const operator = '/ambulance/operator';

export const bookingApi = {

  createBooking: (data: CreateBookingRequest) =>
    request<CreatedBooking>(
      bookings,
      'POST',
      data
    ),

  getMyBookings: () =>
    request<BookingResponse[]>(
      `${bookings}/my`
    ),

  getBooking: (id: string) =>
    request<BookingResponse>(
      `${bookings}/${id}`
    ),

  cancelBooking: (
    id: string,
    reason: string
  ) =>
    request<void>(
      `${bookings}/${id}/cancel`,
      'POST',
      { reason }
    ),

  getMyOffers: () =>
    request<BookingOffer[]>(
      `${operator}/offers`
    ),

  acceptOffer: (
    bookingId: string,
    offerId: string
  ) =>
    request<void>(
      `${bookings}/${bookingId}/offers/${offerId}/accept`,
      'POST'
    ),

  declineOffer: (
    bookingId: string,
    offerId: string
  ) =>
    request<void>(
      `${bookings}/${bookingId}/offers/${offerId}/decline`,
      'POST'
    ),

  getMyTrips: () =>
    request<BookingResponse[]>(
      `${operator}/trips`
    ),

  markArrived: (id: string) =>
    request<void>(
      `${bookings}/${id}/arrive`,
      'POST'
    ),

  startTrip: (id: string) =>
    request<void>(
      `${bookings}/${id}/start`,
      'POST'
    ),

  completeTrip: (id: string) =>
    request<void>(
      `${bookings}/${id}/complete`,
      'POST'
    ),

  updateLocation: (
    ambulanceId: string,
    coordinates: Coordinates
  ) =>
    request<AmbulanceLocation>(
      `${operator}/${ambulanceId}/location`,
      'PUT',
      { coordinates }
    ),

  getMyLocation: (ambulanceId: string) =>
    request<AmbulanceLocation>(
      `${operator}/${ambulanceId}/location`
    )
};

export function getChangedFare(
  error: unknown
): FareResponse | null {

  if (
    !(error instanceof ApiError) ||
    error.status !== 409 ||
    typeof error.body !== 'object' ||
    error.body === null
  ) {
    return null;
  }

  const body = error.body as Record<string, unknown>;

  if (
    body.code !== 'FARE_CHANGED' ||
    typeof body.currentFare !== 'object' ||
    body.currentFare === null
  ) {
    return null;
  }

  const fare =
    body.currentFare as Record<string, unknown>;

  const numericFields = [
    'distanceKm',
    'baseFare',
    'ratePerKm',
    'distanceCharge',
    'totalFare'
  ];

  if (
    numericFields.some(
      key =>
        typeof fare[key] !== 'number' ||
        !Number.isFinite(fare[key]) ||
        (fare[key] as number) < 0
    ) ||
    typeof fare.currency !== 'string'
  ) {
    return null;
  }

  return body.currentFare as FareResponse;
}

export function bookingErrorMessage(
  error: unknown
): string {

  if (error instanceof ApiError) {

    if (error.status === 401) {
      return 'Your session has expired. Please sign in again.';
    }

    if (error.status === 403) {
      return 'You do not have permission for this action.';
    }

    if (error.status === 404) {
      return 'The requested booking or resource was not found.';
    }

    if (error.status === 409) {
      return 'The booking state has changed. Refresh and try again.';
    }

    if (error.status === 400) {
      return 'Please check the information you entered.';
    }
  }

  return 'Unable to complete the request. Check your connection.';
}
