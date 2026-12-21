
import {
  useCallback,
  useEffect,
  useRef,
  useState
} from 'react';

import { ApiError } from '../../auth/api';
import { useLanguage } from '../../shared/i18n/useLanguage';

import LocationPicker from '../../shared/location/LocationPicker';

import type { Coordinates } from '../fare/types';
import type { AmbulanceProfile } from '../profile/types';

import { bookingApi, bookingErrorMessage } from './api';
import { useBookingPolling } from './useBookingPolling';

interface Props {
  ambulance: AmbulanceProfile;
  offline?: boolean;
}

function getCurrentPosition(): Promise<Coordinates> {
  return new Promise((resolve, reject) => {

    if (!navigator.geolocation) {
      reject(new Error('Geolocation unavailable'));
      return;
    }

    navigator.geolocation.getCurrentPosition(
      position => resolve({
        latitude: position.coords.latitude,
        longitude: position.coords.longitude
      }),
      reject,
      {
        enableHighAccuracy: true,
        timeout: 10000,
        maximumAge: 0
      }
    );
  });
}

export default function AmbulanceLocationSharing({
  ambulance,
  offline = false
}: Props) {

  const { t, language } = useLanguage();

  const [point, setPoint] =
    useState<Coordinates | null>(null);

  const [label, setLabel] = useState('');
  const [sharing, setSharing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  const pending = useRef(false);

  const ambulanceId = ambulance.id;

  const approved =
    ambulance.verificationStatus === 'APPROVED';

  const loadLocation = useCallback(async () => {
    try {

      return await bookingApi.getMyLocation(ambulanceId);

    } catch (cause) {

      if (
        cause instanceof ApiError &&
        cause.status === 404
      ) {
        return null;
      }

      throw cause;
    }
  }, [ambulanceId]);

  const location = useBookingPolling(
    loadLocation,
    !offline,
    10000
  );

  const refreshLocation = location.refresh;

  // Foreground GPS updates.
  useEffect(() => {

    if (!sharing || offline || !approved) return;

    let active = true;

    async function publishPosition() {

      if (
        !active ||
        pending.current ||
        document.visibilityState === 'hidden'
      ) {
        return;
      }

      pending.current = true;

      try {

        const coordinates =
          await getCurrentPosition();

        if (!active) return;

        await bookingApi.updateLocation(
          ambulanceId,
          coordinates
        );

        if (!active) return;

        setError('');
        refreshLocation();

      } catch {

        if (active) {
          setError(
            'GPS update failed. Check location permission and connectivity.'
          );
        }

      } finally {

        pending.current = false;
      }
    }

    void publishPosition();

    const timer = window.setInterval(
      () => void publishPosition(),
      30000
    );

    function resume() {
      if (document.visibilityState === 'visible') {
        void publishPosition();
      }
    }

    document.addEventListener(
      'visibilitychange',
      resume
    );

    return () => {

      active = false;
      window.clearInterval(timer);

      document.removeEventListener(
        'visibilitychange',
        resume
      );
    };

  }, [
    sharing,
    offline,
    approved,
    ambulanceId,
    refreshLocation
  ]);

  function changeLocation(
    coordinates: Coordinates | null,
    selectedLabel?: string
  ) {

    setPoint(coordinates);
    setLabel(selectedLabel ?? '');
    setNotice('');
  }

  async function saveLocation() {

    if (
      !point ||
      offline ||
      !approved ||
      sharing ||
      pending.current
    ) {
      return;
    }

    pending.current = true;

    setBusy(true);
    setError('');
    setNotice('');

    try {

      await bookingApi.updateLocation(
        ambulanceId,
        point
      );

      setNotice(t(
        'Ambulance location saved.',
        'অ্যাম্বুলেন্সের অবস্থান সংরক্ষণ করা হয়েছে।'
      ));

      refreshLocation();

    } catch (cause) {

      setError(bookingErrorMessage(cause));

    } finally {

      pending.current = false;
      setBusy(false);
    }
  }

  return (
    <section className="am-panel bk-dispatch-location">

      <div className="am-heading">
        <div>
          <h3>{t(
            'Ambulance location',
            'অ্যাম্বুলেন্সের অবস্থান'
          )}</h3>

          <p className="am-muted">
            {ambulance.vehicleName}
            {' · '}
            {ambulance.registrationNumber}
          </p>
        </div>

        <span className={
          `am-status ${ambulance.available
            ? 'am-approved'
            : 'am-pending'}`
        }>
          {ambulance.available
            ? t('Available', 'উপলব্ধ')
            : t('Unavailable', 'অনুপলব্ধ')}
        </span>
      </div>

      {!approved && (
        <p className="auth-alert" role="status">
          {t(
            'Administrator approval is required.',
            'প্রশাসকের অনুমোদন প্রয়োজন।'
          )}
        </p>
      )}

      {!ambulance.available && (
        <p className="am-muted">
          {t(
            'Set this ambulance available in Fleet management to receive booking offers.',
            'বুকিং অনুরোধ পেতে গাড়িটি উপলব্ধ করুন।'
          )}
        </p>
      )}

      <div className="bk-location-summary">

        <strong>{t(
          'Last reported location',
          'সর্বশেষ জানানো অবস্থান'
        )}</strong>

        {location.data ? (
          <>
            <span>
              {location.data.coordinates.latitude.toFixed(5)}
              {', '}
              {location.data.coordinates.longitude.toFixed(5)}
            </span>

            <small>
              {t('Updated:', 'আপডেট:')}{' '}
              {new Date(
                location.data.updatedAt
              ).toLocaleString(
                language === 'bn' ? 'bn-BD' : 'en-BD'
              )}
            </small>
          </>
        ) : (
          <span className="am-muted">
            {t(
              'No location loaded.',
              'কোনো অবস্থান পাওয়া যায়নি।'
            )}
          </span>
        )}

        {location.stale && (
          <small role="status">
            {t(
              'Live location information is unavailable.',
              'লাইভ অবস্থানের তথ্য পাওয়া যাচ্ছে না।'
            )}
          </small>
        )}

      </div>

      <button
        type="button"
        className={sharing ? 'am-secondary' : 'am-primary'}
        disabled={
          !sharing &&
          (offline || !approved || busy)
        }
        onClick={() => {

          setError('');
          setNotice('');
          setSharing(value => !value);
        }}
      >
        {sharing
          ? t('Stop GPS updates', 'জিপিএস আপডেট বন্ধ করুন')
          : t('Start GPS updates', 'জিপিএস আপডেট শুরু করুন')}
      </button>

      <p className="am-muted" role="status">
        {sharing
          ? offline
            ? t(
              'GPS updates paused while offline.',
              'অফলাইনে জিপিএস আপডেট বন্ধ রয়েছে।'
            )
            : t(
              'GPS updates enabled while this workspace is open and visible.',
              'এই কর্মক্ষেত্র খোলা থাকলে জিপিএস আপডেট চালু থাকবে।'
            )
          : t(
            'Automatic GPS updates are stopped.',
            'স্বয়ংক্রিয় জিপিএস আপডেট বন্ধ রয়েছে।'
          )}
      </p>

      <p className="am-muted">
        {t(
          'Only share the location of the selected ambulance. Stopping GPS updates does not erase its last reported location. Set the ambulance unavailable to stop receiving offers.',
          'শুধু নির্বাচিত অ্যাম্বুলেন্সের অবস্থান জানান। জিপিএস বন্ধ করলে আগের অবস্থান মুছে যাবে না। অনুরোধ বন্ধ করতে গাড়িটি অনুপলব্ধ করুন।'
        )}
      </p>

      <details className="bk-details">
        <summary>{t(
          'Report location manually',
          'নিজে অবস্থান জানান'
        )}</summary>

        <LocationPicker
          title={t(
            'Select ambulance location',
            'অ্যাম্বুলেন্সের অবস্থান নির্বাচন করুন'
          )}
          value={point}
          selectedLabel={label}
          onChange={changeLocation}
          disabled={
            offline ||
            !approved ||
            sharing ||
            busy
          }
          bn={language === 'bn'}
        />

        <button
          type="button"
          className="am-primary"
          disabled={
            !point ||
            offline ||
            !approved ||
            sharing ||
            busy
          }
          onClick={() => void saveLocation()}
        >
          {busy
            ? t('Saving...', 'সংরক্ষণ হচ্ছে...')
            : t('Save location', 'অবস্থান সংরক্ষণ করুন')}
        </button>
      </details>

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

    </section>
  );
}
