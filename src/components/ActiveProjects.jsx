import React, { useEffect, useState } from 'react';
import { apiRequest, authMutation } from '../api/auth';
import { InvoiceCreator } from './Billing';
import { DocumentCreator } from './ProjectDocuments';
import { ProjectMessaging } from './ProjectCommunication';

const milestoneLabels = { TODO: 'To do', IN_PROGRESS: 'In progress', COMPLETED: 'Completed' };

function Progress({ project }) {
  return <div className="my-4">
    <div className="flex justify-between text-sm text-gray-300 mb-2"><span>{project.completedMilestones} of {project.totalMilestones} milestones completed</span><strong>{project.progress}%</strong></div>
    <div role="progressbar" aria-label="Milestone progress" aria-valuenow={project.progress} aria-valuemin={0} aria-valuemax={100} className="h-2 bg-gray-800 rounded overflow-hidden">
      <div className="h-full bg-gradient-to-r from-blue-500 to-emerald-400" style={{ width: project.progress + '%' }} />
    </div>
  </div>;
}

function Milestone({ milestone, children }) {
  return <article data-testid="milestone" className="p-4 rounded-xl border border-gray-700 bg-gray-800/30">
    <div className="flex justify-between flex-wrap gap-2">
      <h4 className="font-semibold break-words">{milestone.title}</h4>
      <span className="px-2 py-1 text-xs bg-gray-800 text-cyan-200 rounded">{milestoneLabels[milestone.status]}</span>
    </div>
    {milestone.description && <p className="text-gray-300 text-sm mt-2 whitespace-pre-wrap break-words">{milestone.description}</p>}
    {milestone.targetDate && <p className="text-xs text-gray-400 mt-2">Target date: {milestone.targetDate}</p>}
    {milestone.updateNotes && <p className="text-sm text-gray-300 mt-2 whitespace-pre-wrap break-words">Update: {milestone.updateNotes}</p>}
    {children}
  </article>;
}

function MilestoneEditor({ project, milestone, reload }) {
  const [notes, setNotes] = useState(milestone.updateNotes || '');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const advance = async () => {
    if (busy) return;
    setBusy(true); setError('');
    try {
      await authMutation('/api/admin/projects/' + project.id + '/milestones/' + milestone.id + '/status', {
        status: milestone.status === 'TODO' ? 'IN_PROGRESS' : 'COMPLETED', updateNotes: notes
      });
      reload();
    } catch (err) { setError(err.message); }
    finally { setBusy(false); }
  };
  return <Milestone milestone={milestone}>
    {milestone.status !== 'COMPLETED' && <div className="mt-3">
      <label className="block text-sm">Update notes (visible to client)
        <textarea value={notes} onChange={e => setNotes(e.target.value)} maxLength={1000} rows={2} className="block w-full bg-gray-900 rounded p-2 mt-1" />
      </label>
      {error && <p role="alert" className="text-rose-300 text-sm mt-2">{error}</p>}
      <button onClick={advance} disabled={busy} className="mt-2 px-4 py-2 bg-blue-700 rounded-lg text-sm">{milestone.status === 'TODO' ? 'Start Milestone' : 'Complete Milestone'}</button>
    </div>}
  </Milestone>;
}

function MilestoneForm({ project, reload }) {
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [date, setDate] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const submit = async e => {
    e.preventDefault();
    if (busy) return;
    setBusy(true); setError('');
    try {
      await authMutation('/api/admin/projects/' + project.id + '/milestones', { title, description, targetDate: date || null });
      setTitle(''); setDescription(''); setDate('');
      reload();
    } catch (err) { setError(err.message); }
    finally { setBusy(false); }
  };
  const input = 'block w-full bg-gray-800 border border-gray-700 rounded-lg p-2 mt-1';
  return <form onSubmit={submit} className="mt-4 border-t border-gray-700 pt-4 space-y-3">
    <h4 className="font-semibold">Add milestone</h4>
    <label className="block text-sm">Milestone title<input value={title} onChange={e => setTitle(e.target.value)} required maxLength={160} className={input} /></label>
    <label className="block text-sm">Milestone description<textarea value={description} onChange={e => setDescription(e.target.value)} maxLength={2000} rows={2} className={input} /></label>
    <label className="block text-sm">Milestone target date<input type="date" value={date} onChange={e => setDate(e.target.value)} className={input} /></label>
    {error && <p role="alert" className="text-rose-300">{error}</p>}
    <button type="submit" disabled={busy} className="px-4 py-2 bg-blue-600 rounded-lg font-semibold">Add Milestone</button>
  </form>;
}

