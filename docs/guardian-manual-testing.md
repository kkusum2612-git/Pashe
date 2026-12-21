**Guardian SOS — manual testing guide**

Prepared from the current implementation on 2026-11-18. These are instructions for you to execute, not a report that these manual tests have been performed.

**Accounts and preparation**

| Person | Account | Purpose |
| --- | --- | --- |
| A | Your existing verified account | Person requesting help / care recipient |
| B | `guardian.demo@pashe.local` | Person you will invite as a guardian |
| C, optional | Register another account yourself | Unrelated user and nearby volunteer tests |

B's local demo password is `Guardian-Demo-2026!`. The display name is **Demo Guardian**. This account is already verified and enabled, has only the ordinary USER account role, and was created with **zero Care Circle relationships**. No invitation or guardian assignment was created. The account is in the normal application database, not an isolated test schema. No restart is needed to use it.

1. Use Chrome for A and Edge for B, or separate browser profiles. Two ordinary tabs in one profile share login cookies and cannot represent independent users. Multiple Incognito windows in the same browser may also share one session.
2. Open `http://localhost:5173/#/auth/login` in each browser. Sign in as A and B respectively.
3. Open `http://localhost:5173/#/guardian` in both. Keep using `localhost` consistently rather than switching between it and `127.0.0.1`.
4. Check Account to confirm the identity in each browser, then return to Guardian SOS.
5. Keep daily check-in disabled until its tests. Keep **Receive nearby SOS requests** off for B during the basic guardian tests.
6. Before each new incident test, resolve any OPEN/CLAIMED incident belonging to A. The application deliberately allows only one active incident per recipient; otherwise later tests merge into that incident.
7. Allow approximately 3–5 seconds for ordinary screen refreshes. Check-in processing may take about 10 seconds plus the next screen refresh after the deadline. Care Circle has a manual **Refresh** button.

Use synthetic pickup addresses and demo accounts. Inspect the 999 link without placing a test call.

**1. Invitation consent and acceptance**

1. In A, choose **Care Circle**.
2. Enter `guardian.demo@pashe.local`, select **Guardian**, tick the consent checkbox and select **Send invitation**.
3. Under **My circle**, check that Demo Guardian is **PENDING**. A should have **Cancel invitation**, not Accept.
4. In B, choose **Care Circle → Incoming → Refresh**. Check that A appears as PENDING.
5. Confirm that **SOS for member** is not available while the invitation is pending.
6. In B, select **Accept**. Refresh A's Care Circle too.

Expected: the relationship becomes **ACTIVE** in both accounts. B now has **SOS for member** on A's incoming membership. B is A's guardian; this does not automatically make A the guardian of B. No global GUARDIAN account role is involved.

Optional validation: A cannot submit the form without consent; a self-invitation or duplicate pending/active invitation must fail. Unknown-email responses are deliberately generic and do not prove an account exists.

**2. Cancel a self SOS before activation**

1. In A, select **SOS**, then the large **SOS / Get help** button.
2. Wait for the countdown to appear; cancel while several seconds remain, not at the boundary.
3. Select **Cancel SOS**.
4. Wait at least 15 seconds. Refresh A's dashboard and B's Alerts.

Expected: **SOS canceled** appears. This request creates no new incident and no new guardian SOS alert. Compare against existing history rather than expecting the entire history to be empty.

**3. Activate SOS, notify the guardian, and view the incident**

1. In B, open **Alerts**, enable **Email alerts**, and select **Save preferences** before A starts the next SOS.
2. In A, optionally enter `Demo pickup — campus gate` and select SOS.
3. Let the 10-second countdown expire. Allow a few seconds for server confirmation.
4. Open **Open current incident** or the new incident in **Incident log**. Record the incident URL/ID.
5. In B, open **Alerts**, then **View incident** for the new request. Leave it unaccepted for the moment.
6. Open `http://localhost:8025` and look for mail addressed to B.

Expected: A's incident is **OPEN**, initially in **GUARDIANS**, with trigger **SELF** and responder **Not assigned**. B receives a request and an inbox notification. B can view A's supplied pickup address as an active guardian. Optional email is a generic Pashe care update; it does not include precise coordinates or medical information. Mailpit captures local email; no real mailbox delivery is required.

Check notifications: select **Mark read**, then refresh; the read marker should persist and the Mark read button should disappear for that item. Old notifications remain as history.

**4. Accept, resolve, and check history**

