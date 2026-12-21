
import { useLanguage } from '../../shared/i18n/useLanguage';

import type {
  BookingResponse,
  BookingStatus
} from './types';

interface Props {
  booking: BookingResponse;
  stale?: boolean;
  lastUpdated?: number | null;
}

export default function BookingProgress({
  booking,
  stale = false,
  lastUpdated = null
}: Props) {

  const { t, language } = useLanguage();

  const locale =
    language === 'bn' ? 'bn-BD' : 'en-BD';

  const labels: Record<BookingStatus, string> = {
    SEARCHING: t('Searching', 'খোঁজা হচ্ছে'),
    ASSIGNED: t('Ambulance assigned', 'অ্যাম্বুলেন্স নির্ধারিত'),
    ARRIVED: t('Ambulance arrived', 'অ্যাম্বুলেন্স পৌঁছেছে'),
    IN_PROGRESS: t('Trip in progress', 'যাত্রা চলছে'),
    COMPLETED: t('Completed', 'সম্পন্ন'),
    CANCELLED: t('Cancelled', 'বাতিল'),
    EXPIRED: t('Search ended', 'অনুসন্ধান শেষ')
  };

  const steps = [
    {
      label: t('Booking requested', 'বুকিং অনুরোধ করা হয়েছে'),
      time: booking.createdAt
    },
    {
      label: t('Ambulance assigned', 'অ্যাম্বুলেন্স নির্ধারিত'),
      time: booking.assignedAt
    },
    {
      label: t('Ambulance arrived', 'অ্যাম্বুলেন্স পৌঁছেছে'),
      time: booking.arrivedAt
    },
    {
      label: t('Trip started', 'যাত্রা শুরু হয়েছে'),
      time: booking.startedAt
    },
    {
      label: t('Trip completed', 'যাত্রা সম্পন্ন হয়েছে'),
      time: booking.completedAt
    }
  ];

  const secondsRemaining =
    booking.nextBroadcastAt && lastUpdated !== null
      ? Math.max(
        0,
        Math.ceil(
          (
            new Date(booking.nextBroadcastAt).getTime() -
            lastUpdated
          ) / 1000
        )
      )
      : null;

  function formatTime(time: string) {
    return new Date(time).toLocaleString(locale);
  }

  const money = new Intl.NumberFormat(locale, {
    style: 'currency',
    currency: booking.fare.currency
  }).format(booking.fare.totalFare);

  return (
    <div className="bk-progress">

      <div className="am-heading">
        <h3>{t('Booking progress', 'বুকিংয়ের অগ্রগতি')}</h3>

        <span
          className={
            `bk-status bk-${booking.status.toLowerCase()}`
          }
        >
          {labels[booking.status]}
        </span>
      </div>

      {stale && (
        <p className="auth-alert" role="status">
          {t(
            'Live updates unavailable. Showing last known information.',
            'লাইভ তথ্য পাওয়া যাচ্ছে না। সর্বশেষ তথ্য দেখানো হচ্ছে।'
          )}
        </p>
      )}

      {lastUpdated !== null && (
        <p className="am-muted">
          {t('Last updated:', 'সর্বশেষ আপডেট:')}{' '}
          {new Date(lastUpdated).toLocaleTimeString(locale)}
        </p>
      )}

      <div className="bk-route">

        <div>
          <small>{t('Pickup', 'যাত্রার শুরু')}</small>
          <strong>{booking.pickup.address}</strong>
        </div>

        <div>
          <small>{t('Destination', 'গন্তব্য')}</small>
          <strong>{booking.destination.address}</strong>
        </div>

      </div>

      <div className="bk-fare-summary">
        <span>{t('Confirmed fare', 'নিশ্চিত ভাড়া')}</span>
        <strong>{money}</strong>
      </div>

      {booking.status === 'SEARCHING' && (
        <div className="bk-searching" role="status">

          <div
            className={
              'bk-radar' + (stale ? ' bk-paused' : '')
            }
            aria-hidden="true"
          >
            <span />
            <span />
            <span />
            <i />
          </div>

          <h4>{t(
            'Finding an eligible ambulance',
            'উপযুক্ত অ্যাম্বুলেন্স খোঁজা হচ্ছে'
          )}</h4>

          <p>
            {t('Search round', 'অনুসন্ধান ধাপ')}{' '}
            {booking.broadcastRound.toLocaleString(locale)}
            {' · '}
            {booking.searchRadiusKm.toLocaleString(locale)}
            {' '}
            {t('km radius', 'কিমি ব্যাসার্ধ')}
          </p>

          {!stale && secondsRemaining !== null && (
            <p className="am-muted">
              {t(
                'Approximate time until next search update:',
                'পরবর্তী অনুসন্ধান আপডেটের আনুমানিক সময়:'
              )}{' '}
              {secondsRemaining.toLocaleString(locale)}
              {' '}
              {t('seconds', 'সেকেন্ড')}
            </p>
          )}

        </div>
      )}

      {booking.assignedAmbulance && (
        <div className="bk-assigned">

          <h4>{t(
            'Assigned ambulance',
            'নির্ধারিত অ্যাম্বুলেন্স'
          )}</h4>

          <strong>
            {booking.assignedAmbulance.vehicleName}
          </strong>

          <p>
            {booking.assignedAmbulance.registrationNumber}
            {' · '}
            {booking.assignedAmbulance.vehicleType}
          </p>

        </div>
      )}

      <ol className="bk-timeline">
        {steps.map(step => (
          <li
            key={step.label}
            className={step.time ? 'bk-step-complete' : ''}
          >
            <span className="bk-step-marker">
              {step.time ? '✓' : '○'}
            </span>

            <div>
              <strong>{step.label}</strong>

              {step.time && (
                <small>{formatTime(step.time)}</small>
              )}
            </div>
          </li>
        ))}
      </ol>

      {booking.status === 'EXPIRED' && (
        <p className="auth-alert" role="status">
          {t(
            'No eligible ambulance accepted this request. You may start a new search. For urgent emergencies, seek alternative emergency assistance immediately.',
            'কোনো উপযুক্ত অ্যাম্বুলেন্স অনুরোধ গ্রহণ করেনি। নতুন অনুসন্ধান করতে পারেন। জরুরি অবস্থায় দ্রুত বিকল্প জরুরি সহায়তা নিন।'
          )}
        </p>
      )}

      {booking.status === 'CANCELLED' && (
        <p className="auth-alert" role="status">
          {t('Booking cancelled.', 'বুকিং বাতিল হয়েছে।')}
          {' '}
          {booking.cancellationReason}
        </p>
      )}

      {booking.requiredEquipment.length > 0 && (
        <details className="bk-details">
          <summary>{t(
            'Required equipment',
            'প্রয়োজনীয় সরঞ্জাম'
          )}</summary>

          <ul>
            {booking.requiredEquipment.map(item => (
              <li key={item.equipmentName}>
                {item.equipmentName} × {item.quantity}
              </li>
            ))}
          </ul>
        </details>
      )}

      <details className="bk-details">
        <summary>{t(
          'Booking activity',
          'বুকিং কার্যক্রম'
        )}</summary>

        <ul className="bk-event-list">
          {booking.events.map(event => (
            <li key={event.id}>
              <strong>{event.description}</strong>
              <small>{formatTime(event.createdAt)}</small>
            </li>
          ))}
        </ul>
      </details>

    </div>
  );
}
