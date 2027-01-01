import React from 'react';
import { useAuth } from '../context/AuthContext';
import { Link } from 'react-router-dom';

export default function PortalGate({ role, title, children }) {
  const { user, loading, openAuthModal, sessionError, refreshSession } = useAuth();
  if (loading) return <div className="container mx-auto px-6 py-24 text-center" role="status">Checking your session…</div>;
  if (sessionError) return <div className="container mx-auto px-6 py-24 text-center">
    <h1 className="text-3xl font-bold mb-4">Unable to verify your session</h1>
    <button className="px-6 py-3 rounded-xl bg-blue-600" onClick={refreshSession}>Try again</button>
  </div>;
  if (!user) return <div className="container mx-auto px-6 py-24 text-center">
    <h1 className="text-3xl font-bold mb-4">{title}</h1>
    <p className="text-gray-400 mb-6">Sign in to your account to access this portal.</p>
    <button className="px-6 py-3 rounded-xl bg-blue-600 font-semibold" onClick={() => openAuthModal('login')}>Sign In</button>
  </div>;
  if (user.role !== role) return <div className="container mx-auto px-6 py-24 text-center">
    <h1 className="text-3xl font-bold mb-4">Access denied</h1>
    <p className="text-gray-400 mb-6">Your account does not have permission to access {title}.</p>
    <Link className="px-6 py-3 rounded-xl bg-blue-600 inline-block" to={user.role === 'nano' ? '/student-hub' : user.role === 'pro' ? '/client-portal' : '/admin'}>My Portal</Link>
  </div>;
  return children;
}