1. In B's Alerts, select **Accept and help** for the active request.
2. Check the incident page in both browsers.
3. Wait longer than one escalation interval (about 65 seconds) if you want to verify that assignment stops further escalation.
4. In B, select **Mark resolved**, enter `Manual demo completed`, and confirm.
5. In A, refresh the dashboard and reopen the same incident from the log.

Expected: acceptance changes the state to **CLAIMED** and responder to **Assigned**. Resolution changes it to **RESOLVED**. Timeline entries include opening, alert activity, **RESPONDER ASSIGNED** and **RESOLVED**. The same incident remains in history. The recipient can also resolve an incident; an unassigned guardian cannot resolve it merely because they are a guardian.

After resolution, B loses precise-location/pickup/medical access to A's incident, even though B remains a guardian. The owner retains their own history. The UI shows “Assigned”, not the responder's display name; do not expect a name there.

**5. Optional location, denial, stopping and removal**

1. In A, select **Share live location** and deny permission in the browser.
2. Start an SOS and let it activate.
3. Check B's incident page, then resolve as A.

Expected: location-denied/unavailable feedback appears, but SOS still works. With no previously saved location, the incident shows **UNAVAILABLE**. If A shared a location previously, remove the saved location first to test true unavailability.

4. Reset the browser's location permission for localhost and allow it. Use **Stop sharing**, then **Share live location** to request a new watch.
5. Wait for **Location updated**, then create a fresh incident as A.
6. View it in B. Verify a map marker, update time and accuracy, plus **RECENT** status.
7. In A, select **Stop sharing**. The last point should remain; stopping does not delete it.
8. Wait more than five minutes if testing freshness. On refresh, the retained point should become **LAST_KNOWN**.
9. Select **Remove saved location**. B's incident should show unavailable location after its next refresh.
10. Resolve the incident.

Keep the Guardian interface open while sharing. Closing it or leaving it for the account/landing screens stops the watch. Map tiles require internet; unavailable tiles alone do not prove the backend failed to save coordinates. Continuous background tracking is not implemented.

**6. Remote SOS from the guardian**

1. Ensure A has no active incident.
2. In B, open **Care Circle → Incoming**.
3. On A's ACTIVE guardian membership, select **SOS for member**.
4. Check that the confirmation names A. First choose **Cancel** and confirm there is no new incident in A's log.
5. Repeat and select **Confirm SOS**.
6. Open the incident in A as well. Resolve it as A after inspection.

Expected: one incident opens immediately, without a self-SOS countdown. Its trigger is **REMOTE** and its recipient is A. If A has no saved location but B does, A's incident must still show unavailable location; B's own location must not be substituted. The backend records B as the initiating actor, although the current page does not display the actor's name.

**7. Reload/tab-close durability and active-incident deduplication**

1. In A, start SOS and wait until you actually see the countdown. This confirms the server accepted the request.
2. Close A's tab, keeping the backend running. Wait 15 seconds.
3. Reopen Guardian SOS and inspect the current incident; B should also have received the alert.
4. While this incident remains active, have B trigger remote SOS for A again.
5. Compare the incident URL/ID and A's log. Resolve it after inspection.

Expected: closing the tab does not cancel activation. Later triggers for the same recipient reuse the existing active incident instead of making a second one; the timeline can show a linked trigger. Starting another self SOS while an incident is already active can link immediately to it rather than start a new countdown. This browser test does not itself prove backend restart recovery.

**8. Successful daily check-in**

1. In A, open **Check-in** and enable **Enable daily check-in**.
2. Choose a time about two minutes in the future, timezone `Asia/Dhaka`, and grace period `1` minute. Select **Save schedule**.
3. Verify today's due time and deadline. The deadline should be due time plus one minute.
4. Select **I'm okay** before the deadline. Early check-in is permitted from local midnight; you do not have to wait until the due time.
5. Wait until after the deadline and refresh.

Expected: the occurrence is **CHECKED_IN**, persists after reload and appears in history. No SOS is opened for it.

**9. Missed daily check-in and disabled schedules**

1. Save a new schedule with a future time and one-minute grace. Do not select I'm okay.
2. Wait until the displayed deadline passes, then allow up to about 15 seconds for background processing and UI refresh.
3. Inspect Today's occurrence, A's incident log and B's Alerts.
4. Resolve the resulting incident.
5. Configure another future check-in, then untick Enable and select Save schedule before its deadline. Wait past that former deadline.

