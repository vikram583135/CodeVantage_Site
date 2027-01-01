import React from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import PortalGate from './PortalGate';
import { ClientProjectRequests } from './ProjectRequests';
import { ClientActiveProjects } from './ActiveProjects';
import { ClientInvoices } from './Billing';

function ClientHome() {
  const { user } = useAuth();
  return <section className="container mx-auto px-6 py-12">
    <div className="rounded-3xl border border-blue-500/20 bg-gradient-to-br from-blue-950/40 to-gray-900 p-8 mb-8">
      <p className="text-blue-300 font-semibold mb-2">Pro Client</p>
      <h1 className="text-3xl md:text-4xl font-bold">{user.company}</h1>
      <p className="text-gray-400 mt-2">{user.name} · {user.email}</p>
    </div>
    <ClientProjectRequests />
    <ClientActiveProjects />
    <ClientInvoices />
    <div className="grid md:grid-cols-2 gap-5">
      {['Contracts & deliverables'].map(label => <article key={label} className="p-6 rounded-2xl border border-gray-800 bg-gray-900"><h2 className="text-lg font-bold">{label}</h2><p className="text-gray-400 mt-2">This feature is not yet connected to your account.</p></article>)}
    </div>
    <Link to="/contact" className="inline-block mt-8 px-6 py-3 rounded-xl bg-blue-600">Request a consultation</Link>
  </section>;
}

export default function ClientPortal() {
  return <PortalGate role="pro" title="Client Portal"><ClientHome /></PortalGate>;
}
