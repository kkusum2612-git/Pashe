import { useEffect, useState } from 'react';
import { getEmergencyPassport } from './api';
import type { HealthPassport } from './types';
import './healthPassport.css';

type Result = { kind: 'loading' | 'unavailable' | 'error' } | { kind: 'ready'; passport: HealthPassport };

export default function EmergencyPassportPage({ token }: { token: string }) {
  const [bn, setBn] = useState(false);
  const [online, setOnline] = useState(navigator.onLine);
  const [attempt, setAttempt] = useState(0);
  const [result, setResult] = useState<Result>({ kind: 'loading' });
  const t = (en: string, bangla: string) => bn ? bangla : en;
  useEffect(() => {
    const offline = () => { setOnline(false); setResult({ kind: 'loading' }); };
    const online = () => { setOnline(true); setAttempt(n => n + 1); };
    const resume = () => { if (document.visibilityState === 'visible') { setResult({ kind: 'loading' }); setAttempt(n => n + 1); } };
    window.addEventListener('offline', offline);
    window.addEventListener('online', online);
    document.addEventListener('visibilitychange', resume);
    return () => { window.removeEventListener('offline', offline); window.removeEventListener('online', online); document.removeEventListener('visibilitychange', resume); };
  }, []);
  useEffect(() => {
    if (!online) return;
    const controller = new AbortController();
    let active = true;
    const timeout = window.setTimeout(() => controller.abort(), 15000);
    getEmergencyPassport(token, controller.signal).then(passport => {
      if (active) setResult(passport ? { kind: 'ready', passport } : { kind: 'unavailable' });
    }).catch(() => { if (active) setResult({ kind: 'error' }); })
      .finally(() => window.clearTimeout(timeout));
    return () => { active = false; controller.abort(); window.clearTimeout(timeout); };
  }, [token, online, attempt]);

  return <main className="hp-emergency" lang={bn ? 'bn' : 'en'}>
    <header className="hp-emergency-header"><strong>Pashe</strong><button className="hp-button" onClick={() => setBn(v => !v)}>{bn ? 'English' : 'বাংলা'}</button></header>
    <section className="hp-card hp-stack">
      <h1>{t('Emergency Health Passport', 'জরুরি হেলথ পাসপোর্ট')}</h1>
      <p className="hp-warning">{t('Self-reported information, not medically verified. Confirm clinical details with medical professionals.', 'নিজের দেওয়া তথ্য, চিকিৎসক দ্বারা যাচাইকৃত নয়। চিকিৎসকের সঙ্গে তথ্য নিশ্চিত করুন।')}</p>
      {!online ? <p role="status">{t('Internet connection required. No offline medical summary is available.', 'ইন্টারনেট সংযোগ প্রয়োজন। অফলাইনে স্বাস্থ্য তথ্য পাওয়া যাবে না।')}</p> :
        result.kind === 'loading' ? <p role="status">{t('Loading emergency summary…', 'জরুরি তথ্য লোড হচ্ছে…')}</p> :
        result.kind === 'unavailable' ? <p role="alert">{t('This emergency link is invalid or no longer available.', 'এই জরুরি লিংকটি ভুল অথবা আর সক্রিয় নেই।')}</p> :
        result.kind === 'error' ? <p role="alert">{t('Could not load the emergency summary. Check your connection.', 'জরুরি তথ্য লোড করা যায়নি। সংযোগ পরীক্ষা করুন।')}</p> :
        result.kind === 'ready' && <>
          <div className="hp-blood"><span>{t('Blood group', 'রক্তের গ্রুপ')}</span><strong>{result.passport.bloodGroup === 'UNKNOWN' ? t('Unknown', 'অজানা') : result.passport.bloodGroup}</strong></div>
          <dl className="hp-details">
            {[
              [t('Allergies', 'অ্যালার্জি'), result.passport.allergies],
              [t('Medical conditions', 'শারীরিক অসুস্থতা'), result.passport.medicalConditions],
              [t('Current medicines', 'বর্তমান ওষুধ'), result.passport.currentMedicines],
              [t('Emergency contacts', 'জরুরি যোগাযোগ'), result.passport.emergencyContacts],
            ].map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value.trim() || t('Not provided', 'তথ্য দেওয়া হয়নি')}</dd></div>)}
          </dl>
          <p className="hp-muted">{t('Last updated:', 'সর্বশেষ হালনাগাদ:')} {new Date(result.passport.updatedAt).toLocaleString(bn ? 'bn-BD' : 'en-GB')}</p>
        </>}
      {online && result.kind !== 'loading' && <button className="hp-button" onClick={() => { setResult({ kind: 'loading' }); setAttempt(n => n + 1); }}>{t('Refresh emergency summary', 'জরুরি তথ্য আবার লোড করুন')}</button>}
    </section>
  </main>;
}
