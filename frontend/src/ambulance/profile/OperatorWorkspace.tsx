
import { useState } from 'react';

import { useLanguage } from '../../shared/i18n/useLanguage';

import FleetManagementWorkspace from './FleetManagementWorkspace';

import OperatorBookingWorkspace from '../booking/OperatorBookingWorkspace';

import './ambulance.css';
import '../booking/operator-booking.css';

type WorkspaceSection = 'fleet' | 'dispatch';

export default function OperatorWorkspace({
  offline = false
}: {
  offline?: boolean;
}) {

  const { t } = useLanguage();

  const [section, setSection] =
    useState<WorkspaceSection>('fleet');

  return (
    <div className="am-workspace bk-workspace-shell">

      <nav
        className="bk-workspace-tabs"
        aria-label={t(
          'Ambulance workspace sections',
          'অ্যাম্বুলেন্স কর্মক্ষেত্রের বিভাগ'
        )}
      >

        <button
          type="button"
          className={
            section === 'fleet'
              ? 'bk-tab-active'
              : ''
          }
          aria-pressed={section === 'fleet'}
          onClick={() => setSection('fleet')}
        >
          {t(
            'Fleet management',
            'গাড়ি পরিচালনা'
          )}
        </button>

        <button
          type="button"
          className={
            section === 'dispatch'
              ? 'bk-tab-active'
              : ''
          }
          aria-pressed={section === 'dispatch'}
          onClick={() => setSection('dispatch')}
        >
          {t(
            'Booking and dispatch',
            'বুকিং ও যাত্রা পরিচালনা'
          )}
        </button>

      </nav>

      {section === 'fleet' ? (
        <FleetManagementWorkspace offline={offline} />
      ) : (
        <OperatorBookingWorkspace offline={offline} />
      )}

    </div>
  );
}
