
import { useRef, useState } from 'react';

import { useLanguage } from '../../shared/i18n/useLanguage';

import BookingProgress from './BookingProgress';

import {
  bookingApi,
  bookingErrorMessage
} from './api';

import {
  canCancelBooking,
  isTerminalBooking
} from './types';

import { useBookingPolling } from './useBookingPolling';

import TrackingPanel from '../tracking/TrackingPanel';

import './booking.css';

interface Props {
  offline?: boolean;
  selectedId: string | null;
  onSelect: (id: string) => void;
}

export default function PatientBookingWorkspace({
  offline = false,
  selectedId,
  onSelect
}: Props) {

  const { t } = useLanguage();

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const pending = useRef(false);

  const {
    data,
    error: pollingError,
    lastUpdated,
    loading,
    stale,
    refresh
  } = useBookingPolling(
    bookingApi.getMyBookings,
    !offline
  );

  const bookings = data ?? [];

  const activeBookings = bookings.filter(
    booking => !isTerminalBooking(booking.status)
  );

  const selected = selectedId
    ? bookings.find(booking => booking.id === selectedId)
    : activeBookings[0] ?? bookings[0];

  async function cancelBooking(id: string) {

    if (pending.current || offline || stale) return;

    if (!window.confirm(t(
      'Are you sure you want to cancel this booking?',
      'আপনি কি নিশ্চিত যে বুকিংটি বাতিল করতে চান?'
    ))) {
      return;
    }

    pending.current = true;
    setBusy(true);
    setError('');

    try {

      await bookingApi.cancelBooking(
        id,
        'Cancelled by requester'
      );

    } catch (cause) {

      setError(bookingErrorMessage(cause));

    } finally {

      pending.current = false;
      setBusy(false);
      refresh();
    }
  }

  return (
    <section
      className="am-panel bk-patient-workspace"
      aria-busy={busy}
    >

      <div className="am-heading">

        <div>
          <h3>{t('My bookings', 'আমার বুকিং')}</h3>

          <p className="am-muted">
            {t(
              'Follow your current ambulance booking.',
              'আপনার বর্তমান অ্যাম্বুলেন্স বুকিং অনুসরণ করুন।'
            )}
          </p>
        </div>

        <button
          type="button"
          className="am-secondary"
          disabled={offline}
          onClick={refresh}
        >
          {t('Refresh', 'আপডেট করুন')}
        </button>

      </div>

      {loading && (
        <p role="status">{t(
          'Loading bookings...',
          'বুকিং লোড হচ্ছে...'
        )}</p>
      )}

      {offline && (
        <p className="auth-alert" role="status">
          {t(
            'You are offline. Booking updates will resume when connected.',
            'আপনি অফলাইনে আছেন। সংযোগ ফিরলে বুকিং আপডেট হবে।'
          )}
        </p>
      )}

      {pollingError !== null && (
        <p className="auth-alert" role="status">
          {t(
            'Unable to retrieve live booking updates. Reconnecting...',
            'লাইভ বুকিং আপডেট পাওয়া যাচ্ছে না। পুনরায় সংযোগের চেষ্টা চলছে...'
          )}
        </p>
      )}

      {error && (
        <p className="auth-alert" role="alert">
          {error}
        </p>
      )}

      {!loading && data !== null &&
        bookings.length === 0 && !selectedId && (
          <p className="am-muted">
            {t(
              'You have no ambulance bookings yet.',
              'আপনার কোনো অ্যাম্বুলেন্স বুকিং নেই।'
            )}
          </p>
      )}

      {bookings.length > 0 && (
        <div className="bk-booking-picker">
          <label>
            {t('Select a booking', 'বুকিং নির্বাচন করুন')}

            <select
              value={selected?.id ?? ''}
              onChange={event => {
                setError('');
                onSelect(event.target.value);
              }}
            >
              {!selected && (
                <option value="" disabled>
                  {t(
                    'Waiting for booking...',
                    'বুকিংয়ের জন্য অপেক্ষা চলছে...'
                  )}
                </option>
              )}

              {bookings.map(booking => (
                <option
                  key={booking.id}
                  value={booking.id}
                >
                  {booking.destination.address}
                  {' — '}
                  {booking.status}
                  {' — '}
                  {new Date(
                    booking.createdAt
                  ).toLocaleString()}
                </option>
              ))}
            </select>
          </label>
        </div>
      )}

      <a href="#/auth/trip-history">
        {t('Trip History & Reviews', 'ট্রিপের ইতিহাস ও রিভিউ')}
      </a>

      {selectedId && !selected && (
        <p role="status">
          {t(
            'Waiting to retrieve your selected booking.',
            'নির্বাচিত বুকিংয়ের তথ্য পাওয়ার জন্য অপেক্ষা চলছে।'
          )}
        </p>
      )}

      {selected && (
        <>
          <BookingProgress
            booking={selected}
            stale={stale}
            lastUpdated={lastUpdated}
          />

          {!offline && !stale &&
            ['ASSIGNED', 'ARRIVED', 'IN_PROGRESS'].includes(selected.status) && (
              <TrackingPanel key={selected.id} bookingId={selected.id} />
            )}

          {canCancelBooking(selected.status) && (
            <button
              type="button"
              className="am-danger"
              disabled={busy || offline || stale}
              onClick={() =>
                void cancelBooking(selected.id)
              }
            >
              {busy
                ? t('Cancelling...', 'বাতিল হচ্ছে...')
                : t('Cancel booking', 'বুকিং বাতিল করুন')}
            </button>
          )}
        </>
      )}

    </section>
  );
}
