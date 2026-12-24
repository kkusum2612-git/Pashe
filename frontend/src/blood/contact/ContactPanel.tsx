import { useEffect, useState } from 'react';
import { getContacts, setContactConsent } from './api';
import type { ContactPeer, ContactRole, ContactView } from './api';
import './contact.css';

function translate(bn: boolean, en: string, bangla: string) { return bn ? bangla : en; }

function PhoneContact({ peer, bn }: { peer: ContactPeer; bn: boolean }) {
  const [message, setMessage] = useState('');
  const phone = peer.phone;
  if (!phone) return <p className="auth-hint">{translate(bn, 'Phone number not available.', 'ফোন নম্বর পাওয়া যায়নি।')}</p>;
  const dial = phone.replace(/[\s().-]/g, '');
  const canDial = /^\+?\d+$/.test(dial);
  async function copyPhone() {
    try {
      if (!phone) return;
      await navigator.clipboard.writeText(phone);
      setMessage(translate(bn, 'Number copied', 'নম্বর কপি হয়েছে'));
    } catch {
      setMessage(translate(bn, 'Could not copy. Select and copy the number manually.', 'কপি হয়নি। নম্বরটি নিজে নির্বাচন করে কপি করুন।'));
    }
  }
  return <>
    <p className="blood-contact-phone">{phone}</p>
    <div className="blood-contact-actions">
      <button type="button" className="blood-contact-copy" onClick={() => { void copyPhone(); }}>
        {translate(bn, 'Copy number', 'নম্বর কপি করুন')}
      </button>
      {canDial && <a className="blood-contact-call" href={`tel:${dial}`}>{translate(bn, 'Call', 'কল করুন')}</a>}
    </div>
    {message && <p className="auth-hint" role="status">{message}</p>}
  </>;
}

type Props = { requestId: string; role: ContactRole; bn?: boolean; offline?: boolean; refreshKey?: number; expiresAt?: string };

// Unmount the session on offline transition so no previously displayed numbers are retained.
export default function ContactPanel(props: Props) {
  const [expired, setExpired] = useState<string | null>(null);
  useEffect(() => {
    if (!props.expiresAt) return;
    const deadline = props.expiresAt;
    let timer: number;
    function check() {
      const remaining = new Date(deadline).getTime() - Date.now();
      if (remaining > 0) timer = window.setTimeout(check, Math.min(remaining, 2147483647));
      else setExpired(deadline);
    }
    timer = window.setTimeout(check, 0);
    return () => window.clearTimeout(timer);
  }, [props.expiresAt]);
  if (expired !== null && expired === props.expiresAt) return <p className="auth-hint">{translate(!!props.bn,
    'Contact sharing has ended.', 'যোগাযোগ শেয়ার শেষ হয়েছে।')}</p>;
  if (props.offline) return <p className="auth-hint">{translate(!!props.bn,
    'Reconnect to view contact details.', 'যোগাযোগের তথ্য দেখতে সংযোগ করুন।')}</p>;
  return <ContactSession key={`${props.role}:${props.requestId}:${props.refreshKey ?? 0}`} {...props} />;
}

function ContactSession({ requestId, role, bn = false }: Props) {
  const t = (en: string, bangla: string) => translate(bn, en, bangla);
  const [view, setView] = useState<ContactView | null>(null);
  const [error, setError] = useState(false);
  const [saving, setSaving] = useState(false);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    if (saving) return;
    let active = true;
    let fetching = false;
    async function refresh() {
      if (fetching) return;
      fetching = true;
      try {
        const data = await getContacts(role, requestId);
        if (!Array.isArray(data.contacts)) throw new Error('Invalid contact response');
        if (active) { setView(data); setError(false); }
      } catch {
        // Fail closed: do not leave previously retrieved contact data on screen.
        if (active) { setView(null); setError(true); }
      } finally { fetching = false; }
    }
    void refresh();
    const interval = window.setInterval(() => { void refresh(); }, 5000);
    return () => { active = false; window.clearInterval(interval); };
  }, [requestId, role, saving, revision]);

  async function toggleConsent(enabled: boolean) {
    if (saving) return;
    setSaving(true);
    try {
      const updated = await setContactConsent(role, requestId, enabled);
      setView(updated);
      setError(false);
    } catch {
      setView(null);
      setError(true);
    } finally { setSaving(false); }
  }

  return <section className="blood-contact-panel" aria-label={role === 'requester' ? t('Accepted donor contacts', 'সম্মত দাতাদের যোগাযোগ') : t('Requester contact', 'অনুরোধকারীর যোগাযোগ')}>
    <h4>{role === 'requester' ? t('Accepted donor contacts', 'সম্মত দাতাদের যোগাযোগ') : t('Requester contact', 'অনুরোধকারীর যোগাযোগ')}</h4>
    {!view && !error && <p className="auth-hint" role="status">{t('Loading contacts…', 'যোগাযোগ লোড হচ্ছে…')}</p>}
    {error && <p className="auth-hint" role="alert">{t('Contact details unavailable. ', 'যোগাযোগের তথ্য পাওয়া যাচ্ছে না। ')}
      <button type="button" className="blood-contact-copy" onClick={() => setRevision(value => value + 1)}>{t('Retry', 'আবার চেষ্টা করুন')}</button></p>}
    {view && <>
      {view.canShare ? <>
        <label className="blood-contact-consent">
          <input type="checkbox" checked={view.sharingEnabled} disabled={saving}
            onChange={event => { void toggleConsent(event.target.checked); }} />
          <span>{role === 'requester'
            ? t('Share my profile name and phone with accepted donors for this request.', 'এই অনুরোধের সম্মত দাতাদের সাথে আমার প্রোফাইলের নাম ও ফোন শেয়ার করুন।')
            : t('Share my profile name and phone with this requester.', 'এই অনুরোধকারীর সাথে আমার প্রোফাইলের নাম ও ফোন শেয়ার করুন।')}</span>
        </label>
        <p className="auth-hint">{t('Optional. You can stop sharing at any time while the donation is active.', 'ঐচ্ছিক। রক্তদান সক্রিয় থাকা অবস্থায় যেকোনো সময় শেয়ার বন্ধ করতে পারবেন।')}</p>
      </> : <p className="auth-hint">{t('Contact sharing has ended.', 'যোগাযোগ শেয়ার শেষ হয়েছে।')}</p>}
      {role === 'requester' && view.contacts.length === 0 && <p className="auth-hint">{t('No donors have accepted yet.', 'এখনো কোনো দাতা সম্মত হননি।')}</p>}
      <ul className="blood-contact-list">
        {view.contacts.map((peer, index) => <li key={index} className="blood-contact-peer">
          <div className="blood-contact-heading">
            <strong>{(view.canShare && !peer.confirmed && peer.name) || (role === 'requester' ? `${t('Donor', 'দাতা')} ${index + 1}` : t('Requester', 'অনুরোধকারী'))}</strong>
            {role === 'requester' && <span className="blood-contact-status">{peer.confirmed ? t('Confirmed', 'নিশ্চিত') : t('Accepted', 'সম্মত')}</span>}
          </div>
          {!view.canShare || peer.confirmed ? <p className="auth-hint">{t('Contact details are no longer shared.', 'যোগাযোগের তথ্য আর শেয়ার করা হচ্ছে না।')}</p>
            : peer.name ? <PhoneContact key={peer.phone ?? ''} peer={peer} bn={bn} />
            : <p className="auth-hint">{t('Contact details have not been shared.', 'যোগাযোগের তথ্য শেয়ার করা হয়নি।')}</p>}
        </li>)}
      </ul>
    </>}
  </section>;
}
