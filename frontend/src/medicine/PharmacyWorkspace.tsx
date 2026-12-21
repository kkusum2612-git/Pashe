
import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { request } from '../auth/api';
import { searchMedicines } from './api';
import type { CatalogMedicine } from './types';
import { coordinatesFrom } from '../shared/location/types';
import type { Coordinates } from '../shared/location/types';

const base = '/medicine/pharmacies';
const ownerPath = base + '/application';
const demoPath = ownerPath + '/demo-phone';
const weekdays = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
type StockStatus = 'IN_STOCK' | 'LOW' | 'OUT';
type Mode = 'NORMAL' | 'LATE' | 'CLOSED';

const stockLabels = {
  IN_STOCK: 'In stock',
  LOW: 'Low',
  OUT: 'Out',
  UNCONFIRMED: 'Unconfirmed',
};

interface Opening {
  open: boolean;
  openUntil: string | null;
  reopenAt: string | null;
}
interface Day { weekday: number; opensAt: string; closesAt: string }
interface Hours { hours: Day[]; mode: Mode; until: string | null; opening: Opening }
interface Stock {
  medicineId: string;
  medicineName: string;
  status: StockStatus;
  priceOverride: number | null;
  mrp: number;
  updatedAt: string;
}
interface Shop extends Coordinates {
  id: string;
  shopName: string;
  address: string;
  phone: string;
  discountPercent: number;
  demoVerification: boolean;
  responseRate: number | null;
  opening: Opening;
}
interface PublicStock {
  medicineId: string;
  medicineName: string;
  status: keyof typeof stockLabels;
  estimatedPrice: number;
  updatedAt: string;
}

function formatTime(value: string) {
  return new Date(value).toLocaleString('en-GB', {
    timeZone: 'Asia/Dhaka', weekday: 'short', hour: 'numeric', minute: '2-digit',
  });
}

function openingLabel(opening: Opening) {
  if (opening.open) return 'Open until ' + (opening.openUntil ? formatTime(opening.openUntil) : 'closing');
  return opening.reopenAt ? 'Closed · Opens ' + formatTime(opening.reopenAt) : 'Closed';
}

export function PharmacyDemoPhone({ offline, onVerified }: { offline: boolean; onVerified: () => void }) {
  const [available, setAvailable] = useState(false);
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (offline) return;
    let active = true;
    void request<void>(demoPath).then(() => { if (active) setAvailable(true); }).catch(() => {});
    return () => { active = false; };
  }, [offline]);

  async function send() {
    setBusy(true);
    setError('');
    try {
      setCode((await request<{ demoCode: string }>(demoPath, 'POST')).demoCode);
    } catch {
      setError('Couldn’t request a demo code. Wait a minute before trying again.');
    } finally {
      setBusy(false);
    }
  }

  async function verify(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const fields = new FormData(event.currentTarget);
    setBusy(true);
    setError('');
    try {
      await request<void>(demoPath + '/confirm', 'POST', { code: fields.get('code') });
      onVerified();
    } catch {
      setError('The demo code was incorrect or expired.');
    } finally {
      setBusy(false);
    }
  }

  if (!available) return null;
  return <div className="medicine-note">
    <p>Demo phone verification simulates SMS for the academic presentation.</p>
    <button type="button" onClick={() => void send()} disabled={offline || busy}>Generate demo code</button>
    {code && <form onSubmit={event => void verify(event)}>
      <p role="status">Demo code <strong>{code}</strong></p>
      <label className="auth-field">Six-digit code
        <input name="code" inputMode="numeric" pattern="[0-9]{6}" required />
      </label>
      <button type="submit" disabled={offline || busy}>Verify demo code</button>
    </form>}
    {error && <p role="alert">{error}</p>}
  </div>;
}

