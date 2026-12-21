
import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import {
  getPharmacyInvitations, getUrgentAlternatives, getUrgentPrescriptionPhoto,
  markUrgentRequestPickedUp, pickupTime, replyToUrgentRequest, urgentError,
} from './urgentMedicineApi';
import type { AlternativeBrand, PharmacyInvitation, UrgentLine } from './urgentMedicineApi';
import { useUrgentPolling } from './useUrgentPolling';

function PrescriptionPhoto({ id, disabled }: { id: string; disabled: boolean }) {
  const [image, setImage] = useState('');
  const [error, setError] = useState(false);
  const [busy, setBusy] = useState(false);

  useEffect(() => () => { if (image) URL.revokeObjectURL(image); }, [image]);

  async function open() {
    setBusy(true);
    setError(false);
    try {
      setImage(URL.createObjectURL(await getUrgentPrescriptionPhoto(id)));
    } catch {
      setError(true);
    } finally {
      setBusy(false);
    }
  }

  return <div>
    {image ? <>
      <img src={image} className="medicine-prescription-image" alt="Prescription attached to this request" />
      <button type="button" onClick={() => setImage('')}>Close prescription</button>
    </> : <button type="button" onClick={() => void open()} disabled={disabled || busy}>View prescription</button>}
    {error && <p role="alert">The prescription photo is no longer available.</p>}
  </div>;
}

function ReplyRow({ item, invitation, disabled }: { item: UrgentLine; invitation: PharmacyInvitation; disabled: boolean }) {
  const previous = invitation.reply.find(reply => reply.requestedId === item.medicineId);
  const [alternatives, setAlternatives] = useState<AlternativeBrand[] | null>(null);
  const [error, setError] = useState(false);
  const [loading, setLoading] = useState(false);

  async function load() {
    setLoading(true);
    setError(false);
    try {
      setAlternatives(await getUrgentAlternatives(invitation.id, item.medicineId));
    } catch {
      setError(true);
    } finally {
      setLoading(false);
    }
  }

  return <div className="medicine-note">
    <p><strong>{item.medicineName}</strong> · {item.quantity} requested</p>
    <div className="medicine-fields">
      <label className="auth-field">Available quantity for {item.medicineName}
        <input type="number" name={'quantity-' + item.medicineId} min="0" max={item.quantity}
          defaultValue={previous?.quantity ?? 0} required />
      </label>
      <label className="auth-field">Brand offered for {item.medicineName}
        <select name={'brand-' + item.medicineId} defaultValue={previous?.offeredId ?? item.medicineId}>
          <option value={item.medicineId}>{item.medicineName}</option>
          {previous?.offeredId && previous.offeredId !== item.medicineId
            && !alternatives?.some(brand => brand.id === previous.offeredId)
            && <option value={previous.offeredId}>{previous.offeredName}</option>}
          {alternatives?.map(brand => <option key={brand.id} value={brand.id}>{brand.brandName} · {brand.form}</option>)}
        </select>
      </label>
    </div>
    {item.allowAlternative && alternatives === null
      && <button type="button" disabled={disabled || loading} onClick={() => void load()}>Find equivalent brands for {item.medicineName}</button>}
    {alternatives?.length === 0 && <p>No equivalent catalog brands available.</p>}
    {error && <p role="alert">Unable to load equivalent brands.</p>}
  </div>;
}

function InvitationCard({ invitation, disabled, update, refresh }: {
  invitation: PharmacyInvitation;
  disabled: boolean;
  update: (invitation: PharmacyInvitation) => void;
  refresh: () => Promise<void>;
}) {
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');

  async function reply(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const items = invitation.items.map(item => {
      const quantity = Number(form.get('quantity-' + item.medicineId));
      return {
        requestedId: item.medicineId,
        offeredId: quantity > 0 ? String(form.get('brand-' + item.medicineId)) : null,
        quantity,
      };
    });
    setBusy(true);
    setError('');
    setNotice('');
    try {
      update(await replyToUrgentRequest(invitation.id, items));
      setNotice('Reply sent. The patient can now view availability.');
    } catch (error) {
      setError(urgentError(error, 'Unable to save your reply. Check the quantities and offered brands.'));
      void refresh();
    } finally {
      setBusy(false);
    }
  }

  async function collect() {
    setBusy(true);
    setError('');
    try {
      update(await markUrgentRequestPickedUp(invitation.id));
      setNotice('Pickup recorded. The patient can confirm their quantities.');
    } catch (error) {
      setError(urgentError(error, 'Unable to mark the pickup.'));
      void refresh();
    } finally {
      setBusy(false);
    }
  }

  return <article className="medicine-item">
    <h3>{invitation.items.map(item => item.medicineName).join(', ')}</h3>
    <p>{invitation.distanceKm.toFixed(1)} km away
      {invitation.status === 'OPEN' && ' · Reply by ' + pickupTime(invitation.expiresAt)}
      {invitation.status === 'RESERVED' && invitation.holdUntil && ' · Hold until ' + pickupTime(invitation.holdUntil)}</p>
    {invitation.patientName && <p>{invitation.patientName}
      {invitation.patientPhone && <> · <a href={'tel:' + invitation.patientPhone}>{invitation.patientPhone}</a></>}</p>}
    {error && <p role="alert" className="auth-alert">{error}</p>}
    {notice && <p role="status">{notice}</p>}
    {invitation.hasPrescription && <PrescriptionPhoto id={invitation.id} disabled={disabled || busy} />}
    {invitation.status === 'OPEN' ? <form onSubmit={event => void reply(event)}>
      <fieldset disabled={disabled || busy}>
        <legend>{invitation.reply.length ? 'Update your reply' : 'Reply to request'}</legend>
        <p>Enter zero for an unavailable medicine. For a partial reply, enter the quantity you can supply.</p>
        {invitation.items.map(item => <ReplyRow key={item.medicineId} item={item} invitation={invitation} disabled={disabled || busy} />)}
        <button type="submit">Send pharmacy reply</button>
      </fieldset>
    </form> : <>
      <ul>{invitation.reply.filter(item => item.quantity > 0).map(item => <li key={item.requestedId}>
        {item.offeredName} · {item.quantity} held
      </li>)}</ul>
      {invitation.status === 'RESERVED'
        ? <button type="button" disabled={disabled || busy} onClick={() => void collect()}>Mark picked up</button>
        : <p>Waiting for the patient to confirm collected quantities.</p>}
    </>}
  </article>;
}

export default function UrgentPharmacyInbox({ offline }: { offline: boolean }) {
  const polling = useUrgentPolling(getPharmacyInvitations, offline);
  return <section className="medicine-panel">
    <h2>Urgent requests and pickups</h2>
    {polling.failed && <p role="alert">Unable to refresh the pharmacy inbox.</p>}
    {!polling.failed && polling.items.length === 0 && <p>No active pharmacy requests or pickups.</p>}
    {polling.items.map(invitation => <InvitationCard key={invitation.id} invitation={invitation}
      disabled={offline} update={polling.update} refresh={polling.refresh} />)}
  </section>;
}
