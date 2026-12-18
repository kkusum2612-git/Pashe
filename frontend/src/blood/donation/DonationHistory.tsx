import { useEffect, useState } from 'react';
import { downloadCertificate, getDonationHistory } from './api';
import type { DonationHistoryData } from './api';
import './donation.css';

export default function DonationHistory({ bn = false, offline = false }: { bn?: boolean; offline?: boolean }) {
  const t = (en: string, bangla: string) => bn ? bangla : en;
  const [data, setData] = useState<DonationHistoryData | null>(null);
  const [error, setError] = useState(false);
  const [busy, setBusy] = useState<string | null>(null);
  const [downloadError, setDownloadError] = useState(false);
  useEffect(() => {
    if (offline) return;
    let active = true;
    let fetching = false;
    async function refresh() {
      if (fetching) return;
      fetching = true;
      try { const next = await getDonationHistory(); if (active) { setData(next); setError(false); } }
      catch { if (active) setError(true); }
      finally { fetching = false; }
    }
    void refresh();
    const timer = window.setInterval(() => { void refresh(); }, 15000);
    return () => { active = false; window.clearInterval(timer); };
  }, [offline]);
  async function download(id: string) {
    if (busy || offline) return;
    setBusy(id); setDownloadError(false);
    try {
      const blob = await downloadCertificate(id);
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url; link.download = `pashe-donation-${id}.pdf`;
      document.body.appendChild(link); link.click(); link.remove();
      window.setTimeout(() => URL.revokeObjectURL(url), 30000);
    } catch { setDownloadError(true); }
    finally { setBusy(null); }
  }
  return <section className="blood-donation-history" aria-label={t('Donation history', 'রক্তদানের ইতিহাস')}>
    <h2>{t('Donation history', 'রক্তদানের ইতিহাস')}</h2>
    {offline && <p role="status">{t('Offline — showing last available history. Reconnect to download certificates.', 'অফলাইন — সর্বশেষ ইতিহাস দেখানো হচ্ছে। সনদ ডাউনলোড করতে সংযোগ করুন।')}</p>}
    {error && <p role="alert" className="auth-alert">{t('Unable to refresh donation history.', 'রক্তদানের ইতিহাস আপডেট করা যায়নি।')}</p>}
    {!data && !offline && !error && <p role="status">{t('Loading donation history…', 'রক্তদানের ইতিহাস লোড হচ্ছে…')}</p>}
    {data && <>
      <div className="blood-donation-box">
        <strong>{t('Next eligible date', 'পরবর্তী যোগ্য তারিখ')}: {data.nextEligibleDate ?? t('Not calculated', 'গণনা করা হয়নি')}</strong>
        <p>{t('Last donation date', 'শেষ রক্তদানের তারিখ')}: {data.lastDonationDate ?? '—'}</p>
        <p className="auth-hint">{t(`Based on the configured ${data.cooldownDays}-day cooldown. Hospital screening is still required.`, `নির্ধারিত ${data.cooldownDays} দিনের বিরতির ভিত্তিতে। হাসপাতালের পরীক্ষা প্রয়োজন।`)}</p>
        {!data.hasProfile && <p>{t('Create a donor profile to join the network.', 'নেটওয়ার্কে যোগ দিতে রক্তদাতার প্রোফাইল তৈরি করুন।')}</p>}
      </div>
      {data.donations.length === 0 && <p>{t('No confirmed donations yet.', 'এখনো কোনো নিশ্চিত রক্তদান নেই।')}</p>}
      {data.donations.map(record => <article className="blood-donation-box" key={record.id}>
        <h3>{record.hospitalName}</h3>
        <p>{record.donationDate} · {record.bloodGroup} · {record.units} {t('unit', 'ইউনিট')}</p>
        <p className="auth-success">{t('Confirmed', 'নিশ্চিত')}</p>
        <button className="blood-donation-button" type="button" disabled={offline || busy !== null} onClick={() => { void download(record.id); }}>{busy === record.id ? t('Downloading…', 'ডাউনলোড হচ্ছে…') : t('Download certificate (PDF)', 'সনদ ডাউনলোড করুন (PDF)')}</button>
      </article>)}
    </>}
    {downloadError && <p role="alert" className="auth-alert">{t('Could not download the certificate.', 'সনদ ডাউনলোড করা যায়নি।')}</p>}
  </section>;
}
