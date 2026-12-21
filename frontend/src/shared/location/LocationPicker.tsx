import { useEffect, useId, useRef, useState } from 'react';
import LocationMap from './LocationMap';
import { searchLocations } from './api';
import { coordinatesFrom } from './types';
import type { Coordinates, LocationResult } from './types';
import './location.css';

type Status = 'idle' | 'gps' | 'search' | 'gps-error' | 'search-error' | 'empty' | 'invalid';

export default function LocationPicker({ value, onChange, disabled = false, bn = false, selectedLabel = '', title, description }: {
  value: Coordinates | null;
  onChange: (value: Coordinates | null, label?: string) => void;
  disabled?: boolean;
  bn?: boolean;
  selectedLabel?: string;
  title?: string;
  description?: string;
}) {
  const t = (en: string, bangla: string) => bn ? bangla : en;
  const searchId = useId();
  const [query, setQuery] = useState('');
  const [results, setResults] = useState<LocationResult[]>([]);
  const [status, setStatus] = useState<Status>('idle');
  const [manual, setManual] = useState(false);
  const [mapOpen, setMapOpen] = useState(false);
  const [lat, setLat] = useState('');
  const [lon, setLon] = useState('');
  const operation = useRef(0);
  const latest = useRef({ onChange, disabled });
  useEffect(() => { latest.current = { onChange, disabled }; }, [onChange, disabled]);
  useEffect(() => () => { operation.current += 1; }, []);
  const busy = status === 'gps' || status === 'search';
  const blocked = disabled || busy;

  function select(point: Coordinates, label?: string) {
    operation.current += 1;
    setResults([]);
    setQuery('');
    setStatus('idle');
    setManual(false);
    setLat(String(point.latitude));
    setLon(String(point.longitude));
    onChange({ latitude: point.latitude, longitude: point.longitude }, label);
  }

  function locate() {
    if (!navigator.geolocation) { setStatus('gps-error'); return; }
    const id = ++operation.current;
    setResults([]);
    setStatus('gps');
    navigator.geolocation.getCurrentPosition(position => {
      if (operation.current !== id) return;
      if (latest.current.disabled) { setStatus('idle'); return; }
      const point = coordinatesFrom(position.coords.latitude, position.coords.longitude);
      if (!point) { setStatus('gps-error'); return; }
      setLat(String(point.latitude));
      setLon(String(point.longitude));
      setQuery('');
      setManual(false);
      latest.current.onChange(point);
      setStatus('idle');
    }, () => {
      if (operation.current === id) setStatus('gps-error');
    }, { enableHighAccuracy: true, timeout: 10000, maximumAge: 0 });
  }

  async function search() {
    const id = ++operation.current;
    setResults([]);
    setStatus('search');
    try {
      const data = await searchLocations(query.trim());
      if (operation.current !== id) return;
      if (latest.current.disabled) { setStatus('idle'); return; }
      const valid = data.filter(item => coordinatesFrom(item.latitude, item.longitude));
      setResults(valid);
      setStatus(valid.length ? 'idle' : 'empty');
    } catch {
      if (operation.current === id) setStatus('search-error');
    }
  }

  function useManual() {
    const point = lat.trim() && lon.trim() ? coordinatesFrom(Number(lat), Number(lon)) : null;
    if (!point) { setStatus('invalid'); return; }
    select(point);
  }

  const message = {
    idle: '',
    gps: t('Detecting location…', 'অবস্থান নির্ণয় হচ্ছে…'),
    search: t('Searching…', 'খোঁজা হচ্ছে…'),
    'gps-error': t('Location unavailable or permission denied. Search or enter coordinates instead.', 'অবস্থান পাওয়া যায়নি বা অনুমতি নেই। খুঁজুন অথবা স্থানাঙ্ক লিখুন।'),
    'search-error': t('Location search failed. Use current location, map or coordinates instead.', 'অবস্থান খোঁজা যায়নি। বর্তমান অবস্থান, মানচিত্র বা স্থানাঙ্ক ব্যবহার করুন।'),
    empty: t('No matching locations. Try a more specific name.', 'অবস্থান পাওয়া যায়নি। আরও নির্দিষ্ট নাম দিয়ে খুঁজুন।'),
    invalid: t('Enter valid latitude (-90 to 90) and longitude (-180 to 180).', 'সঠিক অক্ষাংশ ও দ্রাঘিমাংশ লিখুন।'),
  }[status];

  const coordinateLabel = value ? `${value.latitude.toFixed(5)}, ${value.longitude.toFixed(5)}` : '';
  const hasPlaceName = Boolean(selectedLabel.trim() && selectedLabel.trim() !== coordinateLabel);

  return (
    <section className="location-picker" aria-label={title || t('Location', 'অবস্থান')}>
      <header className="location-header">
        <h4>{title || t('Location', 'অবস্থান')}</h4>
        {description && <p>{description}</p>}
      </header>
      <div className="location-search">
        <label className="location-sr-only" htmlFor={searchId}>{t('Search location by name', 'নাম দিয়ে অবস্থান খুঁজুন')}</label>
        <div className="location-search-row">
          <svg className="location-search-icon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true"><circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/></svg>
          <input id={searchId} value={query} maxLength={200} disabled={blocked} placeholder={t('Search a place or address', 'স্থান বা ঠিকানা খুঁজুন')} onChange={e => { setQuery(e.target.value); setResults([]); setStatus('idle'); }}
            onKeyDown={e => { if (e.key === 'Enter') { e.preventDefault(); if (!blocked && query.trim().length >= 3) void search(); } if (e.key === 'Escape') setResults([]); }} />
          <button type="button" className="location-search-button" disabled={blocked || query.trim().length < 3} onClick={() => void search()}>{t('Search', 'খুঁজুন')}</button>
        </div>
        {results.length > 0 && <ul className="location-results" aria-label={t('Search results', 'অনুসন্ধানের ফলাফল')}>{results.map((item, index) => (
          <li key={`${item.latitude},${item.longitude},${index}`}><button type="button" disabled={blocked} onClick={() => select(item, item.label)}><svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true"><path d="M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="2.5"/></svg><span>{item.label}</span></button></li>
        ))}</ul>}
      </div>
      <div className="location-options">
        <button type="button" disabled={blocked} onClick={locate}><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true"><circle cx="12" cy="12" r="7"/><circle cx="12" cy="12" r="2.5"/><path d="M12 2v3m0 14v3M2 12h3m14 0h3"/></svg>{t('Use my current location', 'আমার বর্তমান অবস্থান ব্যবহার করুন')}</button>
        <button type="button" disabled={blocked} aria-expanded={mapOpen} onClick={() => setMapOpen(!mapOpen)}><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true"><path d="m3 6 6-3 6 3 6-3v15l-6 3-6-3-6 3V6Zm6-3v15m6-12v15"/></svg>{mapOpen ? t('Hide map', 'মানচিত্র লুকান') : t('Choose on map', 'মানচিত্রে নির্বাচন করুন')}</button>
      </div>
      {message && <div role="status" className={`location-message ${busy ? '' : 'location-message-error'}`}>{message}{busy && <button type="button" disabled={disabled} onClick={() => { operation.current += 1; setStatus('idle'); }}>{t('Cancel lookup', 'অনুসন্ধান বাতিল করুন')}</button>}</div>}
      {mapOpen && <div className="location-map-frame"><LocationMap bn={bn} value={value} disabled={blocked} onSelect={point => { if (coordinatesFrom(point.latitude, point.longitude)) select(point); }} /><p>{t('Click on the map to place or move the pin.', 'পিন বসাতে বা সরাতে মানচিত্রে ক্লিক করুন।')}</p></div>}
      <div className={`location-selection ${value ? 'is-selected' : ''}`}>
        <span className="location-selection-icon" aria-hidden="true">{value ? '✓' : '○'}</span>
        <div role="status" className="location-selection-text">
          <strong>{value ? (hasPlaceName ? selectedLabel : t('Location selected', 'অবস্থান নির্বাচিত')) : t('No location selected', 'অবস্থান নির্বাচন করা হয়নি')}</strong>
          <span>{value ? (hasPlaceName ? t('Location selected', 'অবস্থান নির্বাচিত') : coordinateLabel) : t('Search, use GPS or choose on the map.', 'খুঁজুন, জিপিএস ব্যবহার করুন বা মানচিত্রে নির্বাচন করুন।')}</span>
        </div>
        {value && <button type="button" disabled={blocked} onClick={() => { operation.current += 1; onChange(null); setLat(''); setLon(''); setQuery(''); setResults([]); setStatus('idle'); }}>{t('Clear location', 'অবস্থান মুছুন')}</button>}
      </div>
      <button className="location-advanced" type="button" disabled={blocked} aria-expanded={manual} onClick={() => {
        if (!manual) { setLat(value ? String(value.latitude) : ''); setLon(value ? String(value.longitude) : ''); }
        setManual(!manual);
      }}>{t('Enter coordinates', 'স্থানাঙ্ক লিখুন')} <span aria-hidden="true">{manual ? '−' : '+'}</span></button>
      {manual && <div className="location-manual">
        <label>{t('Latitude', 'অক্ষাংশ')}<input inputMode="decimal" value={lat} disabled={blocked} onChange={e => setLat(e.target.value)} /></label>
        <label>{t('Longitude', 'দ্রাঘিমাংশ')}<input inputMode="decimal" value={lon} disabled={blocked} onChange={e => setLon(e.target.value)} /></label>
        <button type="button" className="location-search-button" disabled={blocked} onClick={useManual}>{t('Use coordinates', 'স্থানাঙ্ক ব্যবহার করুন')}</button>
      </div>}
      <small className="location-attribution">{t('Search by openrouteservice / HeiGIT; map data © OpenStreetMap contributors.', 'অবস্থান অনুসন্ধান: openrouteservice / HeiGIT; মানচিত্র © OpenStreetMap contributors.')}</small>
    </section>
  );
}
