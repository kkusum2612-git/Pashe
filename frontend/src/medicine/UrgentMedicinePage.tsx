
import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import LocationPicker from '../shared/location/LocationPicker';
import type { Coordinates } from '../shared/location/types';
import { getMyMedicines, getPrescriptions, searchMedicines } from './api';
import type { CatalogMedicine, MedicinePrescription, UserMedicine } from './types';
import {
  createUrgentRequest, getUrgentRequests, pickupTime, updateUrgentRequest, urgentError,
} from './urgentMedicineApi';
import type { PharmacyReply, UrgentLine, UrgentRequest, UrgentStatus } from './urgentMedicineApi';
import { useUrgentPolling } from './useUrgentPolling';

const labels: Record<UrgentStatus, string> = {
  OPEN: 'Waiting for pharmacy replies',
  RESERVED: 'Pickup reserved',
  COLLECTED: 'Pharmacy marked picked up',
  COMPLETED: 'Pickup confirmed',
  CANCELLED: 'Cancelled',
  EXPIRED: 'Expired',
};

interface CartLine extends UrgentLine {
  requiresPrescription: boolean;
  canSubstitute: boolean;
}

function OfferCard({ offer, lines, action }: { offer: PharmacyReply; lines: UrgentLine[]; action?: () => void }) {
  return <article className="medicine-item">
    <h4>{offer.shopName}</h4>
    <p>{offer.address} · {offer.distanceKm.toFixed(1)} km · {offer.open
      ? offer.openUntil ? 'Open until ' + pickupTime(offer.openUntil) : 'Open'
      : 'Closed'}</p>
    {offer.responseRate !== null && <p>{offer.responseRate}% reply rate in the last 30 days</p>}
    {offer.allAvailable && <p><strong>All requested quantities available</strong></p>}
    <ul>{offer.items.map(item => {
      const requested = lines.find(line => line.medicineId === item.requestedId);
      return <li key={item.requestedId}>
        {requested?.medicineName ?? 'Medicine'} · {item.quantity === 0 ? 'Unavailable' : <>
          {item.quantity} of {requested?.quantity} available
          {item.offeredId !== item.requestedId && ' as ' + item.offeredName}
          {item.estimatedUnitPrice !== null && ' · ৳' + item.estimatedUnitPrice.toFixed(2) + ' each'}
        </>}
      </li>;
    })}</ul>
    <div className="medicine-actions">
      <a href={'tel:' + offer.phone}>Call pharmacy</a>
      {action && <button type="button" onClick={action}>Reserve for pickup</button>}
    </div>
  </article>;
}

function RequestCard({ row, disabled, update }: {
  row: UrgentRequest;
  disabled: boolean;
  update: (value: UrgentRequest) => void;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const selected = row.replies.find(reply => reply.pharmacyId === row.reservedPharmacyId);
  const positive = row.replies.some(reply => reply.items.some(item => item.quantity > 0));
  const canExpand = !positive && row.radiusKm < 20 && (row.radiusKm >= 10 || row.invitedCount === 0);

  async function act(action: 'expand' | 'allow-alternatives' | 'reserve' | 'confirm-pickup' | 'cancel', data?: unknown) {
    if (busy || disabled) return;
    setBusy(true);
    setError('');
    try {
      update(await updateUrgentRequest(row.id, action, data));
    } catch (error) {
      setError(urgentError(error, 'Unable to update the request. Try again.'));
    } finally {
      setBusy(false);
    }
  }

  async function confirm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const items = (selected?.items ?? []).filter(item => item.quantity > 0).map(item => ({
      requestedId: item.requestedId, quantity: Number(form.get(item.requestedId)),
    }));
    await act('confirm-pickup', { items });
  }

  return <article className="medicine-item">
    <h3>{row.items.map(item => item.medicineName).join(', ')}</h3>
    <p role="status"><strong>{labels[row.status]}</strong></p>
    {row.status === 'OPEN' && row.items.some(item => item.allowAlternative) && <p>Eligible equivalent brands accepted for selected medicines.</p>}
    {error && <p role="alert" className="auth-alert">{error}</p>}
    {row.status === 'OPEN' && <>
      <p>Searched {row.radiusKm} km · {row.invitedCount} pharmacies invited · Closes {pickupTime(row.expiresAt)}</p>
      {!positive && <p>No pharmacy has offered these medicines yet. Nearby open pharmacies can also be called from the directory.</p>}
      <div className="medicine-actions">
        {canExpand && <button type="button" disabled={busy || disabled} onClick={() => void act('expand')}>Search within 20 km</button>}
        {!positive && row.items.some(item => item.alternativeEligible && !item.allowAlternative) && (
          <button type="button" disabled={busy || disabled} onClick={() => void act('allow-alternatives')}>Accept eligible equivalent brands</button>
        )}
        <a href="#/auth/pharmacy-directory">Find open pharmacies</a>
        <button type="button" disabled={busy || disabled} onClick={() => void act('cancel')}>Cancel request</button>
      </div>
      {row.replies.length > 0 && <p>Prices are estimates. Confirm the price at pickup.</p>}
      {row.replies.map(reply => (
        <OfferCard key={reply.pharmacyId} offer={reply} lines={row.items}
          action={!busy && !disabled && reply.open && reply.items.some(item => item.quantity > 0)
            ? () => void act('reserve', { pharmacyId: reply.pharmacyId }) : undefined} />
      ))}
    </>}
    {(row.status === 'RESERVED' || row.status === 'COLLECTED') && selected && (
      <OfferCard offer={selected} lines={row.items} />
    )}
    {row.status === 'RESERVED' && <div className="medicine-actions">
      {row.holdUntil && <p>Held until {pickupTime(row.holdUntil)}.</p>}
      <button type="button" disabled={busy || disabled} onClick={() => void act('cancel')}>Cancel pickup</button>
    </div>}
    {row.status === 'COLLECTED' && selected && <form onSubmit={event => void confirm(event)}>
      <fieldset disabled={busy || disabled}>
        <legend>Confirm quantities collected</legend>
        {selected.items.filter(item => item.quantity > 0).map(item => <label key={item.requestedId} className="auth-field">
          {item.offeredName}
          <input name={item.requestedId} type="number" min="0" max={item.quantity} defaultValue={item.quantity} required />
        </label>)}
        <button type="submit">Confirm pickup</button>
      </fieldset>
    </form>}
    {row.status === 'COMPLETED' && row.purchases.length > 0 && <ul>
      {row.purchases.map(item => <li key={item.requestedId}>
        {row.items.find(line => line.medicineId === item.requestedId)?.medicineName} · {item.quantity} collected
        {item.restocked && ' · Updated in My Medicines'}
      </li>)}
    </ul>}
  </article>;
}

