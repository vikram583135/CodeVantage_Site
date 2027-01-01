import React, { useEffect, useState } from 'react';
import { apiRequest, authMutation } from '../api/auth';

const label = { SUBMITTED: 'Submitted', UNDER_REVIEW: 'Under review', ACCEPTED: 'Accepted', DECLINED: 'Declined' };
const color = { SUBMITTED: 'bg-blue-950 text-blue-200', UNDER_REVIEW: 'bg-amber-950 text-amber-200', ACCEPTED: 'bg-emerald-950 text-emerald-200', DECLINED: 'bg-rose-950 text-rose-200' };
const money = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 });

function useRequests(path) {
  const [page, setPage] = useState(0);
  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => {
    let active = true;
    setResult(null);
    setError('');
    apiRequest(path + '?page=' + page + '&size=10')
      .then(value => { if (active) setResult(value); })
      .catch(err => { if (active) setError(err.message); });
    return () => { active = false; };
  }, [path, page, revision]);
  const reload = () => setRevision(value => value + 1);
  const newest = () => { setPage(0); reload(); };
  return { page, setPage, result, error, reload, newest };
}

function RequestCard({ request, children, owner }) {
  return <article className="p-5 bg-gray-900 border border-gray-800 rounded-2xl" data-testid="project-request">
    <div className="flex flex-wrap justify-between items-start gap-3">
      <h3 className="text-xl font-bold break-all">{request.title}</h3>
      <span className={'px-3 py-1 rounded-full text-xs font-semibold ' + color[request.status]}>{label[request.status]}</span>
    </div>
    {owner && <p className="text-sm text-cyan-300 mt-2">{owner.company || owner.name} · {owner.email}</p>}
    <p className="text-gray-300 whitespace-pre-wrap break-words mt-3">{request.description}</p>
    <dl className="flex flex-wrap gap-5 my-4 text-sm text-gray-400">
      <div><dt>Budget</dt><dd className="text-white">{request.budgetInr ? money.format(request.budgetInr) : 'Not provided'}</dd></div>
      <div><dt>Target date</dt><dd className="text-white">{request.targetDate || 'Flexible'}</dd></div>
      <div><dt>Submitted</dt><dd className="text-white">{new Date(request.createdAt).toLocaleDateString()}</dd></div>
    </dl>
    {request.reviewNotes && <div className="bg-gray-800 rounded-xl p-3"><p className="text-xs text-gray-400">Admin feedback</p><p className="mt-1 whitespace-pre-wrap break-words">{request.reviewNotes}</p></div>}
    {children}
  </article>;
}

function RequestResults({ state, render }) {
  return <>
    {state.error && <p role="alert" className="text-rose-300">{state.error} <button onClick={state.reload} className="underline">Retry</button></p>}
    {!state.result && !state.error && <p role="status">Loading requests…</p>}
    {state.result && <>
      {state.result.content.length === 0 && <p className="text-gray-400">No project requests yet.</p>}
      <div className="grid gap-4">{state.result.content.map(render)}</div>
      <div className="flex items-center justify-between mt-4 text-sm">
        <button disabled={state.page === 0} onClick={() => state.setPage(p => p - 1)} className="p-2 disabled:opacity-40">Previous</button>
        <span>Page {state.page + 1} of {Math.max(1, state.result.totalPages)}</span>
        <button disabled={state.page + 1 >= state.result.totalPages} onClick={() => state.setPage(p => p + 1)} className="p-2 disabled:opacity-40">Next</button>
      </div>
    </>}
  </>;
}

