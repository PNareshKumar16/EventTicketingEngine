import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Calendar, CheckCircle2, KeyRound, MapPin, Ticket } from 'lucide-react';
import { bookingsApi } from '../api/client';
import { formatCurrency, formatDateTime } from '../utils/formatters';

export default function MyBookingsPage() {
  const [bookings, setBookings] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    bookingsApi
      .getMyBookings()
      .then((data) => {
        if (active) setBookings(data);
      })
      .catch((err) => {
        if (active) setError(err.message || 'Failed to load bookings');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  return (
    <div className="mx-auto max-w-5xl px-4 py-8 sm:px-6">
      <div className="mb-6 flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-white">My Bookings</h1>
          <p className="mt-1 text-sm text-slate-400">
            Confirmed tickets secured through atomic transactional checkout
          </p>
        </div>
        <Link
          to="/"
          className="rounded-xl border border-slate-700 bg-slate-900 px-4 py-2 text-sm font-medium text-slate-200 transition hover:bg-slate-800"
        >
          Browse Events
        </Link>
      </div>

      {error && (
        <div className="mb-5 rounded-xl border border-rose-500/40 bg-rose-500/10 px-4 py-3 text-sm text-rose-300">
          {error}
        </div>
      )}

      {loading ? (
        <div className="space-y-4">
          {[1, 2].map((n) => (
            <div
              key={n}
              className="h-32 animate-pulse rounded-2xl border border-slate-800 bg-slate-900/60"
            />
          ))}
        </div>
      ) : bookings.length === 0 ? (
        <div className="rounded-2xl border border-slate-800 bg-slate-900/70 p-12 text-center">
          <Ticket className="mx-auto mb-3 h-10 w-10 text-slate-500" />
          <h2 className="text-lg font-semibold text-white">No tickets booked yet</h2>
          <p className="mt-1 text-sm text-slate-400">
            Head over to the Events Lobby and lock your first seat.
          </p>
          <Link
            to="/"
            className="mt-5 inline-block rounded-xl bg-indigo-600 px-5 py-2.5 text-sm font-semibold text-white hover:bg-indigo-500"
          >
            Explore Events
          </Link>
        </div>
      ) : (
        <div className="space-y-4">
          {bookings.map((booking) => (
            <div
              key={booking.id}
              className="flex flex-col justify-between gap-4 rounded-2xl border border-slate-800 bg-slate-900/80 p-5 sm:flex-row sm:items-center"
            >
              <div className="space-y-2">
                <div className="flex flex-wrap items-center gap-2.5">
                  <span className="inline-flex items-center gap-1 rounded-full bg-emerald-500/15 px-2.5 py-0.5 text-xs font-semibold text-emerald-300">
                    <CheckCircle2 className="h-3.5 w-3.5" />
                    {booking.status}
                  </span>
                  <span className="rounded-lg bg-indigo-500/15 px-2.5 py-0.5 font-mono text-xs font-bold text-indigo-300">
                    Seat {booking.seatNumber}
                  </span>
                  <span className="font-mono text-xs text-slate-500">Booking #{booking.id}</span>
                </div>

                <h2 className="text-lg font-bold text-white">{booking.eventTitle}</h2>

                <div className="flex flex-wrap gap-x-5 gap-y-1 text-xs text-slate-400">
                  <span className="inline-flex items-center gap-1.5">
                    <MapPin className="h-3.5 w-3.5 text-slate-500" />
                    {booking.venue}
                  </span>
                  {booking.eventDate && (
                    <span className="inline-flex items-center gap-1.5">
                      <Calendar className="h-3.5 w-3.5 text-slate-500" />
                      {formatDateTime(booking.eventDate)}
                    </span>
                  )}
                </div>

                <div className="flex items-center gap-1.5 font-mono text-[11px] text-slate-500">
                  <KeyRound className="h-3 w-3" />
                  <span>Idempotency-Key: {booking.idempotencyKey}</span>
                </div>
              </div>

              <div className="flex flex-row items-center justify-between border-t border-slate-800 pt-3 sm:flex-col sm:items-end sm:border-t-0 sm:pt-0">
                <div className="text-xl font-bold text-white">
                  {formatCurrency(booking.totalAmount)}
                </div>
                <div className="text-xs text-slate-500">
                  Booked {formatDateTime(booking.createdAt)}
                </div>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
