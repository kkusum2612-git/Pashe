// @vitest-environment jsdom
import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import Alerts from './Alerts';
import { request } from '../../auth/api';
vi.mock('../../auth/api',()=>({request:vi.fn()}));
afterEach(()=>{cleanup();vi.clearAllMocks();});
it('accepts through the server before opening the assigned incident',async()=>{
 vi.mocked(request).mockImplementation(async(path,method)=>{
  if(method==='POST')return {id:'incident-one'};
  if(path==='/guardian/preferences')return {nearbyOptIn:false,emailAlerts:false};
  if(path.startsWith('/guardian/alerts'))return [{id:'alert-one',incidentId:'incident-one',stage:'NEIGHBORS_500M',status:'PENDING',incidentState:'OPEN',canAccept:true}];
  return [];
 });
 render(<Alerts/>);await userEvent.setup().click(await screen.findByRole('button',{name:/Accept and help/}));
 await waitFor(()=>expect(location.hash).toBe('#/guardian/incidents/incident-one'));
 expect(request).toHaveBeenCalledWith('/guardian/alerts/alert-one/accept','POST');
});
it('does not navigate or claim success when acceptance loses a race',async()=>{
 location.hash='';vi.mocked(request).mockImplementation(async(path,method)=>{
  if(method==='POST')throw new Error('409');
  if(path==='/guardian/preferences')return {nearbyOptIn:false,emailAlerts:false};
  if(path.startsWith('/guardian/alerts'))return [{id:'alert-one',incidentId:'incident-one',stage:'GUARDIANS',status:'PENDING',incidentState:'OPEN',canAccept:true}];
  return [];
 });
 render(<Alerts/>);await userEvent.setup().click(await screen.findByRole('button',{name:/Accept and help/}));
 expect((await screen.findByRole('alert')).textContent).toContain('Another responder');expect(location.hash).toBe('');
});
