import React, {useEffect,useState,useRef} from 'react';
import {apiRequest,authMutation,authUpload} from '../api/auth';
const accept='.pdf,.png,.jpg,.jpeg';
const input='block w-full p-2 rounded-lg bg-gray-800 border border-gray-700 mt-1';
export function DocumentCreator({project,onCreated}){
  const [title,setTitle]=useState(''),[kind,setKind]=useState('DELIVERABLE'),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const file=useRef(null);
  const submit=async e=>{
    e.preventDefault();if(busy)return;setBusy(true);setError('');
    try{
      const body=new FormData();body.append('title',title);body.append('kind',kind);body.append('file',file.current.files[0]);
      await authUpload('/api/admin/projects/'+project.id+'/documents',body);
      setTitle('');file.current.value='';onCreated();
    }catch(err){setError(err.message);}finally{setBusy(false);}
  };
  return <details className="mt-4 border-t border-gray-700 pt-4"><summary className="cursor-pointer text-cyan-300 font-semibold">Publish document</summary>
    <form aria-label="Publish document" onSubmit={submit} className="space-y-3 mt-3">
      <label className="block text-sm">Document title<input className={input} value={title} maxLength={160} required onChange={e=>setTitle(e.target.value)}/></label>
      <label className="block text-sm">Document type<select className={input} value={kind} onChange={e=>setKind(e.target.value)}><option value="DELIVERABLE">Deliverable</option><option value="CONTRACT">Contract</option></select></label>
      <label className="block text-sm">Document file (PDF, PNG, JPEG; max 5 MB)<input className={input} type="file" accept={accept} required ref={file}/></label>
      <p className="text-gray-400 text-xs">Publishing shares the file only with this project's client.</p>
      {error&&<p role="alert" className="text-rose-300">{error}</p>}
      <button type="submit" disabled={busy} className="px-4 py-2 bg-blue-600 rounded-lg">Publish Document</button>
    </form>
  </details>;
}

function DocCard({entry,admin,reload}){
  const {document:d,projectTitle}=entry;const latest=d.versions[0];
  const [notes,setNotes]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const file=useRef(null);
  const revision=async e=>{
    e.preventDefault();if(busy)return;setBusy(true);setError('');
    try{const body=new FormData();body.append('file',file.current.files[0]);await authUpload('/api/admin/documents/'+d.id+'/revisions',body);reload();}
    catch(err){setError(err.message);}finally{setBusy(false);}
  };
  const acknowledge=async e=>{
    e.preventDefault();if(busy)return;setBusy(true);setError('');
    try{await authMutation('/api/pro/documents/'+latest.id+'/acknowledge',{feedback:notes});reload();}
    catch(err){setError(err.message);}finally{setBusy(false);}
  };
  return <article data-testid="project-document" className="p-6 rounded-2xl border border-gray-800 bg-gray-900">
    <div className="flex justify-between gap-3 flex-wrap"><h3 className="text-lg font-bold">{d.title}</h3><span className="text-cyan-300 text-xs">{d.kind==='CONTRACT'?'Contract':'Deliverable'}</span></div>
    <p className="text-gray-400 text-sm mt-2">{projectTitle}</p>
    <div className="space-y-3 mt-4">{d.versions.map((v,index)=><div key={v.id} className="p-3 bg-gray-800 rounded-xl">
      <div className="flex justify-between flex-wrap gap-2"><span className="font-semibold">Revision {v.revision}{index===0?' · Latest':''}</span><a className="text-cyan-300 underline" href={'/api/'+(admin?'admin':'pro')+'/documents/'+v.id+'/download'} download={v.filename}>Download</a></div>
      <p className="text-xs text-gray-300 break-all mt-1">{v.filename} · {Math.ceil(v.sizeBytes/1024)} KB</p>
      <p className="text-xs text-gray-400 mt-1">{v.acknowledgedAt?'Acknowledged':'Awaiting acknowledgement'}</p>
      {v.feedback&&<p className="text-sm text-gray-200 mt-2 whitespace-pre-wrap">Feedback: {v.feedback}</p>}
    </div>)}</div>
    {admin&&<form aria-label="Publish revision" onSubmit={revision} className="mt-4 space-y-3">
      <label className="block text-sm">New revision file<input type="file" accept={accept} required className={input} ref={file}/></label>
      <button type="submit" disabled={busy} className="px-4 py-2 bg-blue-700 rounded-lg">Publish Revision</button>
    </form>}
    {!admin&&latest&&!latest.acknowledgedAt&&<form onSubmit={acknowledge} className="mt-4 space-y-3">
      <label className="block text-sm">Acknowledgement feedback (optional)<textarea rows={2} maxLength={1000} value={notes} onChange={e=>setNotes(e.target.value)} className={input}/></label>
      <p className="text-xs text-gray-400">Acknowledges receipt of this revision, not a legal signature or approval.</p>
      <button type="submit" disabled={busy} className="px-4 py-2 bg-emerald-700 rounded-lg">Acknowledge Receipt</button>
    </form>}
    {error&&<p role="alert" className="text-rose-300 mt-2">{error}</p>}
  </article>;
}
function DocList({admin=false,revision=0}){
  const [page,setPage]=useState(0),[refresh,setRefresh]=useState(0),[data,setData]=useState(null),[error,setError]=useState('');
  const path=admin?'/api/admin/documents':'/api/pro/documents';
  const reload=()=>setRefresh(n=>n+1);
  useEffect(()=>{let active=true;setData(null);setError('');apiRequest(path+'?page='+page+'&size=10').then(r=>{if(active)setData(r);}).catch(e=>{if(active)setError(e.message);});return()=>{active=false;};},[path,page,refresh,revision]);
  return <section className="my-10"><div className="flex justify-between gap-3 items-center mb-4"><h2 className="text-2xl font-bold">{admin?'Project documents & deliverables':'My contracts & deliverables'}</h2><button onClick={reload} className="text-cyan-300 text-sm">Refresh documents</button></div>
    {error&&<p role="alert" className="text-rose-300">{error}</p>}
    {!data&&!error&&<p role="status">Loading documents…</p>}
    {data&&<>
      {data.content.length===0&&<p className="text-gray-400">No documents published yet.</p>}
      <div className="grid lg:grid-cols-2 gap-4">{data.content.map(entry=><DocCard key={entry.document.id} entry={entry} admin={admin} reload={reload}/>)}</div>
      <div className="flex justify-between mt-4 text-sm"><button disabled={page===0} onClick={()=>setPage(p=>p-1)}>Previous</button><span>Page {page+1} of {Math.max(1,data.totalPages)}</span><button disabled={page+1>=data.totalPages} onClick={()=>setPage(p=>p+1)}>Next</button></div>
    </>}
  </section>;
}
export function ClientDocuments(){return <DocList />;}
export function AdminDocuments({revision}){return <DocList admin revision={revision}/>;}