export function PharmacyWorkspace({ offline }: { offline: boolean }) {
  const [hours, setHours] = useState<Hours>();
  const [stock, setStock] = useState<Stock[]>([]);
  const [catalog, setCatalog] = useState<CatalogMedicine[]>([]);
  const [selection, setSelection] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    if (offline) return;
    let active = true;
    Promise.all([request<Hours>(ownerPath + '/hours'), request<Stock[]>(ownerPath + '/stock'), searchMedicines()])
      .then(([currentHours, currentStock, medicines]) => {
        if (active) { setHours(currentHours); setStock(currentStock); setCatalog(medicines); }
      }).catch(() => { if (active) setError('Unable to load pharmacy operations.'); });
    return () => { active = false; };
  }, [offline]);

  async function run(operation: () => Promise<void>, message: string) {
    setError('');
    setNotice('');
    setBusy(true);
    try {
      await operation();
      setNotice(message);
    } catch {
      setError('Unable to save. Check the information and try again.');
    } finally {
      setBusy(false);
    }
  }

  async function saveHours(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const weekly = weekdays.flatMap((_, index) => {
      const opensAt = String(data.get('opens-' + index) ?? '');
      const closesAt = String(data.get('closes-' + index) ?? '');
      return opensAt || closesAt ? [{ weekday: index + 1, opensAt, closesAt }] : [];
    });
    if (weekly.some(day => !day.opensAt || !day.closesAt || day.opensAt === day.closesAt)) {
      setError('Enter two different times for each open day. Leave both blank for a closed day.');
      return;
    }
    await run(async () => {
      setHours(await request<Hours>(ownerPath + '/hours', 'PUT', { hours: weekly }));
      setRevision(previous => previous + 1);
    }, 'Weekly hours saved.');
  }

  async function override(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const mode = data.get('mode');
    const reopen = String(data.get('reopen') || '');
    await run(async () => {
      setHours(await request<Hours>(ownerPath + '/hours/override', 'PUT', {
        mode, until: mode === 'CLOSED' && reopen ? reopen + ':00+06:00' : null,
      }));
    }, 'Opening override saved.');
  }

  async function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    await run(async () => {
      setCatalog(await searchMedicines(String(data.get('search') || '')));
      setSelection('');
    }, 'Catalog results updated.');
  }

  async function updateStock(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const price = String(data.get('price') || '');
    await run(async () => {
      await request<void>(ownerPath + '/stock/' + selection, 'PUT', {
        status: data.get('status'), priceOverride: price ? Number(price) : null,
      });
      setStock(await request<Stock[]>(ownerPath + '/stock'));
      setRevision(previous => previous + 1);
    }, 'Stock updated.');
  }

  const selectedStock = stock.find(item => item.medicineId === selection);
  const disabled = offline || busy;
  return <section className="medicine-panel">
    <h2>Pharmacy operations</h2>
    {error && <p role="alert" className="auth-alert">{error}</p>}
    {notice && <p role="status">{notice}</p>}
    {hours && <>
      <h3>Opening hours</h3>
      <p>{openingLabel(hours.opening)} · Bangladesh time</p>
      <form key={'hours-' + revision} onSubmit={event => void saveHours(event)}>
        <fieldset disabled={disabled}>
          <p>Leave times blank on closed days. A closing time before opening continues into the next day.</p>
          {weekdays.map((name, index) => {
            const day = hours.hours.find(item => item.weekday === index + 1);
            return <div className="medicine-fields" key={name}>
              <label className="auth-field">{name} opens
                <input type="time" name={'opens-' + index} defaultValue={day?.opensAt.slice(0, 5)} />
              </label>
              <label className="auth-field">{name} closes
                <input type="time" name={'closes-' + index} defaultValue={day?.closesAt.slice(0, 5)} />
              </label>
            </div>;
          })}
          <button type="submit">Save weekly hours</button>
        </fieldset>
      </form>
      <form onSubmit={event => void override(event)}>
        <fieldset disabled={disabled}>
          <label className="auth-field">Temporary opening status
            <select name="mode" key={hours.mode} defaultValue={hours.mode}>
              <option value="NORMAL">Follow weekly hours</option>
              <option value="LATE">Open late until the next 8 AM</option>
              <option value="CLOSED">Temporarily closed</option>
            </select>
          </label>
          <label className="auth-field">Reopen at (optional, Bangladesh time)
            <input name="reopen" type="datetime-local" />
          </label>
          <button type="submit">Save temporary status</button>
        </fieldset>
      </form>
    </>}

    <h3>Stock</h3>
    <form onSubmit={event => void search(event)}>
      <fieldset disabled={disabled}>
        <label className="auth-field">Search the medicine catalog
          <input name="search" maxLength={100} />
        </label>
        <button type="submit">Search catalog</button>
      </fieldset>
    </form>
    <form onSubmit={event => void updateStock(event)}>
      <fieldset disabled={disabled}>
        <label className="auth-field">Catalog medicine
          <select value={selection} onChange={event => setSelection(event.target.value)} required>
            <option value="">Choose a medicine</option>
            {catalog.map(item => <option value={item.id} key={item.id}>{item.brandName} · {item.form}</option>)}
          </select>
        </label>
        {selection && <div key={selection + ':' + revision} className="medicine-fields">
          <label className="auth-field">Stock status
            <select name="status" defaultValue={selectedStock?.status ?? 'IN_STOCK'}>
              {(['IN_STOCK', 'LOW', 'OUT'] as const).map(status => (
                <option key={status} value={status}>{stockLabels[status]}</option>
              ))}
            </select>
          </label>
          <label className="auth-field">Price override (৳)
            <input name="price" type="number" min="0" max="9999999999.99" step="0.01"
              defaultValue={selectedStock?.priceOverride ?? ''} />
          </label>
        </div>}
        <button type="submit" disabled={!selection}>Save stock</button>
      </fieldset>
    </form>
    {stock.length > 0 && <ul>{stock.map(item => (
      <li key={item.medicineId}>{item.medicineName} · {stockLabels[item.status]} · Updated {formatTime(item.updatedAt)}</li>
    ))}</ul>}
  </section>;
}

