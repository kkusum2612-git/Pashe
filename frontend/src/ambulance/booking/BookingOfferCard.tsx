
import { useEffect, useState } from 'react';

import { useLanguage } from '../../shared/i18n/useLanguage';
import type { BookingOffer } from './types';

interface Props {
  offer: BookingOffer;
  vehicleName: string;
  disabled?: boolean;
  onAccept: () => void;
  onDecline: () => void;
}

export default function BookingOfferCard({
  offer,
  vehicleName,
  disabled = false,
  onAccept,
  onDecline
}: Props) {

  const { t, language } = useLanguage();

  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {

    const timer = window.setInterval(
      () => setNow(Date.now()),
      1000
    );

    return () => window.clearInterval(timer);

  }, []);

  const remaining = Math.max(
    0,
    Math.ceil(
      (new Date(offer.expiresAt).getTime() - now) / 1000
    )
  );

  const expired = remaining === 0;

  const locale =
    language === 'bn' ? 'bn-BD' : 'en-BD';

  const money = new Intl.NumberFormat(locale, {
    style: 'currency',
    currency: offer.fare.currency
  }).format(offer.fare.totalFare);

  return (
    <article className="am-panel bk-offer-card">

      <div className="am-heading">
        <div>
          <h4>{t(
            'Incoming booking',
            'নতুন বুকিং অনুরোধ'
          )}</h4>

          <p className="am-muted">{vehicleName}</p>
        </div>

        <span className={
          `am-status ${expired
            ? 'am-rejected'
            : 'am-pending'}`
        }>
          {expired
            ? t('Expired', 'মেয়াদ শেষ')
            : `${remaining.toLocaleString(locale)} ${t(
              'seconds left',
              'সেকেন্ড বাকি'
            )}`}
        </span>
      </div>

      <div className="bk-route">
        <div>
          <small>{t('Pickup', 'যাত্রার শুরু')}</small>
          <strong>{offer.pickup.address}</strong>
        </div>

        <div>
          <small>{t('Destination', 'গন্তব্য')}</small>
          <strong>{offer.destination.address}</strong>
        </div>
      </div>

      <p className="am-muted">
        {t('Pickup distance:', 'যাত্রাস্থলের দূরত্ব:')}{' '}
        {offer.distanceFromPickupKm.toLocaleString(locale)}
        {' '}
        {t('km (at offer creation)', 'কিমি (অনুরোধের সময়)')}
      </p>

      <div className="bk-offer-equipment">

        <strong>{t(
          'Required equipment',
          'প্রয়োজনীয় সরঞ্জাম'
        )}</strong>

        {offer.requiredEquipment.length === 0 ? (
          <p className="am-muted">
            {t(
              'No specific equipment requested.',
              'নির্দিষ্ট সরঞ্জামের অনুরোধ নেই।'
            )}
          </p>
        ) : (
          <ul>
            {offer.requiredEquipment.map(item => (
              <li key={item.equipmentName}>
                {item.equipmentName} × {item.quantity}
              </li>
            ))}
          </ul>
        )}

      </div>

      <div className="bk-fare-summary">
        <span>{t('Trip fare', 'যাত্রার ভাড়া')}</span>
        <strong>{money}</strong>
      </div>

      <div className="bk-offer-actions">

        <button
          type="button"
          className="am-primary"
          disabled={disabled || expired}
          onClick={onAccept}
        >
          {t('Accept booking', 'বুকিং গ্রহণ করুন')}
        </button>

        <button
          type="button"
          className="am-secondary"
          disabled={disabled || expired}
          onClick={onDecline}
        >
          {t('Decline', 'প্রত্যাখ্যান করুন')}
        </button>

      </div>

    </article>
  );
}