Expected: the missed occurrence becomes **MISSED** with a **View SOS** link. A new incident has trigger **MISSED_CHECK_IN**, and B receives an alert. Disabling cancels pending occurrences and does not create another SOS for those canceled occurrences.

Changing a schedule cancels its old pending occurrences but keeps completed/missed history. A configured time already passed today schedules tomorrow, so choose a clearly future time for testing. Validation should reject invalid timezones and grace periods outside 1–120 minutes. Restore disabled check-in after testing unless you want it left enabled.

**10. Escalation, decline and fallback without another volunteer**

1. Keep nearby opt-in off in all test accounts. Create a fresh SOS as A.
2. In B's Alerts, select **Decline**, or simply leave the request unanswered.
3. Watch the incident stage and timeline in A.
4. After roughly 60 seconds from incident opening, the worker tries nearby stages. With no eligible nearby volunteers, these empty stages can pass within seconds.
5. At **FALLBACK**, inspect the ambulance directory link and 999 link. The directory can legitimately be empty if there are no verified ambulance profiles.
6. Resolve as A.

Expected: decline is recorded and does not falsely assign B. The stage sequence is GUARDIANS → NEIGHBORS_500M → NEIGHBORS_1KM → FALLBACK. Brief stages may be visible only in the timeline. Fallback does not claim an ambulance was dispatched or booked. Do not expect exactly three minutes: an empty nearby stage does not wait a full minute.

**11. Nearby volunteers: 500 m, 1 km and privacy**

This requires a third account C that has never been revoked from A's Care Circle. Register it yourself in a third browser profile and complete verification through Mailpit. C does not need a Care Circle invitation.

1. In C's **Alerts**, enable **Receive nearby SOS requests**, then **Save preferences**.
2. Supply recent locations in A and C. For a controlled browser-only test, open DevTools, its command menu, and search for the Sensors panel. Set a custom geolocation separately in each browser, keep DevTools open, and select Share live location. If your browser does not expose location overrides, ordinary same-device locations can test nearby behavior but cannot reliably distinguish 500 m from 1 km.
3. Use synthetic coordinates below and wait for Location updated. Keep sharing active so neither point becomes stale.

| Account / scenario | Latitude | Longitude | Approximate distance north of A |
| --- | --- | --- | --- |
| A | 23.8100 | 90.4100 | Origin |
| C: within 500 m | 23.8120 | 90.4100 | 222 m |
| C: 500 m–1 km | 23.8163 | 90.4100 | 701 m |
| C: outside 1 km | 23.8208 | 90.4100 | 1.2 km |

4. With C at the within-500 m position, start a fresh SOS as A. B must leave it unaccepted.
5. C should not get a request during GUARDIANS. After the first escalation, C should receive one at NEIGHBORS_500M.
6. Before accepting, C opens the incident. It should show **Person needing help**, withheld location, no map/exact pickup address and no medical summary.
7. C selects **Accept and help**. It should now show CLAIMED and reveal the authorized location/pickup information.
8. Resolve as A. C should lose access to that incident; an old inbox link may remain but its detail page should become unavailable.
9. Start a separate fresh incident with C at the 701 m position. C should receive no 500 m alert, then one at NEIGHBORS_1KM. Empty 500 m stages advance quickly.
10. Repeat with C beyond 1 km, or with C's nearby preference off. C should receive no new nearby request. Resolve each incident before the next scenario.

Optional freshness check: stop both location watches for more than five minutes, then start a fresh incident. Stale points should not qualify C for a new nearby alert.

Optional duplicate check: at the 222 m location, let both nearby stages pass without accepting. C should have one response-request card for that incident, not a duplicate for each radius. Separate status notifications in the inbox are not duplicate response requests.

**12. Two responders competing**

1. With A and C sharing recent locations and C opted in within 500 m, open a fresh SOS as A.
2. Wait until both B and C have eligible response requests.
3. Select Accept and help in the two browser profiles as close together as practical.
4. Refresh both screens and inspect A's timeline.

Expected: only one responder is assigned and only one RESPONDER ASSIGNED event exists. The other browser either loses the accept button on refresh or shows an error when its acceptance loses the race. This is a useful manual check, not a precise concurrency benchmark.

**13. Revoke guardian consent and deny access**

1. Create a fresh OPEN incident as A and let B view it without accepting.
2. In A's Care Circle, select **Remove** for B and confirm.
3. Refresh B's incident page, then its Care Circle Incoming list.
4. Try the old incident URL again as B. Resolve the incident as A.