export function ClientProjectRequests() {
  const state = useRequests('/api/pro/project-requests');
  const [form, setForm] = useState({ title: '', description: '', budgetInr: '', targetDate: '' });
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const change = event => setForm(value => ({ ...value, [event.target.name]: event.target.value }));
  const submit = async event => {
    event.preventDefault();
    if (submitting) return;
    setSubmitting(true);
    setError('');
    setSuccess('');
    try {
      await authMutation('/api/pro/project-requests', {
        ...form, budgetInr: form.budgetInr ? Number(form.budgetInr) : null,
        targetDate: form.targetDate || null
      });
      setForm({ title: '', description: '', budgetInr: '', targetDate: '' });
      setSuccess('Request submitted successfully.');
      state.newest();
    } catch (err) { setError(err.message); }
    finally { setSubmitting(false); }
  };

  const input = 'w-full p-3 rounded-xl bg-gray-800 border border-gray-700 text-white';
  return <div className="grid lg:grid-cols-2 gap-8 mb-8">
    <form onSubmit={submit} className="p-6 rounded-2xl bg-gray-900 border border-blue-500/20 space-y-4">
      <h2 className="text-2xl font-bold">Request a software project</h2>
      <p className="text-gray-400 text-sm">Share the problem, expected deliverables, budget and deadline. An administrator will review your request.</p>
      <label className="block"><span className="block mb-1">Project title</span><input className={input} required maxLength={160} name="title" value={form.title} onChange={change} /></label>
      <label className="block"><span className="block mb-1">Project description</span><textarea className={input} rows={5} required maxLength={4000} name="description" value={form.description} onChange={change} /></label>
      <label className="block"><span className="block mb-1">Budget in INR (optional)</span><input className={input} type="number" min="1" max="1000000000" step="1" name="budgetInr" value={form.budgetInr} onChange={change} /></label>
      <label className="block"><span className="block mb-1">Target date (optional)</span><input className={input} type="date" name="targetDate" value={form.targetDate} onChange={change} /></label>
      {error && <p role="alert" className="text-rose-300">{error}</p>}
      {success && <p role="status" className="text-emerald-300">{success}</p>}
      <button disabled={submitting} className="w-full px-6 py-3 rounded-xl bg-blue-600 font-semibold disabled:opacity-50" type="submit">{submitting ? 'Submitting…' : 'Submit Project Request'}</button>
    </form>
    <section>
      <div className="flex items-center justify-between mb-4"><h2 className="text-2xl font-bold">My requests</h2><button onClick={state.reload} className="text-sm text-cyan-300">Refresh</button></div>
      <RequestResults state={state} render={request => <RequestCard key={request.id} request={request} />} />
    </section>
  </div>;
}

function ReviewCard({ entry, reload, onProjectStarted }) {
  const { request, owner, projectId } = entry;
  const [notes, setNotes] = useState(request.reviewNotes || '');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const review = async status => {
    if (busy) return;
    if (status === 'DECLINED' && !notes.trim()) { setError('Provide a reason for declining.'); return; }
    setBusy(true);
    setError('');
    try {
      await authMutation('/api/admin/project-requests/' + request.id + '/review', { status, reviewNotes: notes });
      reload();
    } catch (err) { setError(err.message); }
    finally { setBusy(false); }
  };
  const startProject = async () => {
    if (busy) return;
    setBusy(true); setError('');
    try {
      await authMutation('/api/admin/project-requests/' + request.id + '/start-project');
      onProjectStarted();
      reload();
    } catch (err) { setError(err.message); }
    finally { setBusy(false); }
  };
  return <RequestCard request={request} owner={owner}>
    {request.status === 'ACCEPTED' && <div className="mt-4">
      {projectId ? <p className="text-emerald-300 text-sm">Project started</p> : <button onClick={startProject} disabled={busy} className="px-4 py-2 bg-blue-600 rounded-lg">Start Project</button>}
      {error && <p role="alert" className="text-rose-300">{error}</p>}
    </div>}
    {['SUBMITTED', 'UNDER_REVIEW'].includes(request.status) && <div className="mt-4 border-t border-gray-800 pt-4 space-y-2">
      <label className="block"><span className="block text-sm text-gray-300 mb-1">Feedback visible to client</span><textarea rows={3} maxLength={1000} value={notes} onChange={event => setNotes(event.target.value)} className="w-full p-3 rounded-xl bg-gray-800 border border-gray-700" /></label>
      {error && <p role="alert" className="text-rose-300">{error}</p>}
      {request.status === 'SUBMITTED'
        ? <button disabled={busy} onClick={() => review('UNDER_REVIEW')} className="px-4 py-2 rounded-lg bg-amber-700">Start Review</button>
        : <div className="flex gap-3">
          <button disabled={busy} onClick={() => review('ACCEPTED')} className="px-4 py-2 rounded-lg bg-emerald-700">Accept Request</button>
          <button disabled={busy} onClick={() => review('DECLINED')} className="px-4 py-2 rounded-lg bg-rose-700">Decline Request</button>
        </div>}
    </div>}
  </RequestCard>;
}

export function AdminProjectRequests({ onProjectStarted }) {
  const state = useRequests('/api/admin/project-requests');
  return <section className="mt-10">
    <div className="flex items-center justify-between mb-4"><h2 className="text-2xl font-bold">Client project requests</h2><button onClick={state.reload} className="text-sm text-cyan-300">Refresh</button></div>
    <RequestResults state={state} render={entry => <ReviewCard key={entry.request.id} entry={entry} reload={state.reload} onProjectStarted={onProjectStarted} />} />
  </section>;
}
