import { useEffect, useState } from 'react';
import { toDataURL } from 'qrcode';
import { getPassport, isNotFound, issuePassportToken, revokePassportToken } from './api';
import type { PassportOwnerView } from './types';
import './healthPassport.css';

type Load = { kind: 'loading' } | { kind: 'error' } | { kind: 'ready'; owner: PassportOwnerView | null };

export default function HealthPassportPage({ bn = false, offline = false }: { bn?: boolean; offline?: boolean }) {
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

  return <section className="hp-panel">
    <h2>{t('Emergency Health Passport', 'জরুরি হেলথ পাসপোর্ট')}</h2>
    <p className="hp-muted">{t('Keep a self-reported medical summary for emergencies. This is not a medically verified record.', 'জরুরি অবস্থার জন্য নিজের স্বাস্থ্য তথ্য রাখুন। এই তথ্য চিকিৎসক দ্বারা যাচাই করা নয়।')}</p>
    {offline ? <p role="status">{t('Connect to the internet to manage your passport.', 'পাসপোর্ট পরিচালনা করতে ইন্টারনেটে সংযুক্ত হন।')}</p> :
      load.kind === 'loading' ? <p role="status">{t('Loading passport…', 'পাসপোর্ট লোড হচ্ছে…')}</p> :
      load.kind === 'error' ? <><p role="alert">{t('Could not load your passport.', 'পাসপোর্ট লোড করা যায়নি।')}</p><button className="hp-button" onClick={() => { setLoad({ kind: 'loading' }); setAttempt(n => n + 1); }}>{t('Retry', 'আবার চেষ্টা করুন')}</button></> :
      load.owner ? <PassportAccess key={load.owner.passport.updatedAt + (load.owner.token ?? String(load.owner.tokenActive))} initial={load.owner} bn={bn}/> :
      <div className="hp-card hp-stack"><p>{t('Add medical information in My Profile before creating an emergency QR.', 'জরুরি কিউআর তৈরি করতে আগে প্রোফাইলে স্বাস্থ্য তথ্য যোগ করুন।')}</p><a className="hp-button hp-primary" href="#/auth/profile">{t('Open My Profile', 'আমার প্রোফাইল খুলুন')}</a></div>}
  </section>;
}

