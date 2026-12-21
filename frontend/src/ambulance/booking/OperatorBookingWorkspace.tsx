
import { useRef, useState } from 'react';

import { useLanguage } from '../../shared/i18n/useLanguage';
import { ambulanceApi } from '../profile/api';

import AmbulanceLocationSharing from './AmbulanceLocationSharing';
import BookingOfferCard from './BookingOfferCard';
import BookingProgress from './BookingProgress';

import {
  bookingApi,
  bookingErrorMessage
} from './api';

import type {
  BookingOffer,
  BookingResponse
} from './types';

import { canCancelBooking } from './types';
import { useBookingPolling } from './useBookingPolling';

import '../profile/ambulance.css';
import './booking.css';
import './operator-booking.css';

async function loadDispatch() {

  const [offers, trips] = await Promise.all([
    bookingApi.getMyOffers(),
    bookingApi.getMyTrips()
  ]);

  return { offers, trips };
}

export default function OperatorBookingWorkspace({
  offline = false
}: {
  offline?: boolean;
}) {

  const { t } = useLanguage();

  const [selectedId, setSelectedId] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const [actionFinishedAt, setActionFinishedAt] =
    useState<number | null>(null);

  const pending = useRef(false);

  const fleet = useBookingPolling(
    ambulanceApi.getMyAmbulances,
    !offline,
    10000
  );

  const dispatch = useBookingPolling(
    loadDispatch,
    !offline,
    2000
  );

  const profiles = fleet.data ?? [];

  const selected =
    profiles.find(item => item.id === selectedId)
    ?? profiles[0];

  const offers = dispatch.data?.offers ?? [];
  const trips = dispatch.data?.trips ?? [];

  const awaitingUpdate =
    actionFinishedAt !== null &&
    (
      dispatch.lastUpdated === null ||
      dispatch.lastUpdated <= actionFinishedAt
    );

  const blocked =
    busy ||
    offline ||
    dispatch.stale ||
    awaitingUpdate;

  function vehicleName(id: string) {

    const vehicle = profiles.find(
      item => item.id === id
    );

    return vehicle
      ? `${vehicle.vehicleName} · ${vehicle.registrationNumber}`
      : `Vehicle ${id.slice(0, 8)}`;
  }

  async function perform(
    task: () => Promise<void>,
    message: string
  ) {

    if (pending.current || blocked) return;

    pending.current = true;

    setBusy(true);
    setError('');
    setNotice('');

    try {

      await task();

      setNotice(message);

    } catch (cause) {

      setError(bookingErrorMessage(cause));

    } finally {

      setActionFinishedAt(Date.now());

      pending.current = false;
      setBusy(false);

      dispatch.refresh();
      fleet.refresh();
    }
  }

  function acceptOffer(offer: BookingOffer) {

    void perform(
      () => bookingApi.acceptOffer(
        offer.bookingId,
        offer.offerId
      ),
      t(
        'Booking accepted successfully.',
        'বুকিং সফলভাবে গ্রহণ করা হয়েছে।'
      )
    );
  }

  function declineOffer(offer: BookingOffer) {

    void perform(
      () => bookingApi.declineOffer(
        offer.bookingId,
        offer.offerId
      ),
      t(
        'Booking offer declined.',
        'বুকিং অনুরোধ প্রত্যাখ্যান করা হয়েছে।'
      )
    );
  }

  function advanceTrip(trip: BookingResponse) {

    switch (trip.status) {

      case 'ASSIGNED':

        void perform(
          () => bookingApi.markArrived(trip.id),
          t(
            'Arrival confirmed.',
            'পৌঁছানো নিশ্চিত করা হয়েছে।'
          )
        );

        break;

      case 'ARRIVED':

        void perform(
          () => bookingApi.startTrip(trip.id),
          t(
            'Trip started.',
            'যাত্রা শুরু হয়েছে।'
          )
        );

        break;

      case 'IN_PROGRESS':

        if (!window.confirm(t(
          'Confirm that the trip has been completed?',
          'যাত্রা সম্পন্ন হয়েছে কি?'
        ))) {
          return;
        }

        void perform(
          () => bookingApi.completeTrip(trip.id),
          t(
            'Trip completed successfully.',
            'যাত্রা সফলভাবে সম্পন্ন হয়েছে।'
          )
        );

        break;
    }
  }

  function cancelTrip(trip: BookingResponse) {

    if (!window.confirm(t(
      'Are you sure you want to cancel this trip?',
      'আপনি কি নিশ্চিত যে যাত্রাটি বাতিল করতে চান?'
    ))) {
      return;
    }

    void perform(
      () => bookingApi.cancelBooking(
        trip.id,
        'Cancelled by assigned operator'
      ),
      t(
        'Trip cancelled.',
        'যাত্রা বাতিল হয়েছে।'
      )
    );
  }

  function nextAction(trip: BookingResponse) {

    switch (trip.status) {

      case 'ASSIGNED':
        return t(
          'Mark arrived',
          'পৌঁছানো নিশ্চিত করুন'
        );

      case 'ARRIVED':
        return t(
          'Start trip',
          'যাত্রা শুরু করুন'
        );

      case 'IN_PROGRESS':
        return t(
          'Complete trip',
          'যাত্রা সম্পন্ন করুন'
        );

      default:
        return '';
    }
  }

  return (
    <div
      className="am-workspace bk-operator-workspace"
      aria-busy={busy}
    >

      <div className="am-heading">

        <div>
          <h3>{t(
            'Booking and dispatch',
            'বুকিং ও যাত্রা পরিচালনা'
          )}</h3>

          <p className="am-muted">
            {t(
              'Receive nearby requests and manage assigned trips.',
              'নিকটবর্তী অনুরোধ গ্রহণ করুন ও যাত্রা পরিচালনা করুন।'
            )}
          </p>
        </div>

        <button
          type="button"
          className="am-secondary"
          disabled={offline || busy}
          onClick={() => {
            dispatch.refresh();
            fleet.refresh();
          }}
        >
          {t('Refresh', 'আপডেট করুন')}
        </button>

      </div>

      {offline && (
        <p className="auth-alert" role="status">
          {t(
            'You are offline. Dispatch updates are paused.',
            'আপনি অফলাইনে আছেন। আপডেট বন্ধ রয়েছে।'
          )}
        </p>
      )}

      {dispatch.error !== null && (
        <p className="auth-alert" role="status">
          {t(
            'Live updates unavailable. Reconnecting...',
            'লাইভ তথ্য পাওয়া যাচ্ছে না। সংযোগের চেষ্টা চলছে...'
          )}
        </p>
      )}

      {fleet.error !== null && (
        <p className="auth-alert" role="status">
          {t(
            'Unable to refresh your fleet information.',
            'আপনার গাড়ির তথ্য আপডেট করা যাচ্ছে না।'
          )}
        </p>
      )}

      {awaitingUpdate && !offline && (
        <p role="status" className="am-muted">
          {t(
            'Retrieving updated booking state...',
            'বুকিংয়ের নতুন তথ্য পাওয়া হচ্ছে...'
          )}
        </p>
      )}

      {error && (
        <p className="auth-alert" role="alert">
          {error}
        </p>
      )}

      {notice && (
        <p className="auth-success" role="status">
          {notice}
        </p>
      )}

      <div className="bk-operator-summary">

        <div>
          <span>{t(
            'Registered vehicles',
            'নিবন্ধিত গাড়ি'
          )}</span>

          <strong>
            {fleet.data === null ? '—' : profiles.length}
          </strong>
        </div>

        <div>
          <span>{t(
            'Incoming offers',
            'নতুন অনুরোধ'
          )}</span>

          <strong>
            {dispatch.data === null ? '—' : offers.length}
          </strong>
        </div>

        <div>
          <span>{t(
            'Active trips',
            'চলমান যাত্রা'
          )}</span>

          <strong>
            {dispatch.data === null ? '—' : trips.length}
          </strong>
        </div>

      </div>

      {fleet.loading && (
        <p role="status">{t(
          'Loading your fleet...',
          'গাড়ির তথ্য লোড হচ্ছে...'
        )}</p>
      )}

      {fleet.data !== null && profiles.length === 0 && (
        <section className="am-panel">
          <p>{t(
            'Register an ambulance in Fleet management first.',
            'প্রথমে একটি অ্যাম্বুলেন্স নিবন্ধন করুন।'
          )}</p>
        </section>
      )}

      {selected && (
        <>
          <section className="am-panel bk-vehicle-picker">
            <label>
              {t(
                'Select ambulance',
                'অ্যাম্বুলেন্স নির্বাচন করুন'
              )}

              <select
                value={selected.id}
                disabled={busy || offline || fleet.stale}
                onChange={event =>
                  setSelectedId(event.target.value)
                }
              >
                {profiles.map(profile => (
                  <option
                    key={profile.id}
                    value={profile.id}
                  >
                    {profile.vehicleName}
                    {' — '}
                    {profile.registrationNumber}
                  </option>
                ))}
              </select>
            </label>
          </section>

          <AmbulanceLocationSharing
            key={selected.id}
            ambulance={selected}
            offline={offline || fleet.stale}
          />
        </>
      )}

      <section className="am-panel">

        <div className="am-heading">
          <h3>{t(
            'Active trips',
            'চলমান যাত্রা'
          )}</h3>
        </div>

        {dispatch.loading && (
          <p role="status">{t(
            'Loading trips...',
            'যাত্রার তথ্য লোড হচ্ছে...'
          )}</p>
        )}

        {dispatch.data !== null && trips.length === 0 && (
          <p className="am-muted">
            {t(
              'No active trips.',
              'কোনো চলমান যাত্রা নেই।'
            )}
          </p>
        )}

        <div className="bk-active-trips">

          {trips.map(trip => (
            <article
              className="bk-active-trip"
              key={trip.id}
            >

              <BookingProgress
                booking={trip}
                stale={dispatch.stale || awaitingUpdate}
                lastUpdated={dispatch.lastUpdated}
              />

              <p className="am-muted">
                {t(
                  'Select the assigned ambulance above and start GPS updates. Keep this tab visible. Anyone with the requester’s tracking link can view the reported location.',
                  'উপরে নির্ধারিত অ্যাম্বুলেন্সটি বেছে নিয়ে জিপিএস আপডেট চালু করুন। এই ট্যাবটি খোলা ও দৃশ্যমান রাখুন। যাঁর কাছে যাত্রীর ট্র্যাকিং লিংক আছে, তিনি অবস্থান দেখতে পাবেন।'
                )}
              </p>

              <div className="am-actions">

                {nextAction(trip) && (
                  <button
                    type="button"
                    className="am-primary"
                    disabled={blocked}
                    onClick={() => advanceTrip(trip)}
                  >
                    {nextAction(trip)}
                  </button>
                )}

                {canCancelBooking(trip.status) && (
                  <button
                    type="button"
                    className="am-danger"
                    disabled={blocked}
                    onClick={() => cancelTrip(trip)}
                  >
                    {t('Cancel trip', 'যাত্রা বাতিল করুন')}
                  </button>
                )}

              </div>
            </article>
          ))}

        </div>

      </section>

      <section className="am-panel">

        <div className="am-heading">
          <h3>{t(
            'Incoming booking offers',
            'নতুন বুকিং অনুরোধ'
          )}</h3>
        </div>

        {dispatch.loading && (
          <p role="status">{t(
            'Loading offers...',
            'অনুরোধ লোড হচ্ছে...'
          )}</p>
        )}

        {dispatch.data !== null && offers.length === 0 && (
          <p className="am-muted">
            {t(
              'No eligible booking offers right now. New offers will appear automatically.',
              'এখন কোনো উপযুক্ত বুকিং অনুরোধ নেই। নতুন অনুরোধ স্বয়ংক্রিয়ভাবে দেখা যাবে।'
            )}
          </p>
        )}

        <div className="bk-offer-grid">

          {offers.map(offer => (
            <BookingOfferCard
              key={offer.offerId}
              offer={offer}
              vehicleName={vehicleName(offer.ambulanceId)}
              disabled={blocked || trips.length > 0}
              onAccept={() => acceptOffer(offer)}
              onDecline={() => declineOffer(offer)}
            />
          ))}

        </div>

      </section>

    </div>
  );
}
