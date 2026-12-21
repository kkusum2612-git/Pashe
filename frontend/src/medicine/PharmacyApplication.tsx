
import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError, request } from '../auth/api';
import UrgentPharmacyInbox from './UrgentPharmacyInbox';
import { PharmacyDemoPhone, PharmacyWorkspace } from './PharmacyWorkspace';
import LocationPicker from '../shared/location/LocationPicker';
import type { Coordinates } from '../shared/location/types';

type Status = 'PENDING' | 'APPROVED' | 'REJECTED' | 'SUSPENDED';

interface PharmacyProfile {
  id: string;
  shopName: string;
  ownerName: string;
  phone: string;
  address: string;
  latitude: number;
  longitude: number;
  licenceNumber: string;
  discountPercent: number;
  status: Status;
  reviewReason: string | null;
  phoneVerified: boolean;
  phoneVerificationMode: 'SMS' | 'DEMO' | null;
}

const applicationPath = '/medicine/pharmacies/application';
const adminPath = '/admin/medicine-pharmacies';
const statusLabels = {
  PENDING: 'Pending licence review',
  APPROVED: 'Licence approved',
  REJECTED: 'Application rejected',
  SUSPENDED: 'Suspended',
};

function LicencePhoto({ path, offline }: { path: string; offline: boolean }) {
  const [url, setUrl] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(false);

  useEffect(() => () => { if (url) URL.revokeObjectURL(url); }, [url]);

  async function view() {
    setLoading(true);
    setError(false);
    try {
      setUrl(URL.createObjectURL(await request<Blob>(path, 'GET', undefined, true, 'blob')));
    } catch {
      setError(true);
    } finally {
      setLoading(false);
    }
  }

  return <div>
    {url
      ? <><img src={url} className="medicine-prescription-image" alt="Pharmacy licence" />
        <button type="button" onClick={() => setUrl('')}>Hide licence photo</button></>
      : <button type="button" onClick={() => void view()} disabled={loading || offline}>View licence photo</button>}
    {error && <p role="alert">Unable to open the licence photo.</p>}
  </div>;
}

export default function PharmacyApplication({ offline }: { offline: boolean }) {
  const [profile, setProfile] = useState<PharmacyProfile>();
  const [loaded, setLoaded] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [coordinates, setCoordinates] = useState<Coordinates | null>(null);

  useEffect(() => {
    if (offline) return;
    let active = true;
    request<PharmacyProfile>(applicationPath).then(value => {
      if (active) {
        setProfile(value);
        setCoordinates({ latitude: value.latitude, longitude: value.longitude });
        setLoaded(true);
      }
    }).catch(error => {
      if (!active) return;
      if (error instanceof ApiError && error.status === 404) setLoaded(true);
      else setError('Unable to load your pharmacy application.');
    });
    return () => { active = false; };
  }, [offline]);

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const fields = new FormData(form);
    if (!coordinates) {
      setError('Choose the pharmacy location before saving.');
      return;
    }
    const data = new FormData();
    data.set('profile', new Blob([JSON.stringify({
      shopName: fields.get('shopName'), ownerName: fields.get('ownerName'),
      phone: String(fields.get('phone') ?? '').replace(/[\s-]/g, ''),
      address: fields.get('address'),
      latitude: Number(coordinates.latitude.toFixed(6)), longitude: Number(coordinates.longitude.toFixed(6)),
      licenceNumber: fields.get('licenceNumber'), discountPercent: Number(fields.get('discountPercent')),
    })], { type: 'application/json' }));
    const licence = fields.get('licence');
    if (licence instanceof File && licence.size) data.set('licence', licence);

    setBusy(true);
    setError('');
    setNotice('');
    try {
      const saved = await request<PharmacyProfile>(applicationPath, 'PUT', data);
      setProfile(saved);
      setCoordinates({ latitude: saved.latitude, longitude: saved.longitude });
      const photo = form.elements.namedItem('licence');
      if (photo instanceof HTMLInputElement) photo.value = '';
      setNotice('Pharmacy application saved.');
    } catch {
      setError('Unable to save the application. Check the details and upload a matching JPEG or PNG licence photo.');
    } finally {
      setBusy(false);
    }
  }

  return <><section className="medicine-panel">
    <h2>Pharmacy registration</h2>
    {error && <p role="alert" className="auth-alert">{error}</p>}
    {notice && <p role="status">{notice}</p>}
    {profile && (
      <div>
        <p><strong>{statusLabels[profile.status]}</strong></p>
        {profile.reviewReason && <p>{profile.reviewReason}</p>}
        <p>{profile.phoneVerificationMode === 'DEMO' ? 'Phone verified for this academic demo'
          : profile.phoneVerified ? 'Phone verified' : 'Phone verification pending'}</p>
        {!profile.phoneVerified && profile.status !== 'SUSPENDED' && (
          <PharmacyDemoPhone offline={offline} onVerified={() => setProfile({
            ...profile, phoneVerified: true, phoneVerificationMode: 'DEMO',
          })} />
        )}
        <LicencePhoto path={applicationPath + '/licence'} offline={offline} />
      </div>
    )}
    {loaded && profile?.status !== 'SUSPENDED' && <form onSubmit={event => void save(event)}>
      <fieldset disabled={offline || busy}>
        <div className="medicine-fields">
          <label className="auth-field">Pharmacy name
            <input name="shopName" maxLength={120} defaultValue={profile?.shopName} required />
          </label>
          <label className="auth-field">Owner name
            <input name="ownerName" maxLength={120} defaultValue={profile?.ownerName} required />
          </label>
          <label className="auth-field">Contact number
            <input name="phone" type="tel" maxLength={20} defaultValue={profile?.phone} required />
          </label>
          <label className="auth-field">Address
            <input name="address" maxLength={300} defaultValue={profile?.address} required />
          </label>
        </div>
        <LocationPicker value={coordinates} onChange={setCoordinates} disabled={offline || busy}
          title="Pharmacy location" description="Place the pin at the pharmacy entrance." />
        <div className="medicine-fields">
          <label className="auth-field">Drug licence number
            <input name="licenceNumber" maxLength={100} defaultValue={profile?.licenceNumber} required />
          </label>
          <label className="auth-field">Shop discount (%)
            <input name="discountPercent" type="number" min="0" max="100" step="0.01"
              defaultValue={profile?.discountPercent ?? 0} required />
          </label>
        </div>
        <label className="auth-field">{profile ? 'Replace licence photo' : 'Licence photo'}
          <input name="licence" type="file" accept="image/jpeg,image/png" required={!profile} />
        </label>
        <button className="auth-primary" type="submit">Save pharmacy application</button>
      </fieldset>
    </form>}
  </section>
  {profile?.status === 'APPROVED' && <PharmacyWorkspace offline={offline} />}
  {profile?.status === 'APPROVED' && profile.phoneVerified && <UrgentPharmacyInbox offline={offline} />}
  </>;
}

