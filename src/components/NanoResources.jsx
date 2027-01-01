import React,{useEffect,useState} from 'react';
import {apiRequest,authMutation} from '../api/auth';
const input='block w-full bg-gray-800 border border-gray-700 rounded-lg p-2 mt-1';
function usePage(path,size=10){
  const [page,setPage]=useState(0),[data,setData]=useState(null),[error,setError]=useState(''),[revision,setRevision]=useState(0);
  useEffect(()=>{let live=true;setData(null);setError('');apiRequest(path+'?page='+page+'&size='+size).then(r=>{if(live)setData(r);}).catch(e=>{if(live)setError(e.message);});return()=>{live=false;};},[path,page,size,revision]);
  return {page,setPage,data,error,reload:()=>setRevision(n=>n+1),first:()=>{setPage(0);setRevision(n=>n+1);}};
}
function Pager({state}){return state.data&&<div className="flex justify-between text-sm mt-4"><button disabled={state.page===0} onClick={()=>state.setPage(p=>p-1)}>Previous</button><span>Page {state.page+1} of {Math.max(1,state.data.totalPages)}</span><button disabled={state.page+1>=state.data.totalPages} onClick={()=>state.setPage(p=>p+1)}>Next</button></div>;}
function ResourceCard({resource,admin=false,reload}){
  const [busy,setBusy]=useState(false),[error,setError]=useState('');
  const toggle=async()=>{setBusy(true);setError('');try{await authMutation('/api/admin/learning/resources/'+resource.id+'/visibility',{published:!resource.published});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <article data-testid="nano-resource" className="p-5 bg-gray-900 border border-gray-800 rounded-xl"><h3 className="text-lg font-bold">{resource.title}</h3><p className="text-xs text-purple-300 mt-1">{resource.kind} · {resource.trackTitle||'All Nano students'}{admin?' · '+(resource.published?'Published':'Draft'):''}</p><p className="text-gray-300 whitespace-pre-wrap break-words mt-3">{resource.description}</p>
    <a href={resource.url} target="_blank" rel="noopener noreferrer" className="text-cyan-300 underline inline-block mt-4">Open Resource</a>
    {admin&&<button disabled={busy} onClick={toggle} className="block mt-4 px-4 py-2 bg-purple-700 rounded-lg">{resource.published?'Unpublish Resource':'Publish Resource'}</button>}
    {error&&<p role="alert" className="text-rose-300">{error}</p>}</article>;
}
export function StudentResources(){
  const state=usePage('/api/nano/learning/resources');
  return <section className="my-10"><div className="flex justify-between gap-3"><h2 className="text-2xl font-bold">Resource vault</h2><button onClick={state.reload} className="text-cyan-300 text-sm">Refresh resources</button></div><p className="text-gray-400 text-sm my-3">Curated external resources for your enrolled tracks and all Nano students.</p>
    {state.error&&<p role="alert" className="text-rose-300">{state.error}</p>}{state.data?.content.length===0&&<p className="text-gray-400">No published resources yet.</p>}
    {state.data&&<div className="grid md:grid-cols-2 gap-4">{state.data.content.map(r=><ResourceCard key={r.id} resource={r}/>)}</div>}<Pager state={state}/></section>;
}
export function AdminResources(){
  const state=usePage('/api/admin/learning/resources'),tracks=usePage('/api/admin/learning/tracks',50);
  const [form,setForm]=useState({title:'',description:'',url:'',kind:'ARTICLE',trackId:''}),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const change=e=>setForm(old=>({...old,[e.target.name]:e.target.value}));
  const create=async e=>{e.preventDefault();if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/resources',{...form,trackId:form.trackId||null});setForm({title:'',description:'',url:'',kind:'ARTICLE',trackId:''});state.first();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <section className="my-10"><h2 className="text-2xl font-bold mb-4">Manage Nano resources</h2>
    <form onSubmit={create} className="p-6 bg-gray-900 border border-gray-800 rounded-xl space-y-3"><div className="flex justify-between"><h3 className="font-bold">Create resource draft</h3><button type="button" onClick={tracks.reload} className="text-cyan-300 text-sm">Refresh resource tracks</button></div>
      <label className="block">Resource title<input name="title" value={form.title} onChange={change} required maxLength={160} className={input}/></label>
      <label className="block">Resource description<textarea name="description" value={form.description} onChange={change} maxLength={1000} className={input}/></label>
      <label className="block">Resource URL (HTTPS)<input type="url" name="url" value={form.url} onChange={change} required maxLength={2000} className={input}/></label>
      <label className="block">Resource type<select name="kind" value={form.kind} onChange={change} className={input}>{['ARTICLE','VIDEO','DOCUMENT','REFERENCE'].map(v=><option key={v} value={v}>{v}</option>)}</select></label>
      <label className="block">Resource track<select aria-label="Resource track" name="trackId" value={form.trackId} onChange={change} className={input}><option value="">All Nano students</option>{tracks.data?.content.filter(t=>t.published).map(t=><option key={t.id} value={t.id}>{t.title}</option>)}</select></label>
      <p className="text-xs text-gray-400">Use only approved HTTPS links. Do not include private credentials or signed access tokens.</p>
      {error&&<p role="alert" className="text-rose-300">{error}</p>}<button type="submit" disabled={busy} className="px-4 py-2 bg-purple-600 rounded-lg">Create Resource Draft</button>
    </form>
    {state.error&&<p role="alert" className="text-rose-300">{state.error}</p>}{state.data&&<div className="grid md:grid-cols-2 gap-4 mt-4">{state.data.content.map(r=><ResourceCard key={r.id} resource={r} admin reload={state.reload}/>)}</div>}<Pager state={state}/></section>;
}
function StudentOpportunityCard({opportunity,applied,reload}){
  const [statement,setStatement]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const apply=async e=>{e.preventDefault();if(busy)return;setBusy(true);setError('');try{await authMutation('/api/nano/learning/opportunities/'+opportunity.id+'/apply',{statement});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <article data-testid="nano-opportunity" className="p-5 rounded-xl bg-gray-900 border border-gray-800"><h3 className="font-bold text-lg">{opportunity.title}</h3><p className="text-cyan-300 text-sm">{opportunity.organization}</p><p className="text-gray-300 whitespace-pre-wrap break-words mt-3">{opportunity.description}</p><p className="text-gray-400 text-xs mt-2">Deadline: {opportunity.deadline||'Open until closed'}</p>
    {applied?<p className="mt-3 text-emerald-300">Application submitted</p>:<form onSubmit={apply} className="mt-3"><label className="block text-sm">Application statement<textarea value={statement} required maxLength={2000} onChange={e=>setStatement(e.target.value)} className={input}/></label><button type="submit" disabled={busy} className="mt-3 px-4 py-2 bg-purple-700 rounded-lg">Submit Application</button></form>}
    {error&&<p role="alert" className="text-rose-300">{error}</p>}</article>;
}
export function StudentOpportunities(){
  const state=usePage('/api/nano/learning/opportunities'),applications=usePage('/api/nano/learning/applications',50);
  const reload=()=>{state.reload();applications.reload();};
  return <section className="my-10"><div className="flex justify-between"><h2 className="text-2xl font-bold">Nano opportunities</h2><button className="text-cyan-300 text-sm" onClick={reload}>Refresh opportunities</button></div><p className="text-sm text-gray-400 my-3">Internal or approved opportunities posted by CodeWINtage. Applications are delivered to platform administrators, not sent automatically to external employers.</p>
    {(state.error||applications.error)&&<p role="alert" className="text-rose-300">{state.error||applications.error}</p>}{state.data?.content.length===0&&<p className="text-gray-400">No open opportunities.</p>}
    {state.data&&<div className="grid md:grid-cols-2 gap-4">{state.data.content.map(o=><StudentOpportunityCard key={o.id} opportunity={o} applied={applications.data?.content.some(a=>a.opportunityId===o.id)} reload={reload}/>)}</div>}<Pager state={state}/>
    <h3 className="text-xl font-bold mt-6">My applications</h3>{applications.data&&<div className="grid md:grid-cols-2 gap-4 mt-3">{applications.data.content.map(a=><article data-testid="nano-application" key={a.id} className="p-4 bg-gray-900 border border-gray-800 rounded-xl"><h4 className="font-bold">{a.title}</h4><p className="text-xs text-gray-400">{a.organization}</p><p className="text-cyan-300">{a.status.replace('_',' ')}</p>{a.feedback&&<p className="text-sm">Feedback: {a.feedback}</p>}</article>)}</div>}<Pager state={applications}/></section>;
}
function AdminApplicationCard({entry,reload}){
  const {application:a}=entry;const [feedback,setFeedback]=useState(a.feedback||''),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const review=async status=>{if(busy)return;if(status==='DECLINED'&&!feedback.trim()){setError('Provide feedback when declining.');return;}setBusy(true);setError('');try{await authMutation('/api/admin/learning/applications/'+a.id+'/review',{status,feedback});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <article data-testid="admin-opportunity-application" className="p-5 bg-gray-900 border border-gray-800 rounded-xl"><h4 className="font-bold">{a.title}</h4><p className="text-sm text-gray-400">{entry.studentName} · {entry.studentEmail}</p><p className="text-cyan-300">{a.status.replace('_',' ')}</p><p className="mt-3 whitespace-pre-wrap break-words">{a.statement}</p>
    {['SUBMITTED','UNDER_REVIEW'].includes(a.status)&&<div className="mt-3"><label className="block text-sm">Application feedback<textarea value={feedback} maxLength={1000} onChange={e=>setFeedback(e.target.value)} className={input}/></label>
    {a.status==='SUBMITTED'?<button disabled={busy} onClick={()=>review('UNDER_REVIEW')} className="mt-3 px-3 py-2 bg-amber-700 rounded-lg">Start Application Review</button>:<div className="flex gap-3 mt-3"><button disabled={busy} onClick={()=>review('ACCEPTED')} className="px-3 py-2 bg-emerald-700 rounded-lg">Accept Application</button><button disabled={busy} onClick={()=>review('DECLINED')} className="px-3 py-2 bg-rose-700 rounded-lg">Decline Application</button></div>}</div>}
    {a.feedback&&<p className="text-sm text-gray-400 mt-2">Feedback: {a.feedback}</p>}{error&&<p role="alert" className="text-rose-300">{error}</p>}</article>;
}
function AdminOpportunityCard({opportunity:o,reload}){
  const [busy,setBusy]=useState(false),[error,setError]=useState('');
  const toggle=async()=>{setBusy(true);setError('');try{await authMutation('/api/admin/learning/opportunities/'+o.id+'/open',{open:!o.published||!o.open});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <article data-testid="admin-opportunity" className="p-5 bg-gray-900 border border-gray-800 rounded-xl"><h3 className="font-bold">{o.title}</h3><p className="text-sm text-gray-400">{o.organization} · {!o.published?'Draft':o.open?'Open':'Closed'}</p><p className="mt-2">{o.description}</p><button disabled={busy} onClick={toggle} className="mt-3 px-4 py-2 rounded-lg bg-purple-700">{!o.published?'Publish Opportunity':o.open?'Close Opportunity':'Reopen Opportunity'}</button>{error&&<p role="alert" className="text-rose-300">{error}</p>}</article>;
}
export function AdminOpportunities(){
  const state=usePage('/api/admin/learning/opportunities'),applications=usePage('/api/admin/learning/applications');
  const [form,setForm]=useState({title:'',organization:'',description:'',deadline:''}),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const change=e=>setForm(old=>({...old,[e.target.name]:e.target.value}));
  const create=async e=>{e.preventDefault();if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/opportunities',{...form,deadline:form.deadline||null});setForm({title:'',organization:'',description:'',deadline:''});state.first();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <section className="my-10"><h2 className="text-2xl font-bold mb-4">Manage Nano opportunities</h2><form onSubmit={create} className="p-6 bg-gray-900 border border-gray-800 rounded-xl space-y-3"><h3 className="font-bold">Create opportunity draft</h3>
    <label className="block">Opportunity title<input name="title" value={form.title} onChange={change} required maxLength={160} className={input}/></label>
    <label className="block">Organization<input name="organization" value={form.organization} onChange={change} required maxLength={160} className={input}/></label>
    <label className="block">Opportunity description<textarea name="description" value={form.description} onChange={change} required maxLength={3000} className={input}/></label>
    <label className="block">Application deadline<input type="date" name="deadline" value={form.deadline} onChange={change} className={input}/></label>
    {error&&<p role="alert" className="text-rose-300">{error}</p>}<button disabled={busy} type="submit" className="px-4 py-2 bg-purple-600 rounded-lg">Create Opportunity Draft</button></form>
    {state.error&&<p role="alert" className="text-rose-300">{state.error}</p>}{state.data&&<div className="grid md:grid-cols-2 gap-4 mt-4">{state.data.content.map(o=><AdminOpportunityCard opportunity={o} key={o.id} reload={state.reload}/>)}</div>}<Pager state={state}/>
    <div className="flex justify-between mt-6"><h3 className="text-xl font-bold">Applications</h3><button onClick={applications.reload} className="text-cyan-300 text-sm">Refresh applications</button></div>
    {applications.error&&<p role="alert" className="text-rose-300">{applications.error}</p>}{applications.data&&<div className="grid md:grid-cols-2 gap-4 mt-3">{applications.data.content.map(a=><AdminApplicationCard key={a.application.id} entry={a} reload={applications.reload}/>)}</div>}<Pager state={applications}/></section>;
}
