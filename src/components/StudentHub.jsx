import React from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import PortalGate from './PortalGate';

function StudentHome() {
  const { user } = useAuth();
  return <section className="container mx-auto px-6 py-12">
    <div className="rounded-3xl border border-purple-500/20 bg-gradient-to-br from-purple-950/40 to-gray-900 p-8 mb-8">
      <p className="text-purple-300 font-semibold mb-2">Nano Student</p>
      <h1 className="text-3xl md:text-4xl font-bold">Welcome, {user.name}</h1>
      <p className="text-gray-400 mt-2">{user.email} · {user.stream || 'Learning stream not selected'}</p>
    </div>
    <div className="grid md:grid-cols-3 gap-5">
      {['Learning progress','Certificates','Internship applications'].map(label => <article key={label} className="p-6 rounded-2xl border border-gray-800 bg-gray-900"><h2 className="text-lg font-bold">{label}</h2><p className="text-gray-400 mt-2">This feature is not yet connected to your account.</p></article>)}
    </div>
    <Link to="/academy" className="inline-block mt-8 px-6 py-3 rounded-xl bg-purple-600">Explore learning tracks</Link>
  </section>;
}

export default function StudentHub() {
  return <PortalGate role="nano" title="Student Hub"><StudentHome /></PortalGate>;
}
