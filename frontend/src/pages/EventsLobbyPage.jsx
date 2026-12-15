import React, { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  Calendar,
  Clock,
  Flame,
  MapPin,
  PlusCircle,
  RefreshCw,
  Ticket,
} from 'lucide-react';
import { eventsApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { formatCountdownTo, formatCurrency, formatDateTime } from '../utils/formatters';

export default function EventsLobbyPage({ onOpenCreateEvent, refreshTrigger }) {
  const { isAdmin } = useAuth();
  const [events, setEvents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [nowMs, setNowMs] = useState(Date.now());

  const fetchEvents = useCallback(async (silent = false) => {
    if (!silent) setLoading(true);
    try {
      const data = await eventsApi.getAll();
      setEvents(data);
      setError('');
    } catch (err) {
      setError(err.message || 'Could not load events. Ensure the Spring Boot backend is running.');
    } finally {
      if (!silent) setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchEvents(false);
  }, [fetchEvents, refreshTrigger]);

  useEffect(() => {
    const pollId = setInterval(() => fetchEvents(true), 5000);
    const tickId = setInterval(() => setNowMs(Date.now()), 1000);
    return () => {
      clearInterval(pollId);
      clearInterval(tickId);
    };
  }, [fetchEvents]);

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6">
      {/* Hero Banner */}
      <div className="mb-8 flex flex-col justify-between gap-6 rounded-2xl border border-slate-800 bg-gradient-to-br from-slate-900 via-slate-900 to-indigo-950/60 p-6 sm:flex-row sm:items-center sm:p-8">
        <div>
          <div className="mb-2 inline-flex items-center gap-1.5 rounded-full border border-emerald-500/30 bg-emerald-500/10 px-3 py-1 text-xs font-semibold text-emerald-400">
            <Flame className="h-3.5 w-3.5" />
            <span>Distributed Redis Locks + Optimistic JPA + Idempotent Checkout</span>
          </div>
          <h1 className="text-2xl font-extrabold tracking-tight text-white sm:text-3xl">
            Live Flash-Sale Events Lobby
          </h1>
          <p className="mt-2 max-w-2xl text-sm text-slate-400">
            Select an active event to enter the interactive seat map. Seats are protected with a
            10-minute distributed hold so zero double-bookings can occur under heavy concurrency.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <button
            type="button"
            onClick={() => fetchEvents(false)}
            className="inline-flex items-center gap-2 rounded-xl border border-slate-700 bg-slate-900 px-4 py-2.5 text-sm font-medium text-slate-200 transition hover:bg-slate-800"
          >
            <RefreshCw className="h-4 w-4" />
            Refresh
          </button>
          {isAdmin && (
            <button
              type="button"
              onClick={onOpenCreateEvent}
              className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white shadow-lg shadow-indigo-600/25 transition hover:bg-indigo-500"
            >
              <PlusCircle className="h-4 w-4" />
              New Flash-Sale Event
            </button>
          )}
        </div>
      </div>

      {error && (
        <div className="mb-6 rounded-xl border border-rose-500/40 bg-rose-500/10 px-4 py-3 text-sm text-rose-300">
          {error}
        </div>
      )}

      {loading ? (
        <div className="grid gap-6 md:grid-cols-2">
          {[1, 2].map((n) => (
            <div
              key={n}
              className="h-64 animate-pulse rounded-2xl border border-slate-800 bg-slate-900/60"
            />
          ))}
        </div>
      ) : events.length === 0 ? (
        <div className="rounded-2xl border border-slate-800 bg-slate-900/60 p-12 text-center">
          <Ticket className="mx-auto mb-3 h-10 w-10 text-slate-500" />
          <h2 className="text-lg font-semibold text-white">No flash-sale events available</h2>
          <p className="mt-1 text-sm text-slate-400">
            Sign in as Admin to launch a new event with auto-generated seats.
          </p>
        </div>
      ) : (
        <div className="grid gap-6 md:grid-cols-2">
          {events.map((ev) => {
            const saleNotStarted = new Date(ev.saleStartTime).getTime() > nowMs;
            const countdownLabel = saleNotStarted
              ? `Sale opens in ${formatCountdownTo(ev.saleStartTime, nowMs)}`
              : `Event in ${formatCountdownTo(ev.eventDate, nowMs)}`;
            const soldPercent =
              ev.totalSeats > 0
                ? Math.round(((ev.bookedSeats + ev.lockedSeats) / ev.totalSeats) * 100)
                : 0;

            return (
              <div
                key={ev.id}
                className="group flex flex-col justify-between rounded-2xl border border-slate-800 bg-slate-900/80 p-6 transition hover:border-indigo-500/50 hover:bg-slate-900"
              >
                <div>
                  <div className="mb-3 flex items-center justify-between gap-2">
                    <span
                      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ${
                        saleNotStarted
                          ? 'bg-amber-500/15 text-amber-300'
                          : 'bg-emerald-500/15 text-emerald-300'
                      }`}
                    >
                      <span
                        className={`h-2 w-2 rounded-full ${
                          saleNotStarted ? 'bg-amber-400' : 'animate-pulse bg-emerald-400'
                        }`}
                      />
                      {saleNotStarted ? 'UPCOMING DROP' : 'FLASH SALE LIVE'}
                    </span>

                    <div className="inline-flex items-center gap-1.5 rounded-lg bg-slate-950 px-2.5 py-1 font-mono text-xs text-indigo-300">
                      <Clock className="h-3.5 w-3.5" />
                      <span>{countdownLabel}</span>
                    </div>
                  </div>

                  <h2 className="text-xl font-bold text-white group-hover:text-indigo-300 transition">
                    {ev.title}
                  </h2>

                  <div className="mt-3 space-y-1.5 text-sm text-slate-400">
                    <div className="flex items-center gap-2">
                      <MapPin className="h-4 w-4 text-slate-500" />
                      <span>{ev.venue}</span>
                    </div>
                    <div className="flex items-center gap-2">
                      <Calendar className="h-4 w-4 text-slate-500" />
                      <span>{formatDateTime(ev.eventDate)}</span>
                    </div>
                  </div>

                  {/* Live Inventory Counters */}
                  <div className="mt-5 rounded-xl border border-slate-800 bg-slate-950/70 p-3.5">
                    <div className="mb-2 flex items-center justify-between text-xs">
                      <span className="font-semibold text-emerald-400">
                        {ev.availableSeats} Available
                      </span>
                      <span className="text-amber-400">{ev.lockedSeats} Locked</span>
                      <span className="text-slate-400">
                        {ev.bookedSeats} / {ev.totalSeats} Booked
                      </span>
                    </div>
                    <div className="h-2 overflow-hidden rounded-full bg-slate-800">
                      <div
                        className="h-full rounded-full bg-gradient-to-r from-indigo-500 to-emerald-400 transition-all duration-500"
                        style={{ width: `${Math.min(100, soldPercent)}%` }}
                      />
                    </div>
                  </div>
                </div>

                <div className="mt-6 flex items-center justify-between border-t border-slate-800 pt-4">
                  <div>
                    <div className="text-xs text-slate-400">Ticket Price</div>
                    <div className="text-xl font-bold text-white">
                      {formatCurrency(ev.ticketPrice)}
                    </div>
                  </div>

                  <Link
                    to={`/events/${ev.id}`}
                    className="inline-flex items-center gap-2 rounded-xl bg-indigo-600 px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-indigo-500"
                  >
                    <span>Select Seats</span>
                    <ArrowRight className="h-4 w-4" />
                  </Link>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