export default function UrgentMedicinePage({ offline }: { offline: boolean }) {
  const polling = useUrgentPolling(getUrgentRequests, offline);
  const [catalog, setCatalog] = useState<CatalogMedicine[]>([]);
  const [medicines, setMedicines] = useState<UserMedicine[]>([]);
  const [prescriptions, setPrescriptions] = useState<MedicinePrescription[]>([]);
  const [cart, setCart] = useState<CartLine[]>([]);
  const [location, setLocation] = useState<Coordinates | null>(null);
  const [prescription, setPrescription] = useState('');
  const [selected, setSelected] = useState('');
  const [refillId, setRefillId] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const attempt = useRef<{ signature: string; id: string } | null>(null);

  useEffect(() => {
    if (offline) return;
    let active = true;
    Promise.all([searchMedicines(), getMyMedicines(), getPrescriptions()]).then(([products, mine, rx]) => {
      if (!active) return;
      setCatalog(products.filter(item => !item.controlledMedicine));
      setMedicines(mine);
      setPrescriptions(rx);
      const prefill = new URLSearchParams(window.location.hash.split('?')[1] ?? '').get('refill');
      if (prefill) setRefillId(prefill);
    }).catch(() => { if (active) setError('Unable to load the medicine catalog and prescriptions.'); });
    return () => { active = false; };
  }, [offline]);

  async function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const query = String(new FormData(event.currentTarget).get('query') ?? '');
    setBusy(true);
    setError('');
    try {
      setCatalog((await searchMedicines(query)).filter(item => !item.controlledMedicine));
      setSelected('');
    } catch {
      setError('Unable to search the catalog.');
    } finally {
      setBusy(false);
    }
  }

  function addProduct(product: CatalogMedicine | undefined, refill?: UserMedicine) {
    const id = product?.id ?? refill?.medicineId;
    if (!id || cart.length >= 8 || cart.some(item => item.medicineId === id)) return;
    setCart(previous => [...previous, {
      medicineId: id, medicineName: product?.brandName ?? refill?.medicineName ?? '',
      quantity: 1, allowAlternative: false, userMedicineId: refill?.id ?? null,
      requiresPrescription: Boolean(product?.prescriptionOnly), canSubstitute: !product?.doNotSubstitute,
    }]);
    if (refill) setPrescription(refill.prescriptionId ?? prescription);
  }

  async function send(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!location || cart.length === 0) {
      setError('Add a medicine and choose a location for nearby pharmacy matching.');
      return;
    }
    if (cart.some(item => item.requiresPrescription) && !prescription) {
      setError('Attach a prescription for the selected prescription-only medicine.');
      return;
    }
    const form = new FormData(event.currentTarget);
    const data = {
      latitude: Number(location.latitude.toFixed(6)),
      longitude: Number(location.longitude.toFixed(6)),
      prescriptionId: prescription || null,
      items: cart.map(item => ({
        medicineId: item.medicineId, userMedicineId: item.userMedicineId,
        quantity: Number(form.get('quantity-' + item.medicineId)),
        allowAlternative: item.canSubstitute && form.get('alt-' + item.medicineId) === 'on',
      })),
    };
    const signature = JSON.stringify(data);
    const id = attempt.current?.signature === signature ? attempt.current.id : crypto.randomUUID();
    attempt.current = { signature, id };
    setBusy(true);
    setError('');
    setNotice('');
    try {
      polling.update(await createUrgentRequest({ ...data, eventId: id }));
      attempt.current = null;
      setNotice('Request sent. Pharmacy replies will appear below.');
      setCart([]);
    } catch (error) {
      setError(urgentError(error, 'Unable to send the request. Check the medicines, prescription, and location.'));
    } finally {
      setBusy(false);
    }
  }

  const refill = medicines.find(item => item.id === refillId);
  const disabled = offline || busy;

  return <div className="medicine-care">
    <section className="medicine-panel">
      <h2>Urgent medicine request</h2>
      <p>Ask nearby open pharmacies about availability and collect a confirmed pickup yourself.</p>
      {error && <p role="alert" className="auth-alert">{error}</p>}
      {notice && <p role="status">{notice}</p>}
      <div className="medicine-actions"><a href="#/auth/medicine">Back to Medicine Care</a></div>
      <form onSubmit={event => void search(event)}>
        <fieldset disabled={disabled}>
          <label className="auth-field">Search catalog medicines
            <input name="query" maxLength={100} />
          </label>
          <button type="submit">Search catalog</button>
        </fieldset>
      </form>
      <div className="medicine-fields">
        <label className="auth-field">Catalog medicine
          <select value={selected} onChange={event => setSelected(event.target.value)} disabled={disabled}>
            <option value="">Choose a medicine</option>
            {catalog.map(item => <option value={item.id} key={item.id}>{item.brandName} · {item.form}</option>)}
          </select>
        </label>
        <label className="auth-field">Refill from My Medicines
          <select value={refillId} onChange={event => setRefillId(event.target.value)} disabled={disabled}>
            <option value="">Choose a medicine record</option>
            {medicines.filter(item => item.status === 'ACTIVE' && item.medicineId).map(item => (
              <option value={item.id} key={item.id}>{item.medicineName}</option>
            ))}
          </select>
        </label>
      </div>
      <div className="medicine-actions">
        <button type="button" disabled={disabled || !selected} onClick={() => addProduct(catalog.find(item => item.id === selected))}>Add catalog medicine</button>
        <button type="button" disabled={disabled || !refill?.medicineId}
          onClick={() => addProduct(catalog.find(item => item.id === refill?.medicineId), refill)}>Add for refill</button>
      </div>
      <form onSubmit={event => void send(event)}>
        <fieldset disabled={disabled}>
          {cart.map(item => <div key={item.medicineId} className="medicine-item">
            <h3>{item.medicineName}</h3>
            <label className="auth-field">Quantity of {item.medicineName}
              <input name={'quantity-' + item.medicineId} type="number" min="1" max="500" defaultValue="1" required />
            </label>
            {item.canSubstitute && <label className="medicine-checkbox">
              <input type="checkbox" name={'alt-' + item.medicineId} /> Accept an equivalent brand
            </label>}
            {item.requiresPrescription && <p>Prescription required</p>}
            <button type="button" onClick={() => setCart(previous => previous.filter(line => line.medicineId !== item.medicineId))}>Remove {item.medicineName}</button>
          </div>)}
          <label className="auth-field">Prescription
            <select value={prescription} onChange={event => setPrescription(event.target.value)}>
              <option value="">None selected</option>
              {prescriptions.map(rx => <option key={rx.id} value={rx.id}>{rx.doctorName} · {rx.prescriptionDate}</option>)}
            </select>
          </label>
          <LocationPicker value={location} onChange={setLocation} disabled={disabled} title="Pickup search location"
            description="Pharmacies see their distance from you. The selected pharmacy gets your contact details after you reserve." />
          <button type="submit" className="auth-primary" disabled={cart.length === 0}>Send urgent request</button>
        </fieldset>
      </form>
    </section>
    <section className="medicine-panel">
      <h2>My urgent requests</h2>
      {polling.failed && <p role="alert">Unable to refresh requests.</p>}
      {polling.items.length === 0 && <p>No urgent requests to show.</p>}
      {polling.items.map(row => <RequestCard row={row} key={row.id} disabled={offline} update={polling.update} />)}
    </section>
  </div>;
}
