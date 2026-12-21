
import { useRef, useState } from 'react';

import { useLanguage } from '../../shared/i18n/useLanguage';

import LocationPicker from '../../shared/location/LocationPicker';

import BookingConfirmation from '../booking/BookingConfirmation';

import PatientBookingWorkspace from '../booking/PatientBookingWorkspace';

import { fareApi } from './api';

import type {
  Coordinates,
  FareLocation,
  FareResponse
} from './types';

import '../profile/ambulance.css';
import './fare.css';
import '../booking/booking.css';

export default function FareEstimator({
  offline = false
}: {
  offline?: boolean;
}) {

  const { t, language } = useLanguage();

  const [pickup, setPickup] =
    useState<FareLocation | null>(null);

  const [destination, setDestination] =
    useState<FareLocation | null>(null);

  const [fare, setFare] =
    useState<FareResponse | null>(null);

  const [calculating, setCalculating] =
    useState(false);

  const [bookingBusy, setBookingBusy] =
    useState(false);

  const [error, setError] = useState(false);

  const [selectedBookingId, setSelectedBookingId] =
    useState<string | null>(null);

  const [bookingNotice, setBookingNotice] =
    useState(false);

  const calculatingRef = useRef(false);

  const locale =
    language === 'bn' ? 'bn-BD' : 'en-BD';

  const blocked =
    offline || calculating || bookingBusy;

  function money(amount: number) {
    return new Intl.NumberFormat(locale, {
      style: 'currency',
      currency: fare?.currency ?? 'BDT'
    }).format(amount);
  }

  function toFareLocation(
    coordinates: Coordinates | null,
    label?: string
  ): FareLocation | null {

    if (!coordinates) return null;

    const latitude = Number(
      coordinates.latitude.toFixed(7)
    );

    const longitude = Number(
      coordinates.longitude.toFixed(7)
    );

    return {
      latitude,
      longitude,

      label: label?.trim().slice(0, 500) ||
        `${latitude}, ${longitude}`
    };
  }

  function changePickup(
    coordinates: Coordinates | null,
    label?: string
  ) {

    setPickup(toFareLocation(coordinates, label));

    setFare(null);
    setError(false);
    setBookingNotice(false);
  }

  function changeDestination(
    coordinates: Coordinates | null,
    label?: string
  ) {

    setDestination(
      toFareLocation(coordinates, label)
    );

    setFare(null);
    setError(false);
    setBookingNotice(false);
  }

  async function calculateFare() {

    if (
      !pickup ||
      !destination ||
      blocked ||
      calculatingRef.current
    ) {
      return;
    }

    calculatingRef.current = true;
    setCalculating(true);

    setFare(null);
    setError(false);
    setBookingNotice(false);

    try {

      const result = await fareApi.estimateFare({

        pickup: {
          latitude: pickup.latitude,
          longitude: pickup.longitude
        },

        destination: {
          latitude: destination.latitude,
          longitude: destination.longitude
        }
      });

      setFare(result);

    } catch {

      setError(true);

    } finally {

      calculatingRef.current = false;
      setCalculating(false);
    }
  }

  function bookingCreated(id: string) {

    setSelectedBookingId(id);

    setBookingNotice(true);

    setFare(null);
    setPickup(null);
    setDestination(null);
  }

  return (
    <div className="bk-patient-layout">

      <section className="am-panel fare-panel">

        <h3>{t(
          'Estimate and book an ambulance',
          'ভাড়া নির্ধারণ ও অ্যাম্বুলেন্স বুকিং'
        )}</h3>

        <p className="am-muted">
          {t(
            'Know your estimated fare before booking.',
            'বুকিং করার আগে সম্ভাব্য ভাড়া জেনে নিন।'
          )}
        </p>

        <p className="am-muted">
          {t(
            'If you need immediate emergency assistance, do not rely solely on the booking search.',
            'তাৎক্ষণিক জরুরি সহায়তার প্রয়োজন হলে শুধু বুকিং অনুসন্ধানের ওপর নির্ভর করবেন না।'
          )}
        </p>

        {offline && (
          <p className="auth-alert" role="status">
            {t(
              'An internet connection is required.',
              'ইন্টারনেট সংযোগ প্রয়োজন।'
            )}
          </p>
        )}

        <div className="bk-location-grid">

          <LocationPicker
            title={t(
              'Pickup location',
              'যাত্রার শুরুর স্থান'
            )}
            value={pickup}
            selectedLabel={pickup?.label ?? ''}
            onChange={changePickup}
            disabled={blocked}
            bn={language === 'bn'}
          />

          <LocationPicker
            title={t(
              'Destination',
              'গন্তব্য'
            )}
            value={destination}
            selectedLabel={destination?.label ?? ''}
            onChange={changeDestination}
            disabled={blocked}
            bn={language === 'bn'}
          />

        </div>

        <button
          type="button"
          className="am-primary fare-calculate"
          disabled={
            !pickup ||
            !destination ||
            blocked
          }
          onClick={() => void calculateFare()}
        >
          {calculating
            ? t(
              'Calculating...',
              'হিসাব করা হচ্ছে...'
            )
            : t(
              'Calculate fare',
              'ভাড়া হিসাব করুন'
            )}
        </button>

        {error && (
          <p className="auth-alert" role="alert">
            {t(
              'Unable to calculate fare. Please try again.',
              'ভাড়া হিসাব করা যায়নি। আবার চেষ্টা করুন।'
            )}
          </p>
        )}

        {bookingNotice && (
          <p className="auth-success" role="status">
            {t(
              'Booking submitted. Follow the search progress in My bookings.',
              'বুকিং পাঠানো হয়েছে। আমার বুকিং বিভাগে অগ্রগতি দেখুন।'
            )}
          </p>
        )}

        {fare && pickup && destination && (
          <>
            <div
              className="fare-breakdown"
              aria-live="polite"
            >

              <h4>{t(
                'Fare breakdown',
                'ভাড়ার বিস্তারিত'
              )}</h4>

              <dl>
                <div>
                  <dt>{t(
                    'Road distance',
                    'সড়কপথের দূরত্ব'
                  )}</dt>

                  <dd>
                    {fare.distanceKm.toLocaleString(locale)}
                    {' '}
                    {t('km', 'কিমি')}
                  </dd>
                </div>

                <div>
                  <dt>{t(
                    'Base fare',
                    'প্রাথমিক ভাড়া'
                  )}</dt>

                  <dd>{money(fare.baseFare)}</dd>
                </div>

                <div>
                  <dt>{t(
                    'Rate per km',
                    'প্রতি কিমি ভাড়া'
                  )}</dt>

                  <dd>{money(fare.ratePerKm)}</dd>
                </div>

                <div>
                  <dt>{t(
                    'Distance charge',
                    'দূরত্বের ভাড়া'
                  )}</dt>

                  <dd>{money(fare.distanceCharge)}</dd>
                </div>

                <div className="fare-total">
                  <dt>{t(
                    'Estimated total',
                    'মোট সম্ভাব্য ভাড়া'
                  )}</dt>

                  <dd>{money(fare.totalFare)}</dd>
                </div>
              </dl>

              <p className="am-muted">
                {t(
                  'This is an estimate until you confirm the booking.',
                  'বুকিং নিশ্চিত করার আগ পর্যন্ত এটি সম্ভাব্য ভাড়া।'
                )}
              </p>

            </div>

            <BookingConfirmation
              pickup={pickup}
              destination={destination}
              fare={fare}
              offline={offline}
              onFareChanged={setFare}
              onBooked={bookingCreated}
              onBusyChange={setBookingBusy}
            />
          </>
        )}

        <p className="fare-attribution">
          © <a href="https://openrouteservice.org/">
            openrouteservice.org
          </a>

          {' by HeiGIT | Map data © '}

          <a href="https://www.openstreetmap.org/copyright">
            OpenStreetMap contributors
          </a>
        </p>

      </section>

      <PatientBookingWorkspace
        offline={offline}
        selectedId={selectedBookingId}
        onSelect={setSelectedBookingId}
      />

    </div>
  );
}
