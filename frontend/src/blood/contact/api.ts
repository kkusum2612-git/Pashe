import { request } from '../../auth/api';

export type ContactPeer = { name: string | null; phone: string | null; confirmed: boolean };
export type ContactView = { sharingEnabled: boolean; canShare: boolean; contacts: ContactPeer[] };
export type ContactRole = 'requester' | 'donor';

function path(role: ContactRole, id: string) {
  const base = role === 'requester' ? 'requests' : 'donor-alerts';
  return `/blood/${base}/${encodeURIComponent(id)}/contacts`;
}

export function getContacts(role: ContactRole, id: string) {
  return request<ContactView>(path(role, id));
}

export function setContactConsent(role: ContactRole, id: string, enabled: boolean) {
  return request<ContactView>(path(role, id), 'PUT', { enabled });
}