export function PharmacyReview({ offline }: { offline: boolean }) {
  const [filter, setFilter] = useState<Status>('PENDING');
  const [profiles, setProfiles] = useState<PharmacyProfile[]>([]);
  const [busy, setBusy] = useState(false);
  const [loadedFilter, setLoadedFilter] = useState<Status>();
  const [revision, setRevision] = useState(0);
  const [error, setError] = useState('');

  useEffect(() => {
    if (offline) return;
    let active = true;
    request<PharmacyProfile[]>(adminPath + '?status=' + filter).then(items => {
      if (active) { setProfiles(items); setLoadedFilter(filter); }
    }).catch(() => { if (active) setError('Unable to load pharmacy applications.'); });
    return () => { active = false; };
  }, [offline, filter, revision]);

  async function review(event: FormEvent<HTMLFormElement>, profile: PharmacyProfile) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    setBusy(true);
    setError('');
    try {
      await request<void>(adminPath + '/' + profile.id + '/review', 'POST', {
        status: data.get('status'), reason: String(data.get('reason') ?? '').trim(),
      });
      setRevision(previous => previous + 1);
    } catch {
      setError('Unable to record the decision. Rejection and suspension need a reason.');
    } finally {
      setBusy(false);
    }
  }

  return <section className="medicine-panel">
    <h2>Pharmacy licence review</h2>
    <label className="auth-field">Application status
      <select value={filter} onChange={event => setFilter(event.target.value as Status)} disabled={offline || busy}>
        {Object.entries(statusLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
      </select>
    </label>
    {error && <p role="alert">{error}</p>}
    {loadedFilter === filter && profiles.length === 0 && <p>No applications in this status.</p>}
    {loadedFilter === filter && profiles.map(profile => <article className="medicine-item" key={profile.id}>
      <h3>{profile.shopName}</h3>
      <p>{profile.ownerName} · {profile.phone}</p>
      <p>{profile.address} · {profile.latitude}, {profile.longitude}</p>
      <p>Licence {profile.licenceNumber}</p>
      {profile.reviewReason && <p>{profile.reviewReason}</p>}
      <LicencePhoto path={adminPath + '/' + profile.id + '/licence'} offline={offline} />
      {(profile.status === 'PENDING' || profile.status === 'APPROVED') && (
        <form onSubmit={event => void review(event, profile)}>
          <fieldset disabled={offline || busy}>
            <label className="auth-field">Decision
              <select name="status" required>
                {profile.status === 'PENDING' ? <><option value="APPROVED">Approve licence</option>
                  <option value="REJECTED">Reject application</option></> : <option value="SUSPENDED">Suspend pharmacy</option>}
              </select>
            </label>
            <label className="auth-field">Reason <input name="reason" maxLength={300} /></label>
            <button type="submit">Save decision</button>
          </fieldset>
        </form>
      )}
    </article>)}
  </section>;
}
