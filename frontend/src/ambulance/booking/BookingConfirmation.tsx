
import { useId, useRef, useState } from 'react';

import { ApiError } from '../../auth/api';
import { useLanguage } from '../../shared/i18n/useLanguage';

import { ambulanceApi } from '../profile/api';

import type {
  FareLocation,
  FareResponse
} from '../fare/types';

import type { BookingEquipment } from './types';

import {
  bookingApi,
  bookingErrorMessage,
  getChangedFare
} from './api';

import { useBookingPolling } from './useBookingPolling';

interface EquipmentRow extends BookingEquipment {
  id: number;
}

interface Props {
  pickup: FareLocation;
  destination: FareLocation;
  fare: FareResponse;
  offline?: boolean;
  onFareChanged: (fare: FareResponse) => void;
  onBooked: (id: string) => void;
  onBusyChange: (busy: boolean) => void;
}

export default function BookingConfirmation({
  pickup,
  destination,
  fare,
  offline = false,
  onFareChanged,
  onBooked,
  onBusyChange
}: Props) {

  const { t, language } = useLanguage();

  const [equipment, setEquipment] =
    useState<EquipmentRow[]>([]);

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [uncertain, setUncertain] = useState(false);

  const pending = useRef(false);
  const nextId = useRef(1);
  const listId = useId();

  const directory = useBookingPolling(
    ambulanceApi.getVerifiedAmbulances,
    !offline,
    30000
  );

  const equipmentNames = Array.from(
    new Set(
      (directory.data ?? []).flatMap(profile =>
        profile.equipment.map(item =>
          item.equipmentName
        )
      )
    )
  ).sort();

  const money = new Intl.NumberFormat(
    language === 'bn' ? 'bn-BD' : 'en-BD',
    {
      style: 'currency',
      currency: fare.currency
    }
  ).format(fare.totalFare);

  function addEquipment() {

    if (equipment.length >= 30) return;

    const id = nextId.current++;

    setEquipment(current => [
      ...current,
      {
        id,
        equipmentName: '',
        quantity: 1
      }
    ]);
  }

  function updateEquipment(
    id: number,
    changes: Partial<BookingEquipment>
  ) {

    setEquipment(current =>
      current.map(item =>
        item.id === id
          ? { ...item, ...changes }
          : item
      )
    );
  }

  async function confirmBooking() {

    if (pending.current || offline || uncertain) return;

    setError('');
    setNotice('');

    const requiredEquipment = equipment.map(item => ({
      equipmentName: item.equipmentName.trim(),
      quantity: item.quantity
    }));

    const names = new Set<string>();

    for (const item of requiredEquipment) {

      const name = item.equipmentName.toLowerCase();

      if (
        !name ||
        item.equipmentName.length > 100 ||
        !Number.isInteger(item.quantity) ||
        item.quantity < 1 ||
        item.quantity > 2147483647 ||
        names.has(name)
      ) {

        setError(t(
          'Enter unique equipment names and valid quantities.',
          'সঠিক সরঞ্জামের নাম ও পরিমাণ লিখুন।'
        ));

        return;
      }

      names.add(name);
    }

    pending.current = true;
    setBusy(true);
    onBusyChange(true);

    try {

      const created = await bookingApi.createBooking({

        pickup: {
          address: pickup.label,
          coordinates: {
            latitude: pickup.latitude,
            longitude: pickup.longitude
          }
        },

        destination: {
          address: destination.label,
          coordinates: {
            latitude: destination.latitude,
            longitude: destination.longitude
          }
        },

        requiredEquipment,

        expectedTotalFare: fare.totalFare
      });

      onBooked(created.id);

    } catch (cause) {

      const updatedFare = getChangedFare(cause);

      if (updatedFare) {

        onFareChanged(updatedFare);

        setNotice(t(
          'The fare has changed. Review the new fare and confirm again.',
          'ভাড়া পরিবর্তিত হয়েছে। নতুন ভাড়া দেখে আবার নিশ্চিত করুন।'
        ));

      } else if (
        !(cause instanceof ApiError) ||
        cause.status >= 500
      ) {

        // The server may have created the booking
        // even if the response did not reach us.

        setUncertain(true);

        setError(t(
          'Booking outcome is uncertain. Check your bookings below before trying again.',
          'বুকিংয়ের ফলাফল নিশ্চিত নয়। আবার চেষ্টা করার আগে আপনার বুকিং তালিকা দেখুন।'
        ));

      } else {

        setError(bookingErrorMessage(cause));
      }

    } finally {

      pending.current = false;
      setBusy(false);
      onBusyChange(false);
    }
  }

  return (
    <section
      className="bk-confirmation"
      aria-busy={busy}
    >

      <div className="am-heading">
        <div>
          <h3>{t(
            'Confirm your booking',
            'বুকিং নিশ্চিত করুন'
          )}</h3>

          <p className="am-muted">
            {t(
              'Choose the equipment you need for this trip.',
              'যাত্রার জন্য প্রয়োজনীয় সরঞ্জাম নির্বাচন করুন।'
            )}
          </p>
        </div>
      </div>

      <datalist id={listId}>
        {equipmentNames.map(name => (
          <option key={name} value={name} />
        ))}
      </datalist>

      {equipment.length === 0 && (
        <p className="am-muted">
          {t(
            'No specific equipment requested.',
            'কোনো নির্দিষ্ট সরঞ্জামের অনুরোধ করা হয়নি।'
          )}
        </p>
      )}

      {equipment.map(item => (
        <div className="bk-equipment-row" key={item.id}>

          <label>
            {t('Equipment', 'সরঞ্জাম')}

            <input
              list={listId}
              value={item.equipmentName}
              maxLength={100}
              placeholder={t(
                'e.g. Oxygen Cylinder',
                'যেমন: Oxygen Cylinder'
              )}
              disabled={busy || offline || uncertain}
              onChange={event => updateEquipment(
                item.id,
                { equipmentName: event.target.value }
              )}
            />
          </label>

          <label>
            {t('Quantity', 'পরিমাণ')}

            <input
              type="number"
              min={1}
              max={2147483647}
              step={1}
              value={item.quantity || ''}
              disabled={busy || offline || uncertain}
              onChange={event => updateEquipment(
                item.id,
                {
                  quantity: Number(event.target.value)
                }
              )}
            />
          </label>

          <button
            type="button"
            className="am-danger"
            disabled={busy || offline || uncertain}
            onClick={() => setEquipment(current =>
              current.filter(row => row.id !== item.id)
            )}
          >
            {t('Remove', 'সরান')}
          </button>
        </div>
      ))}

      <button
        type="button"
        className="am-secondary"
        disabled={
          busy ||
          offline ||
          uncertain ||
          equipment.length >= 30
        }
        onClick={addEquipment}
      >
        {t('+ Add equipment', '+ সরঞ্জাম যোগ করুন')}
      </button>

      <p className="am-muted">
        {t(
          'Use registered equipment names where possible. Every requested item must be available for an ambulance to qualify.',
          'সম্ভব হলে নিবন্ধিত সরঞ্জামের নাম ব্যবহার করুন। অনুরোধ করা সব সরঞ্জাম থাকতে হবে।'
        )}
      </p>

      <div className="bk-fare-summary">
        <span>{t('Fare to confirm', 'নিশ্চিত করার ভাড়া')}</span>
        <strong>{money}</strong>
      </div>

      {notice && (
        <p className="auth-success" role="status">
          {notice}
        </p>
      )}

      {error && (
        <p className="auth-alert" role="alert">
          {error}
        </p>
      )}

      <button
        type="button"
        className="am-primary bk-confirm-button"
        disabled={busy || offline || uncertain}
        onClick={() => void confirmBooking()}
      >
        {busy
          ? t('Submitting booking...', 'বুকিং পাঠানো হচ্ছে...')
          : t(
            'Confirm and find ambulance',
            'নিশ্চিত করুন ও অ্যাম্বুলেন্স খুঁজুন'
          )}
      </button>

    </section>
  );
}
