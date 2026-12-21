import { useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError } from '../../auth/api';
import type { BloodRequest } from '../request/types';
import { confirmDonation } from './api';
import './donation.css';

export default function DonationConfirmation({ requestId, bn = false, offline = false, onConfirmed }: {
  requestId: string; bn?: boolean; offline?: boolean; onConfirmed: (updated: BloodRequest) => void;
}) {
  const t = (en: string, bangla: string) => bn ? bangla : en;
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [failed, setFailed] = useState(false);
  const valid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(code.trim());
  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (busy || offline || !valid) return;
    setBusy(true); setMessage(''); setFailed(false);
    try {
      const updated = await confirmDonation(requestId, code.trim());
      setCode(''); setMessage(t('Donation confirmed. Progress updated.', 'রক্তদান নিশ্চিত হয়েছে। অগ্রগতি আপডেট হয়েছে।'));
      onConfirmed(updated);
    } catch (error) {
      setFailed(true);
      setMessage(error instanceof ApiError && error.status === 404
        ? t('Code not found for this request.', 'এই অনুরোধের জন্য কোড পাওয়া যায়নি।')
        : error instanceof ApiError && error.status === 409
          ? t('Request closed, full, or donor has a recent confirmed donation.', 'অনুরোধ বন্ধ, পূর্ণ অথবা দাতার সাম্প্রতিক রক্তদান রয়েছে।')
          : t('Confirmation failed. You can safely retry.', 'নিশ্চিত করা যায়নি। নিরাপদে আবার চেষ্টা করুন।'));
    } finally { setBusy(false); }
  }
  return <form className="blood-donation-box" onSubmit={submit}>
    <strong>{t('Confirm collected blood', 'সংগৃহীত রক্ত নিশ্চিত করুন')}</strong>
    <p className="auth-hint">{t('Confirm only after the hospital has collected the unit. Ask the donor for their code.', 'হাসপাতাল রক্ত সংগ্রহ করার পর দাতার কোড নিয়ে নিশ্চিত করুন।')}</p>
    <label>{t('Donation confirmation code', 'রক্তদান নিশ্চিতকরণ কোড')}
      <input value={code} onChange={e => setCode(e.target.value)} autoComplete="off" spellCheck={false} maxLength={40} disabled={busy || offline} required /></label>
    <button className="blood-donation-button" type="submit" disabled={offline || busy || !valid}>{busy ? t('Confirming…', 'নিশ্চিত করা হচ্ছে…') : t('Confirm donation', 'রক্তদান নিশ্চিত করুন')}</button>
    {message && <p role={failed ? 'alert' : 'status'} className={failed ? 'auth-alert' : 'auth-success'}>{message}</p>}
  </form>;
}
