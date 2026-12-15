import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  KeyRound,
  Lock,
  RefreshCw,
  ShieldCheck,
  Unlock,
  X,
} from 'lucide-react';
import { bookingsApi, eventsApi, seatsApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { formatCurrency, formatDateTime, formatMmSs, generateUuid } from '../utils/formatters';

export default function SeatSelectionPage() {
  const { id: eventId } = useParams();
  const navigate = useNavigate();
  const { isAuthenticated } = useAuth();

  const [eventInfo, setEventInfo] = useState(null);
  const [seats, setSeats] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [actionMessage, setActionMessage] = useState('');

  // Active checkout drawer state
  const [activeHold, setActiveHold] = useState(null);
  const [idempotencyKey, setIdempotencyKey] = useState('');
  const [lockingSeatId, setLockingSeatId] = useState(null);
  const [checkingOut, setCheckingOut] = useState(false);
  const [confirmedBooking, setConfirmedBooking] = useState(null);

  const fetchSeats = useCallback(
    async (silent = false) => {
      if (!silent) setLoading(true);
      try {
        const data = await eventsApi.getSeats(eventId);
        setEventInfo(data.event);
        setSeats(data.seats);
        setError('');

        // Keep activeHold synced with server TTL if still held by current user
        setActiveHold((prev) => {
          if (!prev) return null;
          const matching = data.seats.find((s) => s.id === prev.seatId);
          if (!matching || matching.status !== 'LOCKED' || !matching.lockedByCurrentUser) {
            return null;
          }
          return {
            ...prev,
            ttlSeconds: matching.lockRemainingSeconds,
          };
        });
      } catch (err) {
        setError(err.message || 'Failed to load seat map');
      } finally {
        if (!silent) setLoading(false);
      }
    },
    [eventId]
  );

  // Initial fetch + 3-second polling for live seat availability
  useEffect(() => {
    fetchSeats(false);
    const pollInterval = setInterval(() => {
      fetchSeats(true);
    }, 3000);
    return () => clearInterval(pollInterval);
  }, [fetchSeats]);

  // 1-second local countdown tick for smooth Amber seat timers and checkout drawer hold countdown
  useEffect(() => {
    const tick = setInterval(() => {
      setSeats((prev) =>
        prev.map((seat) =>
          seat.status === 'LOCKED' && seat.lockRemainingSeconds > 0
            ? { ...seat, lockRemainingSeconds: seat.lockRemainingSeconds - 1 }
            : seat
        )
      );
      setActiveHold((prev) => {
        if (!prev) return null;
        if (prev.ttlSeconds <= 1) return null;
        return { ...prev, ttlSeconds: prev.ttlSeconds - 1 };
      });
    }, 1000);
    return () => clearInterval(tick);
  }, []);

  const handleSeatClick = async (seat) => {
    setError('');
    setActionMessage('');
    setConfirmedBooking(null);

    if (seat.status === 'BOOKED') return;
    if (seat.status === 'LOCKED' && !seat.lockedByCurrentUser) return;

    if (!isAuthenticated) {
      navigate('/login', { state: { from: `/events/${eventId}` } });
      return;
    }

    setLockingSeatId(seat.id);
    try {
      const lockResp = await seatsApi.lock(seat.id);
      setActiveHold({
        seatId: lockResp.seatId,
        seatNumber: lockResp.seatNumber,
        ttlSeconds: lockResp.ttlSeconds,
      });
      setIdempotencyKey(generateUuid());
      await fetchSeats(true);
    } catch (err) {
      setError(err.message || `Could not lock seat ${seat.seatNumber}`);
      await fetchSeats(true);
    } finally {
      setLockingSeatId(null);
    }
  };

  const handleReleaseHold = async () => {
    if (!activeHold) return;
    setError('');
    try {
      await seatsApi.unlock(activeHold.seatId);
      setActionMessage(`Released hold on seat ${activeHold.seatNumber}.`);
      setActiveHold(null);
      await fetchSeats(true);
    } catch (err) {
      setError(err.message || 'Failed to release seat lock');
    }
  };

  const handleConfirmBooking = async () => {
    if (!activeHold) return;
    setError('');
    setCheckingOut(true);
    try {
      const booking = await bookingsApi.checkout(activeHold.seatId, idempotencyKey);
      setConfirmedBooking(booking);
      setActiveHold(null);
      setActionMessage(`Seat ${booking.seatNumber} confirmed!`);
      await fetchSeats(true);
    } catch (err) {
      setError(err.message || 'Checkout failed');
      await fetchSeats(true);
    } finally {
      setCheckingOut(false);
    }
  };

  // Group seats by row letter (A, B, C, D...)
  const seatRows = useMemo(() => {
    const groups = new Map();
    for (const seat of seats) {
      const rowKey = seat.seatNumber.charAt(0);
      if (!groups.has(rowKey)) groups.set(rowKey, []);
      groups.get(rowKey).push(seat);
    }
    return Array.from(groups.entries());
  }, [seats]);

  if (loading) {
    return (
      <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6">
        <div className="h-96 animate-pulse rounded-2xl border border-slate-800 bg-slate-900/60" />
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6">
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <Link
          to="/"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-400 transition hover:text-white"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to Events Lobby
        </Link>

        <div className="inline-flex items-center gap-2 rounded-full border border-slate-800 bg-slate-900 px-3 py-1 text-xs text-slate-400">
          <RefreshCw className="h-3.5 w-3.5 animate-spin text-indigo-400" style={{ animationDuration: '6s' }} />
          <span>Live polling every 3s</span>
        </div>
      </div>

      {eventInfo && (
        <div className="mb-6 rounded-2xl border border-slate-800 bg-slate-900/80 p-6">
          <div className="flex flex-col justify-between gap-4 md:flex-row md:items-center">
            <div>
              <h1 className="text-2xl font-bold text-white">{eventInfo.title}</h1>
              <p className="mt-1 text-sm text-slate-400">
                {eventInfo.venue} • {formatDateTime(eventInfo.eventDate)}
              </p>
            </div>
            <div className="flex items-center gap-6">
              <div>
                <div className="text-xs text-slate-400">Available</div>
                <div className="text-lg font-bold text-emerald-400">
                  {eventInfo.availableSeats} / {eventInfo.totalSeats}
                </div>
              </div>
              <div>
                <div className="text-xs text-slate-400">Ticket Price</div>
                <div className="text-lg font-bold text-white">
                  {formatCurrency(eventInfo.ticketPrice)}
                </div>
              </div>
            </div>
          </div>
        </div>
      )}

      {error && (
        <div className="mb-5 flex items-center gap-2.5 rounded-xl border border-rose-500/40 bg-rose-500/10 px-4 py-3 text-sm text-rose-300">
          <AlertCircle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {actionMessage && (
        <div className="mb-5 flex items-center gap-2.5 rounded-xl border border-emerald-500/40 bg-emerald-500/10 px-4 py-3 text-sm text-emerald-300">
          <CheckCircle2 className="h-4 w-4 shrink-0" />
          <span>{actionMessage}</span>
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-3">
        {/* Interactive Seat Map */}
        <div className="rounded-2xl border border-slate-800 bg-slate-900/80 p-6 lg:col-span-2">
          {/* Legend */}
          <div className="mb-6 flex flex-wrap items-center justify-between gap-4 border-b border-slate-800 pb-4">
            <h2 className="text-base font-semibold text-white">Interactive Seat Map</h2>
            <div className="flex flex-wrap items-center gap-4 text-xs">
              <span className="inline-flex items-center gap-1.5 text-emerald-300">
                <span className="h-3.5 w-3.5 rounded bg-emerald-500/30 border border-emerald-400" />
                Available
              </span>
              <span className="inline-flex items-center gap-1.5 text-amber-300">
                <span className="h-3.5 w-3.5 rounded bg-amber-500/30 border border-amber-400" />
                Locked (TTL)
              </span>
              <span className="inline-flex items-center gap-1.5 text-slate-400">
                <span className="h-3.5 w-3.5 rounded bg-slate-700/70 border border-slate-600" />
                Booked
              </span>
            </div>
          </div>

          {/* Stage Banner */}
          <div className="mb-8 rounded-xl border border-indigo-500/30 bg-gradient-to-r from-indigo-950/70 via-violet-950/70 to-indigo-950/70 py-2.5 text-center text-xs font-bold uppercase tracking-[0.25em] text-indigo-300">
            Main Stage / Screen
          </div>

          {/* Seat Rows */}
          <div className="space-y-3 overflow-x-auto pb-2">
            {seatRows.map(([rowLabel, rowSeats]) => (
              <div key={rowLabel} className="flex items-center gap-3">
                <div className="w-6 shrink-0 text-center font-mono text-xs font-bold text-slate-500">
                  {rowLabel}
                </div>
                <div className="grid flex-1 grid-cols-5 gap-2 sm:grid-cols-10">
                  {rowSeats.map((seat) => {
                    const isAvailable = seat.status === 'AVAILABLE';
                    const isLocked = seat.status === 'LOCKED';
                    const isBooked = seat.status === 'BOOKED';
                    const isMine = seat.lockedByCurrentUser;
                    const isBusy = lockingSeatId === seat.id;

                    let colorClasses =
                      'border-emerald-500/50 bg-emerald-500/15 text-emerald-200 hover:bg-emerald-500/30 hover:border-emerald-400 cursor-pointer';
                    if (isLocked) {
                      colorClasses = isMine
                        ? 'border-amber-400 bg-amber-500/30 text-amber-100 ring-2 ring-amber-400/50 cursor-pointer'
                        : 'border-amber-500/40 bg-amber-500/15 text-amber-300 cursor-not-allowed opacity-85';
                    } else if (isBooked) {
                      colorClasses =
                        'border-slate-700 bg-slate-800/80 text-slate-500 cursor-not-allowed';
                    }

                    return (
                      <button
                        key={seat.id}
                        type="button"
                        disabled={isBooked || (isLocked && !isMine) || isBusy}
                        onClick={() => handleSeatClick(seat)}
                        title={
                          isBooked
                            ? `${seat.seatNumber} — Booked`
                            : isLocked
                            ? `${seat.seatNumber} — Locked (${formatMmSs(seat.lockRemainingSeconds)})`
                            : `${seat.seatNumber} — Click to lock for 10 min`
                        }
                        className={`flex h-12 flex-col items-center justify-center rounded-xl border text-xs font-bold transition ${colorClasses}`}
                      >
                        <span>{isBusy ? '...' : seat.seatNumber}</span>
                        {isLocked && (
                          <span className="mt-0.5 font-mono text-[10px] leading-none">
                            {formatMmSs(seat.lockRemainingSeconds)}
                          </span>
                        )}
                      </button>
                    );
                  })}
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Checkout Drawer / Side Panel */}
        <div className="rounded-2xl border border-slate-800 bg-slate-900/90 p-6">
          {confirmedBooking ? (
            <div className="space-y-4">
              <div className="flex items-center gap-2.5 text-emerald-400">
                <CheckCircle2 className="h-6 w-6" />
                <h2 className="text-lg font-bold text-white">Booking Confirmed!</h2>
              </div>
              <div className="space-y-2 rounded-xl border border-emerald-500/30 bg-emerald-500/10 p-4 text-sm">
                <div className="flex justify-between">
                  <span className="text-slate-400">Seat</span>
                  <span className="font-bold text-white">{confirmedBooking.seatNumber}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-400">Amount Paid</span>
                  <span className="font-bold text-emerald-300">
                    {formatCurrency(confirmedBooking.totalAmount)}
                  </span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-400">Booking ID</span>
                  <span className="font-mono text-xs text-slate-200">#{confirmedBooking.id}</span>
                </div>
                <div className="pt-1 text-[11px] text-slate-400">
                  Idempotency Key: <span className="font-mono break-all">{confirmedBooking.idempotencyKey}</span>
                </div>
              </div>
              <Link
                to="/bookings"
                className="block w-full rounded-xl bg-indigo-600 py-2.5 text-center text-sm font-semibold text-white transition hover:bg-indigo-500"
              >
                View My Bookings
              </Link>
            </div>
          ) : activeHold ? (
            <div className="space-y-5">
              <div className="flex items-start justify-between">
                <div>
                  <span className="inline-flex items-center gap-1 rounded-full bg-amber-500/15 px-2.5 py-0.5 text-xs font-semibold text-amber-300">
                    <Lock className="h-3 w-3" />
                    Seat Hold Active
                  </span>
                  <h2 className="mt-2 text-xl font-bold text-white">
                    Seat {activeHold.seatNumber}
                  </h2>
                </div>
                <button
                  type="button"
                  onClick={handleReleaseHold}
                  title="Release hold"
                  className="rounded-lg p-1.5 text-slate-400 transition hover:bg-slate-800 hover:text-white"
                >
                  <X className="h-4 w-4" />
                </button>
              </div>

              {/* 10-Minute Hold Countdown */}
              <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 p-4">
                <div className="flex items-center justify-between text-xs text-amber-300">
                  <span className="flex items-center gap-1.5 font-medium">
                    <Clock className="h-3.5 w-3.5" />
                    Hold Expires In
                  </span>
                  <span className="font-mono text-lg font-bold text-amber-200">
                    {formatMmSs(activeHold.ttlSeconds)}
                  </span>
                </div>
                <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-slate-800">
                  <div
                    className="h-full bg-amber-400 transition-all duration-1000"
                    style={{ width: `${Math.min(100, (activeHold.ttlSeconds / 600) * 100)}%` }}
                  />
                </div>
              </div>

              {/* Price Summary */}
              <div className="space-y-2 rounded-xl border border-slate-800 bg-slate-950/70 p-4 text-sm">
                <div className="flex justify-between text-slate-400">
                  <span>Event</span>
                  <span className="max-w-[180px] truncate font-medium text-slate-200">
                    {eventInfo?.title}
                  </span>
                </div>
                <div className="flex justify-between text-slate-400">
                  <span>Total Due</span>
                  <span className="text-base font-bold text-white">
                    {formatCurrency(eventInfo?.ticketPrice)}
                  </span>
                </div>
              </div>

              {/* Idempotency Key UUID */}
              <div className="rounded-xl border border-slate-800 bg-slate-950/70 p-3.5">
                <div className="mb-1.5 flex items-center justify-between">
                  <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-indigo-300">
                    <KeyRound className="h-3.5 w-3.5" />
                    Idempotency-Key (UUID)
                  </span>
                  <button
                    type="button"
                    onClick={() => setIdempotencyKey(generateUuid())}
                    className="text-[11px] font-medium text-slate-400 hover:text-white"
                  >
                    Regenerate
                  </button>
                </div>
                <div className="break-all font-mono text-[11px] text-slate-300">
                  {idempotencyKey}
                </div>
                <p className="mt-1.5 text-[11px] text-slate-500">
                  Prevents duplicate charges if checkout is retried on network timeout.
                </p>
              </div>

              <div className="space-y-2.5">
                <button
                  type="button"
                  disabled={checkingOut}
                  onClick={handleConfirmBooking}
                  className="flex w-full items-center justify-center gap-2 rounded-xl bg-emerald-600 py-3 text-sm font-bold text-white shadow-lg shadow-emerald-600/25 transition hover:bg-emerald-500 disabled:opacity-50"
                >
                  <ShieldCheck className="h-4 w-4" />
                  <span>{checkingOut ? 'Processing Checkout...' : 'Confirm Booking'}</span>
                </button>

                <button
                  type="button"
                  disabled={checkingOut}
                  onClick={handleReleaseHold}
                  className="flex w-full items-center justify-center gap-2 rounded-xl border border-slate-700 bg-slate-900 py-2.5 text-xs font-semibold text-slate-300 transition hover:bg-slate-800"
                >
                  <Unlock className="h-3.5 w-3.5" />
                  <span>Release Hold</span>
                </button>
              </div>
            </div>
          ) : (
            <div className="flex h-full flex-col items-center justify-center py-10 text-center">
              <div className="mb-3 flex h-12 w-12 items-center justify-center rounded-2xl bg-slate-800 text-indigo-400">
                <Lock className="h-6 w-6" />
              </div>
              <h2 className="text-base font-bold text-white">Select an Available Seat</h2>
              <p className="mt-1.5 max-w-xs text-xs text-slate-400">
                Click any green seat on the map to acquire an exclusive 10-minute Redis distributed
                hold and open the checkout drawer.
              </p>
              {!isAuthenticated && (
                <Link
                  to="/login"
                  state={{ from: `/events/${eventId}` }}
                  className="mt-4 rounded-xl bg-indigo-600 px-4 py-2 text-xs font-semibold text-white hover:bg-indigo-500"
                >
                  Sign In to Lock Seats
                </Link>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
