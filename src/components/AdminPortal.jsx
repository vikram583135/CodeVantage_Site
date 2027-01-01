import React, { useEffect, useState } from 'react';
import { apiRequest } from '../api/auth';
import PortalGate from './PortalGate';
import { AdminProjectRequests } from './ProjectRequests';
import { AdminActiveProjects } from './ActiveProjects';
import { AdminInvoices } from './Billing';
import { AdminDocuments } from './ProjectDocuments';
import { Notifications } from './ProjectCommunication';
import { AdminLearning } from './NanoLearning';
import { AdminJudgeQueue } from './NanoSubmissions';
import { AdminCoding } from './NanoCoding';
import { AdminAssessments } from './NanoAssessments';
import { AdminCertificates } from './NanoCertificates';
import { AdminResources, AdminOpportunities } from './NanoResources';

function Accounts() {
  const [page, setPage] = useState(0);
  const [projectRevision, setProjectRevision] = useState(0);
  const [invoiceRevision, setInvoiceRevision] = useState(0);
  const [documentRevision, setDocumentRevision] = useState(0);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => {
    let active = true;
    setError('');
    setResult(null);
    apiRequest('/api/admin/accounts?page=' + page + '&size=20')
      .then(data => { if (active) setResult(data); })
      .catch(err => { if (active) setError(err.message); });
    return () => { active = false; };
  }, [page]);

  return <section className="container mx-auto px-6 py-12">
    <h1 className="text-4xl font-bold text-cyan-300 mb-3">Admin Portal</h1>
    <p className="text-gray-400 mb-8">Manage platform accounts and review proposals. This portal is restricted to administrators.</p>
    <Notifications admin />
    {error && <p role="alert" className="text-rose-300">{error}</p>}
    {!result && !error && <p role="status">Loading accounts…</p>}
    {result && <div className="bg-gray-900 border border-gray-800 rounded-2xl p-5 overflow-x-auto">
      <table className="w-full text-left text-sm">
        <thead><tr>{['Name','Email','Role','Company or stream'].map(label => <th key={label} className="p-3 border-b border-gray-700">{label}</th>)}</tr></thead>
        <tbody>{result.content.map(account => <tr key={account.id} className="border-b border-gray-800">
          <td className="p-3">{account.name}</td><td className="p-3">{account.email}</td><td className="p-3 uppercase">{account.role}</td><td className="p-3">{account.company || account.stream || '—'}</td>
        </tr>)}</tbody>
      </table>
      <div className="flex justify-between items-center mt-4">
        <button disabled={page === 0} onClick={() => setPage(p => p - 1)} className="p-2 disabled:opacity-40">Previous</button>
        <span>Page {page + 1} of {Math.max(1, result.totalPages)}</span>
        <button disabled={page + 1 >= result.totalPages} onClick={() => setPage(p => p + 1)} className="p-2 disabled:opacity-40">Next</button>
      </div>
    </div>}
    <AdminProjectRequests onProjectStarted={() => setProjectRevision(n => n + 1)} />
    <AdminActiveProjects revision={projectRevision} onInvoiceCreated={() => setInvoiceRevision(n => n + 1)} onDocumentCreated={() => setDocumentRevision(n => n + 1)} />
    <AdminInvoices revision={invoiceRevision} />
    <AdminDocuments revision={documentRevision} />
    <AdminLearning />
    <AdminAssessments />
    <AdminCoding />
    <AdminJudgeQueue />
    <AdminCertificates />
    <AdminResources />
    <AdminOpportunities />
  </section>;
}

export default function AdminPortal() {
  return <PortalGate role="admin" title="Admin Portal"><Accounts /></PortalGate>;
}
