import { useState } from 'react';
import { issueDonationCode } from './api';
import './donation.css';

export default function DonationCodePanel({ requestId, bn = false, offline = false }: {
  requestId: string; bn?: boolean; offline?: boolean;
}) {
  const t = (en: string, bangla: string) => bn ? bangla : en;
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [failed, setFailed] = useState(false);
  const [copied, setCopied] = useState(false);
  async function reveal() {
    if (busy || offline) return;
    setBusy(true); setFailed(false);
    try { setCode((await issueDonationCode(requestId)).code); }
    catch { setFailed(true); }
    finally { setBusy(false); }
  }
  async function copy() {
    try { await navigator.clipboard.writeText(code); setCopied(true); }
    catch { setCopied(false); }
  }
  return <div className="blood-donation-box">
    <p className="auth-hint">{t('Share this code only with the requester after the hospital confirms collection.', 'হাসপাতাল রক্ত সংগ্রহ নিশ্চিত করার পর শুধু অনুরোধকারীকে কোডটি দিন।')}</p>
    {!code && <button className="blood-donation-button" type="button" disabled={offline || busy} onClick={() => { void reveal(); }}>{busy ? t('Loading…', 'লোড হচ্ছে…') : t('Show donation code', 'রক্তদান কোড দেখুন')}</button>}
    {code && <><label>{t('Donation code', 'রক্তদান কোড')}<input className="blood-donation-code" readOnly value={code} onFocus={e => e.currentTarget.select()} /></label>
      <button className="blood-donation-button" type="button" onClick={() => { void copy(); }}>{copied ? t('Copied', 'কপি হয়েছে') : t('Copy code', 'কোড কপি করুন')}</button></>}
    {failed && <p role="alert" className="auth-alert">{t('Unable to retrieve code. The request may have closed. Try refreshing.', 'কোড পাওয়া যায়নি। অনুরোধ বন্ধ হয়ে থাকতে পারে। আবার চেষ্টা করুন।')}</p>}
  </div>;
}
