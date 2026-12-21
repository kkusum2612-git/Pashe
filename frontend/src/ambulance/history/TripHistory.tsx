import { useEffect, useState } from 'react';
import { ApiError, request } from '../../auth/api';
import { useLanguage } from '../../shared/i18n/useLanguage';
import { isTerminalBooking, type BookingResponse } from '../booking/types';
import './history.css';

type Props = {
  bookings: BookingResponse[];
  selected?: BookingResponse;
  onSelect: (id: string) => void;
  disabled: boolean;
};

export default function TripHistory({ bookings, selected, onSelect, disabled }: Props) {
  const { t } = useLanguage();
  const past = bookings.filter(item => isTerminalBooking(item.status));
  if (!past.length) return null;

  return (
    <section className="trip-history">
      <h4>{t('Trip history', 'আগের ট্রিপ')}</h4>
      <div className="trip-list">
        {past.map(item => (
          <button type="button" key={item.id} aria-pressed={selected?.id === item.id}
            onClick={() => onSelect(item.id)}>
            <strong>{item.pickup.address} → {item.destination.address}</strong>
            <span>{new Date(item.completedAt ?? item.cancelledAt ?? item.createdAt).toLocaleString()}
              {' · '}{item.status === 'COMPLETED'
                ? t('Completed', 'সম্পন্ন') + ' · ' + item.fare.currency + ' ' + item.fare.totalFare
                : item.status === 'CANCELLED' ? t('Cancelled', 'বাতিল') : t('Expired', 'মেয়াদ শেষ')}
            </span>
          </button>
        ))}
      </div>
      {selected?.status === 'COMPLETED' && (
        disabled ? <p>{t('Reconnect to download or rate.', 'রসিদ বা রেটিংয়ের জন্য আবার সংযুক্ত হোন।')}</p>
          : <TripActions key={selected.id} id={selected.id} />
      )}
    </section>
  );
}

function TripActions({ id }: { id: string }) {
  const { t } = useLanguage();
  const path = '/ambulance/history/' + id;
  const [rating, setRating] = useState<number | null>();
  const [choice, setChoice] = useState(0);
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState(false);
  const [retry, setRetry] = useState(0);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    request<{ stars?: number }>(path + '/rating')
      .then(result => { if (active) setRating(result.stars ?? null); })
      .catch(() => { if (active) setFailed(true); });
    return () => { active = false; };
  }, [path, retry]);

  async function rate() {
    setBusy(true);
    setError('');
    try {
      await request<void>(path + '/rating/' + choice, 'POST');
      setRating(choice);
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) {
        setRating(undefined);
        setRetry(value => value + 1);
      } else {
        setError(t('Could not save rating. Try again.', 'রেটিং সংরক্ষণ হয়নি। আবার চেষ্টা করুন।'));
      }
    } finally {
      setBusy(false);
    }
  }

  async function download() {
    setBusy(true);
    setError('');
    try {
      const pdf = await request<Blob>(path + '/receipt', 'GET', undefined, true, 'blob');
      const link = document.createElement('a');
      link.href = URL.createObjectURL(pdf);
      link.download = 'pashe-' + id + '.pdf';
      link.click();
      setTimeout(() => URL.revokeObjectURL(link.href), 30000);
    } catch {
      setError(t('Receipt unavailable. Try again.', 'রসিদ পাওয়া যায়নি। আবার চেষ্টা করুন।'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="trip-actions">
      <button type="button" className="am-secondary" disabled={busy} onClick={download}>
        {t('Download receipt (PDF)', 'রসিদ ডাউনলোড করুন (PDF)')}
      </button>
      {failed ? (
        <button type="button" className="am-secondary"
          onClick={() => { setFailed(false); setRetry(value => value + 1); }}>
          {t('Retry loading rating', 'রেটিং আবার লোড করুন')}
        </button>
      ) : rating === null ? (
        <>
          <label>{t('Rate once', 'একবার রেটিং দিন')}{' '}
            <select disabled={busy} value={choice} onChange={event => setChoice(Number(event.target.value))}>
              <option value={0}>{t('Choose stars', 'স্টার বেছে নিন')}</option>
              {[1, 2, 3, 4, 5].map(n => <option value={n} key={n}>{n} ★</option>)}
            </select>
          </label>
          <button type="button" className="am-primary" disabled={!choice || busy} onClick={rate}>
            {t('Submit rating', 'রেটিং দিন')}
          </button>
        </>
      ) : (
        <span role="status">{rating === undefined ? t('Loading…', 'লোড হচ্ছে…')
          : t('Your rating', 'আপনার রেটিং') + ' · ' + rating + '/5 ★'}</span>
      )}
      {error && <p role="alert">{error}</p>}
    </div>
  );
}
