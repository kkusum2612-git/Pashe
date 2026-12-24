import AppIcon from '../../shared/layout/AppIcon';
import { useEffect, useMemo, useState } from 'react';
import type { FormEvent } from 'react';
import { createBloodRequest, getBloodRequests } from './api';
import type {
  BloodGroup,
  BloodRequest,
  BloodRequestStatus,
  BloodRequestUrgency
} from './types';
import LocationPicker from '../../shared/location/LocationPicker';
import type { Coordinates } from '../../shared/location/types';
import './bloodRequests.css';
import DonationConfirmation from '../donation/DonationConfirmation';
import ContactPanel from '../contact/ContactPanel';

const bloodGroups: BloodGroup[] = [
  'A+', 'A-', 'B+', 'B-',
  'AB+', 'AB-', 'O+', 'O-'
];

function toDateTimeLocal(value: Date) {
  const offset = value.getTimezoneOffset();
  const local = new Date(value.getTime() - offset * 60_000);
  return local.toISOString().slice(0, 16);
}

export default function BloodRequestPage({
  bn = false,
  offline = false
}: {
  bn?: boolean;
  offline?: boolean;
}) {
  const t = (en: string, bangla: string) =>
    bn ? bangla : en;

  const [bloodGroup, setBloodGroup] = useState<BloodGroup>('O+');
  const [requiredUnits, setRequiredUnits] = useState('1');
  const [hospitalName, setHospitalName] = useState('');
  const [hospitalAddress, setHospitalAddress] = useState('');
  const [hospitalLocation, setHospitalLocation] = useState<Coordinates | null>(null);
  const [hospitalLocationLabel, setHospitalLocationLabel] = useState('');
  const [urgency, setUrgency] =
    useState<BloodRequestUrgency>('URGENT');
  const [expiresAt, setExpiresAt] = useState('');

  const [requests, setRequests] = useState<BloodRequest[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [saveFailed, setSaveFailed] = useState(false);
  const [saved, setSaved] = useState(false);
  const [refreshKey, setRefreshKey] = useState(0);
  const [view, setView] = useState<'list' | 'create'>('list');
  const [filter, setFilter] = useState<'active' | 'past'>('active');
  const activeRequests = requests.filter(item => item.status === 'ACTIVE');
  const pastRequests = requests.filter(item => item.status !== 'ACTIVE');
  const visibleRequests = filter === 'active' ? activeRequests : pastRequests;

  const minimumDeadline = useMemo(
    () => toDateTimeLocal(new Date()),
    []
  );

  useEffect(() => {
    let active = true;

    if (offline) {
      return () => {
        active = false;
      };
    }

    const refresh = () => {
      getBloodRequests()
        .then(data => {
          if (!active) return;
          setRequests(data);
          setLoadFailed(false);
        })
        .catch(() => {
          if (active) setLoadFailed(true);
        })
        .finally(() => {
          if (active) setLoading(false);
        });
    };

    refresh();

    const interval = window.setInterval(refresh, 15000);

    return () => {
      active = false;
      window.clearInterval(interval);
    };
  }, [offline, refreshKey]);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    if (busy || offline || !hospitalLocation || !hospitalName.trim() || !requiredUnits.trim() || !Number.isInteger(Number(requiredUnits)) || Number(requiredUnits) < 1) return;

    const deadline = new Date(expiresAt);

    if (
      Number.isNaN(deadline.getTime()) ||
      deadline.getTime() <= Date.now()
    ) {
      setSaveFailed(true);
      setSaved(false);
      return;
    }

    setBusy(true);
    setSaveFailed(false);
    setSaved(false);

    try {
      const created = await createBloodRequest({
        bloodGroup,
        requiredUnits: Number(requiredUnits),
        hospitalName: hospitalName.trim(),
        hospitalAddress: hospitalAddress.trim() || null,
        hospitalLatitude: hospitalLocation.latitude,
        hospitalLongitude: hospitalLocation.longitude,
        urgency,
        expiresAt: deadline.toISOString()
      });

      setRequests(previous => [created, ...previous]);
      setBloodGroup('O+');
      setRequiredUnits('1');
      setHospitalName('');
      setHospitalAddress('');
      setHospitalLocation(null);
      setHospitalLocationLabel('');
      setUrgency('URGENT');
      setExpiresAt('');
      setSaved(true);
      setFilter('active');
      setView('list');
    } catch {
      setSaveFailed(true);
    } finally {
      setBusy(false);
    }
  }

  function formatDate(value: string) {
    return new Date(value).toLocaleString(
      bn ? 'bn-BD' : 'en-BD',
      {
        year: 'numeric',
        month: 'short',
        day: 'numeric',
        hour: 'numeric',
        minute: '2-digit'
      }
    );
  }

  function statusLabel(status: BloodRequestStatus) {
    switch (status) {
      case 'FULFILLED':
        return t('Fulfilled', 'সম্পন্ন');
      case 'EXPIRED':
        return t('Expired', 'মেয়াদোত্তীর্ণ');
      default:
        return t('Active', 'সক্রিয়');
    }
  }

  function urgencyLabel(level: BloodRequestUrgency) {
    switch (level) {
      case 'CRITICAL':
        return t('Critical', 'অতি জরুরি');
      case 'NORMAL':
        return t('Normal', 'সাধারণ');
      default:
        return t('Urgent', 'জরুরি');
    }
  }

  return (
    <div className="blood-requests">
      <section className="blood-requests-hero">
        <div>
          <h2>{view === 'list' ? t('My blood requests', 'আমার রক্তের অনুরোধ') : t('Create a blood request', 'নতুন রক্তের অনুরোধ')}</h2>
          {view === 'create' && <p>{t('Fill in the details so nearby donors can respond.', 'কাছের রক্তদাতাদের সাড়া দেওয়ার জন্য তথ্য পূরণ করুন।')}</p>}
        </div>
        <div className="blood-requests-toolbar">
          {view === 'list' ? <>
            <button type="button" className="blood-requests-refresh" disabled={offline} onClick={() => setRefreshKey(value => value + 1)}>
              <AppIcon name="refresh" size={18} /> <span>{t('Refresh', 'রিফ্রেশ')}</span>
            </button>
            <button type="button" className="blood-requests-new" disabled={offline} onClick={() => { setSaved(false); setSaveFailed(false); setView('create'); }}>
              <span aria-hidden="true">+</span> {t('New request', 'নতুন অনুরোধ')}
            </button>
          </> : <button type="button" className="blood-requests-refresh" disabled={busy} onClick={() => setView('list')}>
            {t('Back to requests', 'অনুরোধের তালিকায় ফিরুন')}
          </button>}
        </div>
      </section>

      {saved && view === 'list' && <p className="auth-success" role="status">
        {t('Blood request created successfully.', 'রক্তের অনুরোধ সফলভাবে তৈরি হয়েছে।')}
      </p>}

      {offline && (
        <p className="auth-alert" role="status">
          {t(
            'You are offline. Connect to create or update requests.',
            'আপনি অফলাইনে আছেন। অনুরোধ তৈরি বা আপডেট করতে ইন্টারনেটে যুক্ত হন।'
          )}
        </p>
      )}

      <div className="blood-requests-layout">
        {view === 'create' ? <section className="blood-requests-panel blood-requests-create-panel" aria-label={t('Request details', 'অনুরোধের বিবরণ')}>
          {saveFailed && (
            <p className="auth-alert" role="alert">
              {t(
                'Could not create the request. Please review the information and try again.',
                'অনুরোধ তৈরি করা যায়নি। তথ্য যাচাই করে আবার চেষ্টা করুন।'
              )}
            </p>
          )}

          <form onSubmit={submit}>
            <fieldset
              disabled={busy || offline}
              className="blood-requests-fieldset"
            >
              <div className="blood-requests-form-grid">
                <label className="auth-field">
                  <span>{t('Blood group', 'রক্তের গ্রুপ')}</span>
                  <select
                    value={bloodGroup}
                    onChange={event =>
                      setBloodGroup(event.target.value as BloodGroup)
                    }
                    required
                  >
                    {bloodGroups.map(group => (
                      <option key={group} value={group}>
                        {group}
                      </option>
                    ))}
                  </select>
                </label>

                <label className="auth-field">
                  <span>{t('Required units', 'প্রয়োজনীয় ইউনিট')}</span>
                  <input
                    type="number"
                    min={1}
                    step={1}
                    value={requiredUnits}
                    onChange={event =>
                      setRequiredUnits(event.target.value)
                    }
                    required
                  />
                </label>

                <label className="auth-field blood-request-span-2">
                  <span>{t('Hospital name', 'হাসপাতালের নাম')}</span>
                  <input
                    value={hospitalName}
                    onChange={event => setHospitalName(event.target.value)}
                    maxLength={200}
                    placeholder={t(
                      'Dhaka Medical College Hospital',
                      'ঢাকা মেডিকেল কলেজ হাসপাতাল'
                    )}
                    required
                  />
                </label>

                <label className="auth-field">
                  <span>{t('Urgency', 'জরুরি অবস্থা')}</span>
                  <select
                    value={urgency}
                    onChange={event =>
                      setUrgency(event.target.value as BloodRequestUrgency)
                    }
                  >
                    <option value="NORMAL">
                      {t('Normal', 'সাধারণ')}
                    </option>
                    <option value="URGENT">
                      {t('Urgent', 'জরুরি')}
                    </option>
                    <option value="CRITICAL">
                      {t('Critical', 'অতি জরুরি')}
                    </option>
                  </select>
                </label>

                <label className="auth-field">
                  <span>{t('Needed before', 'প্রয়োজনের শেষ সময়')}</span>
                  <input
                    type="datetime-local"
                    value={expiresAt}
                    min={minimumDeadline}
                    onChange={event => setExpiresAt(event.target.value)}
                    required
                  />
                </label>
              </div>

              <div className="location-field-wide">
                <LocationPicker
                  bn={bn}
                  disabled={busy || offline}
                  value={hospitalLocation}
                  selectedLabel={hospitalLocationLabel}
                  title={t('Hospital location', 'হাসপাতালের অবস্থান')}
                  description={t('Use your current location only if you are at the hospital.', 'হাসপাতালে থাকলেই বর্তমান অবস্থান ব্যবহার করুন।')}
                  onChange={(next, label) => {
                    setHospitalLocation(next);
                    setHospitalLocationLabel(label || '');
                    if (label) setHospitalName(previous => !previous.trim() || previous === hospitalLocationLabel.slice(0, 200) ? label.slice(0, 200) : previous);
                  }}
                />
              </div>
              <label className="auth-field blood-request-address">
                <span>{t('Detailed hospital address (optional)', 'হাসপাতালের বিস্তারিত ঠিকানা (ঐচ্ছিক)')}</span>
                <textarea
                  value={hospitalAddress}
                  onChange={event => setHospitalAddress(event.target.value)}
                  maxLength={500}
                  rows={3}
                  placeholder={t(
                    'Area, road, building, floor, ward or room number',
                    'এলাকা, সড়ক, ভবন, তলা, ওয়ার্ড বা কক্ষ নম্বর'
                  )}
                />
                <small className="auth-hint">{t(
                  'Add directions to help donors find the right place. Do not include private patient information.',
                  'দাতাদের সঠিক স্থানে পৌঁছাতে নির্দেশনা দিন। রোগীর ব্যক্তিগত তথ্য লিখবেন না।'
                )}</small>
              </label>
              <div className="blood-requests-actions">
                <button
                  className="auth-primary"
                  type="submit"
                  disabled={
                    busy ||
                    offline ||
                    !hospitalName.trim() ||
                    !hospitalLocation ||
                    !expiresAt ||
                    !requiredUnits.trim() || !Number.isInteger(Number(requiredUnits)) || Number(requiredUnits) < 1
                  }
                >
                  {busy
                    ? t('Creating...', 'তৈরি হচ্ছে...')
                    : t('Create blood request', 'রক্তের অনুরোধ তৈরি করুন')}
                </button>
              </div>
            </fieldset>
          </form>
        </section> : <section className="blood-requests-panel" aria-label={t('Request list', 'অনুরোধের তালিকা')}>
          <div className="blood-requests-filters" role="group" aria-label={t('Filter requests', 'অনুরোধ বাছাই করুন')}>
            <button type="button" aria-pressed={filter === 'active'} onClick={() => setFilter('active')}>
              {t('Active requests', 'সক্রিয় অনুরোধ')} <span>{activeRequests.length}</span>
            </button>
            <button type="button" aria-pressed={filter === 'past'} onClick={() => setFilter('past')}>
              {t('Past requests', 'আগের অনুরোধ')} <span>{pastRequests.length}</span>
            </button>
          </div>

          {loading && !offline && (
            <p role="status">
              {t('Loading requests...', 'অনুরোধ লোড হচ্ছে...')}
            </p>
          )}

          {loadFailed && (
            <p className="auth-alert" role="alert">
              {t(
                'Unable to refresh requests right now. Showing the latest available data.',
                'এই মুহূর্তে অনুরোধ রিফ্রেশ করা যাচ্ছে না। সর্বশেষ উপলব্ধ তথ্য দেখানো হচ্ছে।'
              )}
            </p>
          )}

          {!loading && visibleRequests.length === 0 && !loadFailed && !offline && (
            <div className="blood-requests-empty">
              <h4>{requests.length === 0 && filter === 'active'
                ? t('No requests yet', 'এখনো কোনো অনুরোধ নেই')
                : filter === 'active' ? t('No active requests', 'কোনো সক্রিয় অনুরোধ নেই') : t('No past requests', 'আগের কোনো অনুরোধ নেই')}</h4>
              <p>{filter === 'active'
                ? t('Create a blood request to begin tracking donor responses.', 'দাতাদের সাড়া দেখতে নতুন রক্তের অনুরোধ তৈরি করুন।')
                : t('Fulfilled and expired requests will appear here.', 'সম্পন্ন ও মেয়াদোত্তীর্ণ অনুরোধ এখানে দেখা যাবে।')}</p>
              {filter === 'active' && pastRequests.length > 0 && <button type="button" className="blood-empty-history" onClick={() => setFilter('past')}>{t('View past requests', 'আগের অনুরোধ দেখুন')}</button>}
            </div>
          )}

          {filter === 'past' && visibleRequests.length > 0 ? (
            <table role="table" className="blood-history-table" aria-label={t('Past blood requests', 'আগের রক্তের অনুরোধ')}>
              <thead role="rowgroup">
                <tr role="row">
                  <th role="columnheader" scope="col">{t('Hospital', 'হাসপাতাল')}</th>
                  <th role="columnheader" scope="col">{t('Blood group', 'রক্তের গ্রুপ')}</th>
                  <th role="columnheader" scope="col">{t('Status / urgency', 'অবস্থা / জরুরি অবস্থা')}</th>
                  <th role="columnheader" scope="col">{t('Accepted donors', 'সম্মত দাতা')}</th>
                  <th role="columnheader" scope="col">{t('Confirmed / required units', 'নিশ্চিত / প্রয়োজনীয় ইউনিট')}</th>
                  <th role="columnheader" scope="col">{t('Needed before', 'শেষ সময়')}</th>
                </tr>
              </thead>
              <tbody role="rowgroup">{visibleRequests.map(item => (
                <tr role="row" key={item.id}>
                  <td role="cell"><strong>{item.hospitalName}</strong>{item.hospitalAddress && <p className="blood-request-address-summary">{item.hospitalAddress}</p>}</td>
                  <td role="cell"><span className="blood-history-mobile-label" aria-hidden="true">{t('Blood group', 'রক্তের গ্রুপ')}</span><span className="blood-request-blood-group">{item.bloodGroup}</span></td>
                  <td role="cell"><span className="blood-history-mobile-label" aria-hidden="true">{t('Status / urgency', 'অবস্থা / জরুরি অবস্থা')}</span>
                    <div className="blood-request-badges">
                      <span className={`blood-request-badge status-${item.status.toLowerCase()}`}>{statusLabel(item.status)}</span>
                      <span className={`blood-request-badge urgency-${item.urgency.toLowerCase()}`}>{urgencyLabel(item.urgency)}</span>
                    </div>
                  </td>
                  <td role="cell"><span className="blood-history-mobile-label" aria-hidden="true">{t('Accepted donors', 'সম্মত দাতা')}</span>{item.acceptedDonorsCount}</td>
                  <td role="cell"><span className="blood-history-mobile-label" aria-hidden="true">{t('Confirmed / required units', 'নিশ্চিত / প্রয়োজনীয় ইউনিট')}</span>{item.confirmedUnits} / {item.requiredUnits}</td>
                  <td role="cell"><span className="blood-history-mobile-label" aria-hidden="true">{t('Needed before', 'শেষ সময়')}</span>{formatDate(item.expiresAt)}</td>
                </tr>
              ))}</tbody>
            </table>
          ) : <div className="blood-requests-list">
            {visibleRequests.map(item => (
              <article className="blood-request-card" key={item.id}>
                <div className="blood-request-card-top">
                  <div className="blood-request-blood-group">
                    {item.bloodGroup}
                  </div>

                  <div className="blood-request-badges">
                    <span className={`blood-request-badge status-${item.status.toLowerCase()}`}>
                      {statusLabel(item.status)}
                    </span>
                    <span className={`blood-request-badge urgency-${item.urgency.toLowerCase()}`}>
                      {urgencyLabel(item.urgency)}
                    </span>
                  </div>
                </div>

                <h4>{item.hospitalName}</h4>
                {item.hospitalAddress && (
                  <p className="blood-request-address-summary">
                    <strong>{t('Detailed address', 'বিস্তারিত ঠিকানা')}:</strong>{' '}
                    {item.hospitalAddress}
                  </p>
                )}

                <div className="blood-request-meta">
                  <p>
                    <strong>{t('Needed before', 'শেষ সময়')}:</strong>{' '}
                    {formatDate(item.expiresAt)}
                  </p>
                  <p>
                    <strong>{t('Required units', 'প্রয়োজনীয় ইউনিট')}:</strong>{' '}
                    {item.requiredUnits}
                  </p>
                </div>

                <div className="blood-request-counts">
                  <div className="blood-request-stat">
                    <span>{t('Accepted donors', 'সম্মত দাতা')}</span>
                    <strong>{item.acceptedDonorsCount}</strong>
                  </div>

                  <div className="blood-request-stat">
                    <span>{t('Confirmed units', 'নিশ্চিত ইউনিট')}</span>
                    <strong>
                      {item.confirmedUnits} / {item.requiredUnits}
                    </strong>
                  </div>
                </div>

                <div className="blood-request-progress-block">
                  <div className="blood-request-progress-label">
                    <span>{t('Collection progress', 'সংগ্রহের অগ্রগতি')}</span>
                    <strong>
                      {Math.min(item.confirmedUnits, item.requiredUnits)} / {item.requiredUnits}
                    </strong>
                  </div>

                  <progress
                    className="blood-request-progress"
                    max={Math.max(1, item.requiredUnits)}
                    value={Math.min(
                      item.requiredUnits,
                      Math.max(0, item.confirmedUnits)
                    )}
                    aria-label={t(
                      'Confirmed blood units',
                      'নিশ্চিত রক্তের ইউনিট'
                    )}
                  />
                </div>
                {item.status === 'ACTIVE' && <ContactPanel role="requester" requestId={item.id} bn={bn} offline={offline || loadFailed} expiresAt={item.expiresAt} refreshKey={item.confirmedUnits} />}
                {item.status === 'ACTIVE' && item.acceptedDonorsCount > item.confirmedUnits && (
                  <DonationConfirmation requestId={item.id} bn={bn} offline={offline} onConfirmed={updated => {
                    setRequests(previous => previous.map(row => row.id === updated.id ? updated : row));
                    setRefreshKey(value => value + 1);
                    if (updated.status === 'FULFILLED') setFilter('past');
                  }} />
                )}
              </article>
            ))}
          </div>}
        </section>}
      </div>
    </div>
  );
}