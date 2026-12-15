import React, { useState } from 'react';
import { Calendar, DollarSign, Grid3X3, MapPin, X } from 'lucide-react';
import { eventsApi } from '../api/client';

function toLocalInputValue(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(
    date.getHours()
  )}:${pad(date.getMinutes())}`;
}

export default function AdminEventModal({ isOpen, onClose, onCreated }) {
  const now = new Date();
  const defaultEventDate = new Date(now.getTime() + 7 * 24 * 60 * 60 * 1000);
  const defaultSaleStart = new Date(now.getTime() - 60 * 1000);

  const [title, setTitle] = useState('');
  const [venue, setVenue] = useState('');
  const [eventDate, setEventDate] = useState(toLocalInputValue(defaultEventDate));
  const [saleStartTime, setSaleStartTime] = useState(toLocalInputValue(defaultSaleStart));
  const [totalSeats, setTotalSeats] = useState(40);
  const [ticketPrice, setTicketPrice] = useState('149.00');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  if (!isOpen) return null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      const payload = {
        title: title.trim(),
        venue: venue.trim(),
        eventDate: new Date(eventDate).toISOString(),
        saleStartTime: new Date(saleStartTime).toISOString(),
        totalSeats: Number(totalSeats),
        ticketPrice: Number(ticketPrice),
      };
      const created = await eventsApi.createAdminEvent(payload);
      setTitle('');
      setVenue('');
      onCreated?.(created);
      onClose();
    } catch (err) {
      setError(err.message || 'Failed to create event');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/80 p-4 backdrop-blur-sm">
      <div className="w-full max-w-lg rounded-2xl border border-slate-800 bg-slate-900 p-6 shadow-2xl">
        <div className="mb-5 flex items-center justify-between">
          <div>
            <h2 className="text-lg font-bold text-white">Create Flash-Sale Event</h2>
            <p className="text-xs text-slate-400">
              Auto-generates seat grid (10 seats per row, e.g., A1–A10, B1–B10)
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 transition hover:bg-slate-800 hover:text-white"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {error && (
          <div className="mb-4 rounded-xl border border-rose-500/40 bg-rose-500/10 px-4 py-2.5 text-sm text-rose-300">
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="mb-1.5 block text-xs font-medium text-slate-300">Event Title</label>
            <input
              type="text"
              required
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g., CyberSynth Arena World Tour"
              className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-indigo-500 focus:outline-none"
            />
          </div>

          <div>
            <label className="mb-1.5 block text-xs font-medium text-slate-300">
              <MapPin className="mr-1 inline h-3.5 w-3.5 text-indigo-400" />
              Venue
            </label>
            <input
              type="text"
              required
              value={venue}
              onChange={(e) => setVenue(e.target.value)}
              placeholder="e.g., O2 Arena, London"
              className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white placeholder-slate-500 focus:border-indigo-500 focus:outline-none"
            />
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1.5 block text-xs font-medium text-slate-300">
                <Calendar className="mr-1 inline h-3.5 w-3.5 text-indigo-400" />
                Event Date & Time
              </label>
              <input
                type="datetime-local"
                required
                value={eventDate}
                onChange={(e) => setEventDate(e.target.value)}
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2.5 text-sm text-white focus:border-indigo-500 focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1.5 block text-xs font-medium text-slate-300">
                <Calendar className="mr-1 inline h-3.5 w-3.5 text-amber-400" />
                Flash Sale Start Time
              </label>
              <input
                type="datetime-local"
                required
                value={saleStartTime}
                onChange={(e) => setSaleStartTime(e.target.value)}
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3 py-2.5 text-sm text-white focus:border-indigo-500 focus:outline-none"
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-4">
            <div>
              <label className="mb-1.5 block text-xs font-medium text-slate-300">
                <Grid3X3 className="mr-1 inline h-3.5 w-3.5 text-emerald-400" />
                Total Seats (1–260)
              </label>
              <input
                type="number"
                min={1}
                max={260}
                required
                value={totalSeats}
                onChange={(e) => setTotalSeats(e.target.value)}
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white focus:border-indigo-500 focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1.5 block text-xs font-medium text-slate-300">
                <DollarSign className="mr-1 inline h-3.5 w-3.5 text-emerald-400" />
                Ticket Price (USD)
              </label>
              <input
                type="number"
                min="0.01"
                step="0.01"
                required
                value={ticketPrice}
                onChange={(e) => setTicketPrice(e.target.value)}
                className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-white focus:border-indigo-500 focus:outline-none"
              />
            </div>
          </div>

          <div className="flex items-center justify-end gap-3 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="rounded-xl border border-slate-700 px-4 py-2.5 text-sm font-medium text-slate-300 transition hover:bg-slate-800"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="rounded-xl bg-indigo-600 px-5 py-2.5 text-sm font-semibold text-white transition hover:bg-indigo-500 disabled:opacity-50"
            >
              {submitting ? 'Creating Event...' : 'Create Event & Generate Seats'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
