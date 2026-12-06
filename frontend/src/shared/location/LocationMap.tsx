import { useEffect, useRef, useState } from 'react';
import * as L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import type { Coordinates } from './types';

export default function LocationMap({ value, onSelect, disabled, bn, readOnly = false }: {
  value: Coordinates | null;
  onSelect: (value: Coordinates) => void;
  disabled: boolean;
  bn: boolean;
  readOnly?: boolean;
}) {
  const container = useRef<HTMLDivElement>(null);
  const map = useRef<L.Map | null>(null);
  const marker = useRef<L.Marker | null>(null);
  const [tileError, setTileError] = useState(false);

  useEffect(() => {
    if (!container.current) return;
    const instance = L.map(container.current).setView([23.81, 90.41], 11);
    map.current = instance;
    const tiles = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
      maxZoom: 19,
      referrerPolicy: 'strict-origin-when-cross-origin',
    }).addTo(instance);
    tiles.on('tileerror', () => setTileError(true));
    const element = container.current;
    const resize = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(() => {
      if (element.clientWidth && element.clientHeight) instance.invalidateSize({ pan: false });
    });
    resize?.observe(element);
    return () => {
      resize?.disconnect();
      instance.remove();
      map.current = null;
      marker.current = null;
    };
  }, []);

  useEffect(() => {
    const instance = map.current;
    if (!instance) return;
    const click = (event: L.LeafletMouseEvent) => {
      if (!disabled && !readOnly) onSelect({ latitude: event.latlng.lat, longitude: event.latlng.wrap().lng });
    };
    instance.on('click', click);
    return () => { instance.off('click', click); };
  }, [onSelect, disabled, readOnly]);

  useEffect(() => {
    const instance = map.current;
    if (!instance) return;
    if (!value) {
      marker.current?.remove();
      marker.current = null;
      return;
    }
    const point: L.LatLngTuple = [value.latitude, value.longitude];
    if (marker.current) marker.current.setLatLng(point);
    else marker.current = L.marker(point, {
      interactive: false,
      keyboard: false,
      icon: L.divIcon({
        className: 'location-pin',
        html: '<svg width="32" height="42" viewBox="0 0 32 42" xmlns="http://www.w3.org/2000/svg"><path d="M16 40S1 23 1 16a15 15 0 0 1 30 0c0 7-15 24-15 24Z" fill="#2563eb" stroke="white" stroke-width="2"/><circle cx="16" cy="16" r="5" fill="white"/></svg>',
        iconSize: [32, 42], iconAnchor: [16, 40],
      }),
    }).addTo(instance);
    if (!instance.getBounds().pad(-0.15).contains(point) || instance.getZoom() < 14) {
      instance.setView(point, Math.max(instance.getZoom(), 14));
    }
  }, [value]);

  return <>
    <div ref={container} className="location-map" aria-label={readOnly ? (bn ? 'হাসপাতালের মানচিত্র' : 'Hospital map') : (bn ? 'অবস্থান মানচিত্র' : 'Location map')} />
    {tileError && <p role="status" className="location-message-error">{readOnly ? (bn ? 'মানচিত্রের কিছু অংশ লোড হয়নি।' : 'Some map tiles could not load.') : (bn ? 'মানচিত্রের কিছু অংশ লোড হয়নি। অন্য পদ্ধতিতে অবস্থান নির্বাচন করুন।' : 'Some map tiles could not load. You can still use search, GPS or coordinates.')}</p>}
  </>;
}
