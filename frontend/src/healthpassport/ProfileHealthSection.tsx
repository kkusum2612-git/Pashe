import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { getPassport, isNotFound, savePassport } from './api';
import type { BloodGroup, PassportInput, PassportOwnerView } from './types';
import DonorProfilePage from '../blood/donor/DonorProfilePage';
import './healthPassport.css';

const empty: PassportInput = { bloodGroup: 'UNKNOWN', allergies: '', medicalConditions: '', currentMedicines: '', emergencyContacts: '' };
const groups: BloodGroup[] = ['UNKNOWN', 'A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-'];
const fields = [
  { key: 'allergies', en: 'Allergies', bn: 'অ্যালার্জি', max: 2000 },
  { key: 'medicalConditions', en: 'Medical conditions', bn: 'শারীরিক অসুস্থতা', max: 2000 },
  { key: 'currentMedicines', en: 'Current medicines', bn: 'বর্তমান ওষুধ', max: 2000 },
  { key: 'emergencyContacts', en: 'Emergency contacts', bn: 'জরুরি যোগাযোগ', max: 1000 },
] as const;

function toInput(view: PassportOwnerView): PassportInput {
  const { bloodGroup, allergies, medicalConditions, currentMedicines, emergencyContacts } = view.passport;
  return { bloodGroup, allergies, medicalConditions, currentMedicines, emergencyContacts };
}

type Load = { kind: 'loading' } | { kind: 'error' } | { kind: 'ready'; owner: PassportOwnerView | null };

export default function ProfileHealthSection({ bn = false, offline = false }: { bn?: boolean; offline?: boolean }) {
  const t = (en: string, bangla: string) => bn ? bangla : en;
  const [attempt, setAttempt] = useState(0);
  const [load, setLoad] = useState<Load>({ kind: 'loading' });
  useEffect(() => {
    if (offline) return;
    let active = true;
    getPassport().then(owner => {
      if (active) setLoad({ kind: 'ready', owner });
    }).catch(error => {
      if (active) setLoad(isNotFound(error) ? { kind: 'ready', owner: null } : { kind: 'error' });
    });
    return () => { active = false; };
  }, [attempt, offline]);

  return <section className="hp-panel app-profile-section">
    <h2>{t('Medical information', 'স্বাস্থ্য তথ্য')}</h2>
    <p className="hp-muted">{t('Update your self-reported medical information here. Your blood group is used by Blood Center, and your Health Passport uses this summary.', 'এখানে নিজের স্বাস্থ্য তথ্য পরিবর্তন করুন। ব্লাড সেন্টার রক্তের গ্রুপ এবং হেলথ পাসপোর্ট স্বাস্থ্য তথ্য ব্যবহার করে।')}</p>
    {offline ? <p role="status">{t('Connect to the internet to edit medical information.', 'স্বাস্থ্য তথ্য পরিবর্তন করতে ইন্টারনেটে সংযুক্ত হন।')}</p> :
      load.kind === 'loading' ? <p role="status">{t('Loading medical information…', 'পাসপোর্ট লোড হচ্ছে…')}</p> :
      load.kind === 'error' ? <><p role="alert">{t('Could not load your medical information.', 'পাসপোর্ট লোড করা যায়নি।')}</p><button className="hp-button" onClick={() => { setLoad({ kind: 'loading' }); setAttempt(n => n + 1); }}>{t('Retry', 'আবার চেষ্টা করুন')}</button></> :
      <MedicalEditor key={load.owner?.passport.updatedAt ?? 'new'} initial={load.owner} bn={bn} offline={offline}/>}
  </section>;
}

function MedicalEditor({ initial, bn, offline }: { initial: PassportOwnerView | null; bn: boolean; offline: boolean }) {
  const t = (en: string, bangla: string) => bn ? bangla : en;
  const [form, setForm] = useState<PassportInput>(() => initial ? toInput(initial) : { ...empty });
  const [saved, setSaved] = useState(initial);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');
  const dirty = !saved || JSON.stringify(form) !== JSON.stringify(toInput(saved));

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (offline || busy || !dirty) return;
    setBusy(true); setError(''); setNotice('');
    try {
      const view = await savePassport(form);
      setSaved(view); setForm(toInput(view));
      setNotice(t('Medical information saved.', 'স্বাস্থ্য তথ্য সংরক্ষিত হয়েছে।'));
    } catch { setError(t('Could not save medical information. Please try again.', 'স্বাস্থ্য তথ্য সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।')); }
    finally { setBusy(false); }
  }

  const group = saved?.passport.bloodGroup ?? 'UNKNOWN';
  return <div className="hp-stack">
    <form className="hp-card hp-stack" onSubmit={save}>
      <label>{t('Blood group', 'রক্তের গ্রুপ')}
        <select value={form.bloodGroup} disabled={busy} onChange={e => setForm(f => ({ ...f, bloodGroup: e.target.value as BloodGroup }))}>
          {groups.map(g => <option key={g} value={g}>{g === 'UNKNOWN' ? t('Unknown', 'অজানা') : g}</option>)}
        </select>
      </label>
      {fields.map(field => <label key={field.key}>{t(field.en, field.bn)}
        <textarea rows={3} maxLength={field.max} value={form[field.key]} disabled={busy} onChange={e => setForm(f => ({ ...f, [field.key]: e.target.value }))}/>
      </label>)}
      <p className="hp-muted">{t('Leave unknown information blank. Only include emergency contacts who agree to be shared.', 'অজানা তথ্য খালি রাখুন। অনুমতি দিয়েছেন এমন জরুরি যোগাযোগের তথ্য দিন।')}</p>
      {saved?.passport.bloodGroup === 'UNKNOWN' && <p className="hp-warning">{t('Blood group is unknown. Confirm it before joining or resuming blood donation matching.', 'রক্তের গ্রুপ অজানা। রক্তদানের অনুরোধ পেতে সঠিক গ্রুপ নিশ্চিত করুন।')}</p>}
      {saved?.tokenActive && <p className="hp-warning">{t('Saving changes also updates your active public emergency link.', 'পরিবর্তন সংরক্ষণ করলে সক্রিয় জরুরি লিংকের তথ্যও বদলে যাবে।')}</p>}
      <button type="submit" className="hp-button hp-primary" disabled={busy || !dirty}>{t('Save medical information', 'স্বাস্থ্য তথ্য সংরক্ষণ করুন')}</button>
    </form>
    <a className="hp-button" href="#/auth/health-passport">{t('Manage emergency QR', 'জরুরি কিউআর পরিচালনা করুন')}</a>
    {notice && <p role="status" className="hp-notice">{notice}</p>}
    {error && <p role="alert" className="hp-error">{error}</p>}
    <section className="hp-card hp-stack" id="donor-preferences">
      <h3>{t('Blood donation preferences', 'রক্তদানের পছন্দসমূহ')}</h3>
      {group === 'UNKNOWN'
        ? <p className="hp-muted">{t('Save a known blood group above to manage your optional donor profile.', 'রক্তদাতার প্রোফাইল পরিচালনা করতে উপরে সঠিক রক্তের গ্রুপ সংরক্ষণ করুন।')}</p>
        : <DonorProfilePage key={group} bloodGroup={group} bn={bn} offline={offline || busy} />}
    </section>
  </div>;
}
