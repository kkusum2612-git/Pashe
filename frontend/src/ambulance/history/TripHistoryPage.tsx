import { useState } from 'react';
import { useLanguage } from '../../shared/i18n/useLanguage';
import { bookingApi } from '../booking/api';
import { isTerminalBooking } from '../booking/types';
import { useBookingPolling } from '../booking/useBookingPolling';
import TripHistory from './TripHistory';

export default function TripHistoryPage({ offline }: { offline: boolean }) {
  const { t } = useLanguage();
  const [filter, setFilter] = useState('ALL');
  const [selectedId, setSelectedId] = useState('');
  const { data, error, loading, stale, refresh } =
    useBookingPolling(bookingApi.getMyBookings, !offline, 60000);

  const past = (data ?? []).filter(item => isTerminalBooking(item.status));
  const visible = past.filter(item => filter === 'ALL' || item.status === filter);
  const selected = visible.find(item => item.id === selectedId) ?? visible[0];

  return (
    <section className="am-panel">
      <div className="am-heading">
        <label>
          {t('Trip status', 'ট্রিপের অবস্থা')}{' '}
          <select value={filter} onChange={event => {
            setFilter(event.target.value);
            setSelectedId('');
          }}>
            <option value="ALL">{t('All past trips', 'আগের সব ট্রিপ')}</option>
            <option value="COMPLETED">{t('Completed', 'সম্পন্ন')}</option>
            <option value="CANCELLED">{t('Cancelled', 'বাতিল')}</option>
            <option value="EXPIRED">{t('Expired', 'মেয়াদ শেষ')}</option>
          </select>
        </label>
        <button type="button" className="am-secondary" disabled={offline || loading}
          onClick={() => refresh()}>{t('Refresh', 'আপডেট করুন')}</button>
      </div>
      {loading && <p role="status">{t('Loading trips…', 'ট্রিপ লোড হচ্ছে…')}</p>}
      {!offline && Boolean(error) && <p role="alert">
        {t('Could not update trips. Try Refresh.', 'ট্রিপ আপডেট হয়নি। আবার চেষ্টা করুন।')}
      </p>}
      {!stale && data && !visible.length && <p role="status">
        {past.length ? t('No trips match this status.', 'এই অবস্থার কোনো ট্রিপ নেই।')
          : t('No past trips yet.', 'আগের কোনো ট্রিপ নেই।')}
      </p>}
      {selected && <>
        <TripHistory bookings={visible} selected={selected} onSelect={setSelectedId} disabled={stale} />
        {selected.status === 'COMPLETED' && <p className="am-muted">
          {t('Base fare', 'মূল ভাড়া')} {selected.fare.currency} {selected.fare.baseFare}
          {' + '}{t('distance charge', 'দূরত্বের ভাড়া')} {selected.fare.distanceCharge}
          {' = '}{selected.fare.currency} {selected.fare.totalFare}
        </p>}
      </>}
      <a href="#/auth/verified-ambulances">{t('Find an Ambulance', 'অ্যাম্বুলেন্স খুঁজুন')}</a>
    </section>
  );
}