function PassportAccess({ initial, bn }: { initial: PassportOwnerView; bn: boolean }) {
  const t = (en: string, bangla: string) => bn ? bangla : en;
  const [saved, setSaved] = useState(initial);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [error, setError] = useState('');
  const [consent, setConsent] = useState(false);
  const link = saved.tokenActive && saved.token
    ? `${window.location.origin}${window.location.pathname}#/emergency-passport/${saved.token}` : '';
  const [qrResult, setQrResult] = useState<{ link: string; data: string } | null>(null);
  const qr = qrResult?.link === link ? qrResult.data : '';
  const qrFailed = !!link && qrResult?.link === link && !qr;
  useEffect(() => {
    if (!link) return;
    let active = true;
    toDataURL(link, { width: 320, margin: 4, errorCorrectionLevel: 'M' })
      .then(data => { if (active) setQrResult({ link, data }); })
      .catch(() => { if (active) setQrResult({ link, data: '' }); });
    return () => { active = false; };
  }, [link]);

  async function issue() {
    if (!consent || busy) return;
    setBusy(true); setError(''); setNotice('');
    try {
      const { token } = await issuePassportToken();
      setSaved(current => ({ ...current, tokenActive: true, token }));
      setConsent(false);
      setNotice(t('Emergency link created.', 'জরুরি লিংক তৈরি হয়েছে।'));
    } catch { setError(t('Could not generate a link. Refresh to check its status before trying again.', 'লিংক তৈরি করা যায়নি। আবার চেষ্টা করার আগে রিফ্রেশ করুন।')); }
    finally { setBusy(false); }
  }

  async function revoke() {
    setBusy(true); setError(''); setNotice('');
    try {
      await revokePassportToken();
      setSaved(current => ({ ...current, tokenActive: false, token: null }));
      setConsent(false);
      setNotice(t('Emergency link revoked.', 'জরুরি লিংক বাতিল হয়েছে।'));
    } catch { setError(t('Could not revoke the link. Refresh to check its status.', 'লিংক বাতিল করা যায়নি। রিফ্রেশ করুন।')); }
    finally { setBusy(false); }
  }

  const passport = saved.passport;
  const fields = [
    [t('Blood group', 'রক্তের গ্রুপ'), passport.bloodGroup === 'UNKNOWN' ? t('Unknown', 'অজানা') : passport.bloodGroup],
    [t('Allergies', 'অ্যালার্জি'), passport.allergies],
    [t('Medical conditions', 'শারীরিক অসুস্থতা'), passport.medicalConditions],
    [t('Current medicines', 'বর্তমান ওষুধ'), passport.currentMedicines],
    [t('Emergency contacts', 'জরুরি যোগাযোগ'), passport.emergencyContacts],
  ];
  return <div className="hp-stack">
    <section className="hp-card hp-stack">
      <h3>{t('Medical summary', 'স্বাস্থ্য তথ্যের সারাংশ')}</h3>
      <dl className="hp-details">{fields.map(([label, value]) => <div key={label}>
        <dt>{label}</dt><dd>{value || t('Not provided', 'দেওয়া হয়নি')}</dd>
      </div>)}</dl>
      <a href="#/auth/profile" className="hp-button">{t('Edit in My Profile', 'আমার প্রোফাইলে পরিবর্তন করুন')}</a>
    </section>
    <section className="hp-card hp-stack">
      <h3>{t('Emergency QR access', 'জরুরি কিউআর অ্যাক্সেস')}</h3>
      <p>{saved.tokenActive ? t('Link status: active', 'লিংকের অবস্থা: সক্রিয়') : t('Link status: inactive', 'লিংকের অবস্থা: নিষ্ক্রিয়')}</p>
      <p className="hp-warning">{t('Anyone with the QR or link can read every saved field until you revoke it. Revocation cannot erase copies already made.', 'কিউআর বা লিংক আছে এমন যে কেউ বাতিল করার আগ পর্যন্ত সংরক্ষিত তথ্য দেখতে পারবেন। পূর্বের কপি মুছে যাবে না।')}</p>
      {saved.tokenActive && <p className="hp-muted">{t('Generating a new QR invalidates the previous link.', 'নতুন কিউআর পুরোনো লিংক বাতিল করবে।')}</p>}
      {saved.tokenActive && !saved.token && <p className="hp-warning">{t('Your previous link is active but cannot be recovered. Regenerate once to make the QR available here after reload.', 'আগের লিংক সক্রিয় কিন্তু পুনরুদ্ধার করা যায় না। পুনরায় কিউআর তৈরি করুন যাতে রিলোডের পরেও দেখা যায়।')}</p>}
      <label className="hp-consent"><input type="checkbox" checked={consent} disabled={busy} onChange={e => setConsent(e.target.checked)}/>{t('I agree to share this emergency summary with anyone holding the link.', 'লিংকধারী যে কারও সঙ্গে এই জরুরি তথ্য শেয়ার করতে সম্মত আছি।')}</label>
      <div className="hp-actions">
        <button className="hp-button hp-primary" disabled={busy || !consent} onClick={issue}>{saved.tokenActive ? t('Regenerate QR', 'নতুন কিউআর তৈরি করুন') : t('Generate QR', 'কিউআর তৈরি করুন')}</button>
        {saved.tokenActive && <button className="hp-button hp-danger" disabled={busy} onClick={revoke}>{t('Revoke link', 'লিংক বাতিল করুন')}</button>}
      </div>
      {link && <div className="hp-stack hp-qr">
        {qrFailed && <p role="alert">{t('QR rendering failed. Use the emergency link below.', 'কিউআর তৈরি করা যায়নি। নিচের লিংকটি ব্যবহার করুন।')}</p>}
        {qr && <><img src={qr} width={240} height={240} alt={t('Emergency Health Passport QR code', 'জরুরি হেলথ পাসপোর্ট কিউআর কোড')}/><a className="hp-button" href={qr} download="pashe-emergency-qr.png">{t('Download QR', 'কিউআর ডাউনলোড করুন')}</a></>}
        <label>{t('Emergency link', 'জরুরি লিংক')}<input value={link} readOnly onFocus={e => e.currentTarget.select()}/></label>
        <div className="hp-actions"><button className="hp-button" onClick={async () => {
          try { await navigator.clipboard.writeText(link); setNotice(t('Link copied.', 'লিংক কপি হয়েছে।')); }
          catch { setError(t('Select and copy the link manually.', 'লিংক নির্বাচন করে কপি করুন।')); }
        }}>{t('Copy link', 'লিংক কপি করুন')}</button><a className="hp-button" href={link} target="_blank" rel="noopener noreferrer">{t('Preview emergency view', 'জরুরি তথ্য দেখুন')}</a></div>
      </div>}
    </section>
    {busy && <p role="status">{t('Working…', 'কাজ চলছে…')}</p>}
    {notice && <p role="status" className="hp-notice">{notice}</p>}
    {error && <p role="alert" className="hp-error">{error}</p>}
  </div>;
}
