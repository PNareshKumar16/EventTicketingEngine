import React, { useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import AdminEventModal from './components/AdminEventModal';
import Navbar from './components/Navbar';
import { AuthProvider, useAuth } from './context/AuthContext';
import EventsLobbyPage from './pages/EventsLobbyPage';
import LoginRegisterPage from './pages/LoginRegisterPage';
import MyBookingsPage from './pages/MyBookingsPage';
import SeatSelectionPage from './pages/SeatSelectionPage';

function ProtectedRoute({ children }) {
  const { isAuthenticated } = useAuth();
  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }
  return children;
}

function AppShell() {
  const [createModalOpen, setCreateModalOpen] = useState(false);
  const [refreshTrigger, setRefreshTrigger] = useState(0);

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100">
      <Navbar onOpenCreateEvent={() => setCreateModalOpen(true)} />
      <main>
        <Routes>
          <Route
            path="/"
            element={
              <EventsLobbyPage
                onOpenCreateEvent={() => setCreateModalOpen(true)}
                refreshTrigger={refreshTrigger}
              />
            }
          />
          <Route path="/login" element={<LoginRegisterPage />} />
          <Route path="/events/:id" element={<SeatSelectionPage />} />
          <Route
            path="/bookings"
            element={
              <ProtectedRoute>
                <MyBookingsPage />
              </ProtectedRoute>
            }
          />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>

      <AdminEventModal
        isOpen={createModalOpen}
        onClose={() => setCreateModalOpen(false)}
        onCreated={() => setRefreshTrigger((prev) => prev + 1)}
      />
    </div>
  );
}

export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <AppShell />
      </AuthProvider>
    </BrowserRouter>
  );
}