Expected: the relationship is **REVOKED**. B loses access to A's incident and no longer has SOS for member on that relationship. Old alert/inbox records may remain, but they must not restore access.

To make B a guardian again, A sends a new invitation and B explicitly accepts. Simply toggling nearby opt-in must not bypass a revoked relationship. This is why the separate C account is used for nearby tests.

Also copy an incident URL into a signed-out browser: it should require sign-in. An unrelated C who has neither an eligible alert nor guardian membership should not be able to open the incident details.

**14. Invitation cancellation, rejection and trusted-neighbor distinction**

Run these after revoking B's active membership so a new invitation is allowed.

1. A invites B, then A selects Cancel invitation before B accepts. Refresh both: the new record should be CANCELED, with no guardian access.
2. A invites B again; B selects Decline. Refresh both: the new record should be DECLINED, with no guardian access.
3. A invites B with type **Trusted neighbor**; B accepts. B should not get SOS for member and should not gain guardian-first access to A's precise incident details.
4. Remove that relationship if desired; send and accept a fresh **Guardian** invitation to restore the original demo arrangement.

Trusted-neighbor membership alone does not enable nearby alerts. Nearby participation still requires separate opt-in and recent locations.

**15. Offline/reconnect behavior**

1. In A's browser DevTools Network panel, select Offline while no countdown is active. Keep the backend running.
2. Check for offline/unavailable feedback. The app must not claim that it sent a new SOS while disconnected.
3. Return to online and refresh. Verify no unexpected queued SOS appears.
4. Start an SOS online and wait for the countdown, then switch that browser offline for over 10 seconds.
5. Return online. The incident should already exist because server processing continued. Confirm the incident ID/history and resolve it.

Do not expect offline cancellation to undo a server-accepted countdown. Closing the tab or disconnecting the client is not a cancellation request.

**16. Mobile/PWA presentation**

1. Use the browser's device toolbar at approximately 390 px width and visit SOS, Care Circle, Check-in, Alerts and an incident page.
2. Confirm readable English/Bangla labels, large controls, no horizontal scrolling, and accessible keyboard focus.
3. Check that install/update prompts do not cover the SOS button on Guardian pages.
4. If offered by the browser, install Pashe from the landing/account area and reopen it. Installation availability depends on browser support and service-worker readiness; the built PWA is the appropriate target for an installability check.

PWA installation does not add closed-app Web Push or reliable background tracking. An offline app shell is not proof that emergency requests can be sent offline.

**Expected limitations and things to report**

- Health Passport is normally **UNAVAILABLE** because no passport provider is currently connected. This must not prevent SOS.
- Ambulance directory access exists; dispatch/booking does not.
- Guardian updates use polling rather than instant push. An open tab is needed for in-app updates; email is optional and captured in Mailpit locally.
- Known display limitation found during source review: if somebody accepts only after FALLBACK, the stage remains FALLBACK and its “No responder assigned” banner can remain even though the incident is CLAIMED. Use CLAIMED/Assigned as the actual assignment result and record the contradictory banner as a UI issue.
- The UI does not display the remote actor's name or the resolution note in the timeline, although those values are stored by the backend. Do not mark their visible display as passed.
- Exact race guarantees, server-restart recovery and protection against forged API requests need dedicated technical tests beyond these browser checks.

**Finish and record your results**

1. Resolve every demo OPEN/CLAIMED incident.
2. Disable demo check-ins and save; stop location sharing and remove saved test locations.
3. Turn off nearby/email preferences unless you want to continue testing. Keep or revoke the consented guardian relationship according to your preference.
4. For each failure, record the test number, account A/B/C, incident URL, expected versus actual behavior, time, and screenshot. This makes it possible to distinguish an old incident, delayed refresh, permission issue, or genuine failure.

| Test | Your result: PASS / FAIL / NOT RUN | Notes / incident URL |
| --- | --- | --- |
| 1 Consent and acceptance | | |
| 2 Countdown cancellation | | |
| 3 Activation, alerts and email | | |
| 4 Acceptance, resolution and history | | |
| 5 Location and permission denial | | |
| 6 Remote SOS | | |
| 7 Tab close and deduplication | | |
| 8 Successful check-in | | |
| 9 Missed/disabled check-in | | |
| 10 Escalation, decline and fallback | | |
| 11 Nearby radii and privacy | | |
| 12 Competing responders | | |
| 13 Revocation/access | | |
| 14 Other invitation states | | |
| 15 Offline/reconnect | | |
| 16 Mobile/PWA | | |