function distanceKm(a: Coordinates, b: Coordinates) {
  const radians = (degrees: number) => degrees * Math.PI / 180;
  const fraction = Math.sin(radians(b.latitude - a.latitude) / 2) ** 2
    + Math.cos(radians(a.latitude)) * Math.cos(radians(b.latitude))
    * Math.sin(radians(b.longitude - a.longitude) / 2) ** 2;
  return 2 * 6371 * Math.asin(Math.sqrt(Math.min(1, fraction)));
}

export function PharmacyDirectory({ offline }: { offline: boolean }) {
  const [shops, setShops] = useState<Shop[]>();
  const [location, setLocation] = useState<Coordinates | null>(null);
  const [locating, setLocating] = useState(false);
  const [query, setQuery] = useState('');
  const [selected, setSelected] = useState<string | null>(null);
  const [items, setItems] = useState<PublicStock[]>();
  const [error, setError] = useState('');

  useEffect(() => {
    if (offline) return;
    let active = true;
    request<Shop[]>(base + '?query=' + encodeURIComponent(query))
      .then(value => { if (active) setShops(value); })
      .catch(() => { if (active) setError('Unable to load pharmacies.'); });
    return () => { active = false; };
  }, [offline, query]);

  useEffect(() => {
    if (!selected || offline) return;
    let active = true;
    request<PublicStock[]>(base + '/' + selected + '/stock')
      .then(value => { if (active) setItems(value); })
      .catch(() => { if (active) setError('Unable to load this pharmacy’s stock.'); });
    return () => { active = false; };
  }, [offline, selected]);

  function locate() {
    setError('');
    if (!navigator.geolocation) {
      setError('Location is unavailable.');
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(result => {
      setLocation(coordinatesFrom(result.coords.latitude, result.coords.longitude));
      setLocating(false);
    }, () => {
      setError('Unable to get your location.');
      setLocating(false);
    }, { timeout: 10_000 });
  }

  const listing = shops?.map(shop => ({
    shop, distance: location ? distanceKm(location, shop) : null,
  })).sort((a, b) => Number(b.shop.opening.open) - Number(a.shop.opening.open)
    || (a.distance ?? 0) - (b.distance ?? 0));

  return <section className="medicine-panel">
    <h2>Find a pharmacy</h2>
    {error && <p role="alert">{error}</p>}
    <form onSubmit={event => {
      event.preventDefault();
      const fields = new FormData(event.currentTarget);
      setQuery(String(fields.get('query') || ''));
      setError('');
    }}>
      <fieldset disabled={offline}>
        <label className="auth-field">Pharmacy name or address <input name="query" maxLength={100} /></label>
        <button type="submit">Search pharmacies</button>
      </fieldset>
    </form>
    <button type="button" onClick={locate} disabled={offline || locating}>Show distance from me</button>
    {listing?.length === 0 && <p>No verified pharmacies found.</p>}
    {listing?.map(({ shop, distance }) => <article className="medicine-item" key={shop.id}>
      <h3>{shop.shopName}</h3>
      <p>{shop.demoVerification ? 'Academic demo verification' : 'Verified pharmacy'} · {openingLabel(shop.opening)}</p>
      {shop.responseRate != null && <p>{shop.responseRate}% reply rate in the last 30 days</p>}
      <p>{shop.address} · {shop.discountPercent}% shop discount{distance !== null && ' · ' + distance.toFixed(1) + ' km away'}</p>
      <div className="medicine-actions">
        <a href={'tel:' + shop.phone}>Call pharmacy</a>
        <button type="button" disabled={offline} onClick={() => {
          setItems(undefined);
          setSelected(selected === shop.id ? null : shop.id);
        }}>{selected === shop.id ? 'Hide stock' : 'View stock'}</button>
      </div>
      {selected === shop.id && items && (items.length > 0 ? <>
        <p>Estimated prices. Confirm at the pharmacy.</p>
        <ul>{items.map(item => (
          <li key={item.medicineId}>{item.medicineName} · {stockLabels[item.status]} · ৳{item.estimatedPrice.toFixed(2)}</li>
        ))}</ul>
      </> : <p>No catalog stock has been listed.</p>)}
    </article>)}
  </section>;
}
