import { useEffect, useState } from 'react'
import { request } from '../../auth/api'
import './tracking.css'

type Trip = {
  id: string
  pickup: string
  status: string
  requester: boolean
  shared: boolean
}

function ShareLink({ trip }: { trip: Trip }) {
  const [link, setLink] = useState('')
  const [busy, setBusy] = useState(false)
  const [shared, setShared] = useState(trip.shared)
  const [message, setMessage] = useState('')
  async function change(remove: boolean) {
    setBusy(true)
    try {
      const result = await request<{ token: string }>('/ambulance/tracking/' + trip.id,
        remove ? 'DELETE' : 'POST')
      setLink(remove ? '' : location.origin + '/track.html#' + result.token)
      setShared(!remove)
      setMessage(remove ? 'Link revoked.' : 'Only share with people you trust.')
    } catch {
      setMessage('Could not update link. Check the trip and try again.')
    } finally {
      setBusy(false)
    }
  }
  return <div>
    <p>Links last up to 4 hours and close when the trip ends. Replacing a link disables the old one.</p>
    <button type="button" disabled={busy} onClick={() => change(false)}>
      {shared ? 'Replace link' : 'Create tracking link'}
    </button>
    {shared && <button type="button" disabled={busy} onClick={() => change(true)}>Revoke link</button>}
    {link && <>
      <input aria-label="Tracking link" readOnly value={link} onFocus={e => e.target.select()} />
      <button type="button" disabled={busy} onClick={async () => {
        try { await navigator.clipboard.writeText(link); setMessage('Link copied.') }
        catch { setMessage('Select the link and copy it manually.') }
      }}>Copy link</button>
    </>}
    <small role="status">{message}</small>
  </div>
}

export default function TrackingPanel({ bookingId }: { bookingId: string }) {
  const [trips, setTrips] = useState<Trip[]>([])
  const [failed, setFailed] = useState(false)
  useEffect(() => {
    let stopped = false
    let timer = 0
    async function refresh() {
      try {
        const data = await request<Trip[]>('/ambulance/tracking')
        if (!stopped) { setTrips(data); setFailed(false) }
      } catch {
        if (!stopped) setFailed(true)
      }
      if (!stopped) timer = window.setTimeout(refresh, 10000)
    }
    void refresh()
    return () => { stopped = true; window.clearTimeout(timer) }
  }, [])
  return <section className="pashe-tracking">
    {failed && <p role="status">Trip refresh unavailable. Retrying…</p>}
    {trips.filter(trip => trip.requester && trip.id === bookingId).map(trip => <article key={trip.id}>
      <h3>Live tracking · {trip.pickup}</h3>
      <small>{trip.status.replace('_', ' ')}</small>
      <ShareLink trip={trip} />
    </article>)}
  </section>
}