function ProjectCard({ project, owner, editable, reload, onInvoiceCreated, onDocumentCreated }) {
  return <article data-testid="active-project" className="p-6 bg-gray-900 border border-gray-800 rounded-2xl">
    <h3 className="text-xl font-bold text-white break-words">{project.title}</h3>
    {owner && <p className="text-cyan-300 text-sm mt-1">{owner.company || owner.name} · {owner.email}</p>}
    <p className="text-gray-400 text-xs mt-1">Started {new Date(project.createdAt).toLocaleDateString()}</p>
    <Progress project={project} />
    {project.milestones.length === 0 && <p className="text-gray-400 text-sm">No milestones have been defined yet.</p>}
    <div className="space-y-3">
      {project.milestones.map(milestone => editable
        ? <MilestoneEditor key={milestone.id} project={project} milestone={milestone} reload={reload} />
        : <Milestone key={milestone.id} milestone={milestone} />)}
    </div>
    {editable && <MilestoneForm project={project} reload={reload} />}
    {editable && <InvoiceCreator project={project} onCreated={onInvoiceCreated} />}
    {editable && <DocumentCreator project={project} onCreated={onDocumentCreated} />}
    <ProjectMessaging project={project} admin={editable} />
  </article>;
}

function ActiveProjects({ admin = false, revision = 0, onInvoiceCreated, onDocumentCreated }) {
  const path = admin ? '/api/admin/projects' : '/api/pro/projects';
  const [page, setPage] = useState(0);
  const [refresh, setRefresh] = useState(0);
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const reload = () => setRefresh(n => n + 1);
  useEffect(() => {
    let active = true;
    setData(null); setError('');
    apiRequest(path + '?page=' + page + '&size=10')
      .then(result => { if (active) setData(result); })
      .catch(err => { if (active) setError(err.message); });
    return () => { active = false; };
  }, [path, page, refresh, revision]);
  return <section className="mb-8 mt-10">
    <div className="flex justify-between items-center mb-4"><h2 className="text-2xl font-bold">{admin ? 'Active client projects' : 'My active projects'}</h2><button onClick={reload} className="text-sm text-cyan-300">Refresh projects</button></div>
    {error && <p role="alert" className="text-rose-300">{error}</p>}
    {!data && !error && <p role="status">Loading projects…</p>}
    {data && <>
      {data.content.length === 0 && <p className="text-gray-400">No active projects yet. Accepted requests will appear here once started by an admin.</p>}
      <div className="grid lg:grid-cols-2 gap-4">
        {data.content.map(entry => {
          const project = admin ? entry.project : entry;
          return <ProjectCard key={project.id} project={project} owner={admin ? entry.owner : null} editable={admin} reload={reload} onInvoiceCreated={onInvoiceCreated} onDocumentCreated={onDocumentCreated} />;
        })}
      </div>
      <div className="flex justify-between items-center text-sm mt-4">
        <button disabled={page === 0} onClick={() => setPage(p => p - 1)} className="p-2 disabled:opacity-40">Previous</button>
        <span>Page {page + 1} of {Math.max(1, data.totalPages)}</span>
        <button disabled={page + 1 >= data.totalPages} onClick={() => setPage(p => p + 1)} className="p-2 disabled:opacity-40">Next</button>
      </div>
    </>}
  </section>;
}

export function ClientActiveProjects() { return <ActiveProjects />; }
export function AdminActiveProjects({ revision, onInvoiceCreated, onDocumentCreated }) { return <ActiveProjects admin revision={revision} onInvoiceCreated={onInvoiceCreated} onDocumentCreated={onDocumentCreated} />; }
