import { useId, useMemo, useState } from 'react';
import LocationMap from '../../shared/location/LocationMap';
import { coordinatesFrom } from '../../shared/location/types';
import type { DonorAlert } from './api';
import '../../shared/location/location.css';

const ignoreSelection = () => {};

export default function HospitalLocation({ alert, bn, offline }: {
  alert: DonorAlert;
  bn: boolean;
  offline: boolean;
}) {
  const [expanded, setExpanded] = useState(false);
  const mapId = useId();
  const { hospitalLatitude, hospitalLongitude } = alert;
  // A polling refresh must not reset the donor's map zoom or center.
  const coordinates = useMemo(() => coordinatesFrom(hospitalLatitude, hospitalLongitude),
    [hospitalLatitude, hospitalLongitude]);
  if (!coordinates) return <p className="blood-alert-location-note">{bn ? 'হাসপাতালের মানচিত্র উপলব্ধ নয়।' : 'Hospital map unavailable.'}</p>;
  const destination = `${coordinates.latitude},${coordinates.longitude}`;
  const directionsUrl = `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(destination)}`;
  return (
    <div className="blood-alert-location">
      <button className="blood-alert-map-toggle" type="button" aria-expanded={expanded && !offline}
        aria-controls={mapId} disabled={offline} onClick={() => setExpanded(value => !value)}>
        <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="2.5"/></svg>
        <span>{expanded && !offline ? (bn ? 'হাসপাতালের অবস্থান লুকান' : 'Hide hospital location') : (bn ? 'হাসপাতালের অবস্থান দেখুন' : 'View hospital location')}</span>
        <span aria-hidden="true" className="blood-alert-map-chevron">{expanded && !offline ? '⌃' : '⌄'}</span>
      </button>
      <div id={mapId} hidden={!expanded || offline} className="blood-alert-map-frame">
        {expanded && !offline && <LocationMap value={coordinates} onSelect={ignoreSelection} disabled bn={bn} readOnly />}
      </div>
      {offline && <p className="blood-alert-location-note">{bn ? 'মানচিত্র দেখতে ইন্টারনেটে সংযোগ করুন।' : 'Reconnect to view the map and directions.'}</p>}
      {alert.responseStatus === 'ACCEPTED' && !offline && (
        <a className="blood-alert-directions" href={directionsUrl} target="_blank" rel="noopener noreferrer">
          <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="m3 11 18-8-8 18-2-8-8-2Z"/></svg>
          {bn ? 'Google Maps-এ পথনির্দেশ' : 'Get directions in Google Maps'}
          <svg aria-hidden="true" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="M13 5h6v6m0-6-9 9m8-1v6H5V6h6"/></svg>
        </a>
      )}
    </div>
  );
}
