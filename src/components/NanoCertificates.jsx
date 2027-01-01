import React,{useEffect,useState} from 'react';
import {Link,useParams} from 'react-router-dom';
import {apiRequest,authMutation} from '../api/auth';
import './NanoCertificates.css';
const date=value=>new Date(value).toLocaleDateString('en-IN',{year:'numeric',month:'long',day:'numeric'});
function useCertificates(path){
  const [page,setPage]=useState(0),[revision,setRevision]=useState(0),[data,setData]=useState(null),[error,setError]=useState('');
  useEffect(()=>{let live=true;setData(null);setError('');apiRequest(path+'?page='+page+'&size=10').then(r=>{if(live)setData(r);}).catch(e=>{if(live)setError(e.message);});return()=>{live=false;};},[path,page,revision]);
  return {data,error,page,setPage,reload:()=>setRevision(n=>n+1)};
}
function Pager({state}){return state.data&&<div className="flex justify-between text-sm mt-4"><button disabled={state.page===0} onClick={()=>state.setPage(p=>p-1)}>Previous</button><span>Page {state.page+1} of {Math.max(1,state.data.totalPages)}</span><button disabled={state.page+1>=state.data.totalPages} onClick={()=>state.setPage(p=>p+1)}>Next</button></div>;}
function EligibilityCard({entry,reload}){
  const [busy,setBusy]=useState(false),[error,setError]=useState(''),[consent,setConsent]=useState(false);
  const c=entry.certificate;
  const issue=async()=>{if(!consent||busy)return;setBusy(true);setError('');try{await authMutation('/api/nano/learning/tracks/'+entry.trackId+'/certificate',{publicConsent:true});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <article data-testid="certificate-eligibility" className="p-6 bg-gray-900 border border-gray-800 rounded-xl"><h3 className="text-xl font-bold">{entry.trackTitle}</h3>
    <p className="text-gray-400 text-sm mt-3">Lessons: {entry.completedLessons}/{entry.totalLessons} completed · Assessments: {entry.passedAssessments}/{entry.totalAssessments} passed</p>
    {c?<div className="mt-4"><p className={c.revoked?'text-rose-300':'text-emerald-300'}>{c.revoked?'Certificate revoked':'Certificate issued'}</p><p className="text-xs text-gray-400 break-all">{c.code}</p><Link to={'/verify/'+c.code} className="text-cyan-300 underline">Verify certificate</Link></div>
      :entry.eligible?<div className="mt-4"><p className="text-emerald-300">You are eligible for a completion certificate.</p><label className="block text-sm mt-2"><input type="checkbox" checked={consent} onChange={e=>setConsent(e.target.checked)} className="mr-2"/>I understand my name and course title will be visible to anyone with the verification link.</label><button disabled={!consent||busy} onClick={issue} className="mt-3 px-4 py-2 bg-emerald-700 rounded-lg disabled:opacity-50">Issue Certificate</button></div>
      :<p className="text-gray-300 mt-4">Complete every lesson and pass all published assessments to qualify.</p>}
    {error&&<p role="alert" className="text-rose-300 mt-2">{error}</p>}
  </article>;
}
export function StudentCertificates(){
  const state=useCertificates('/api/nano/learning/certificates');
  return <section className="my-10"><div className="flex justify-between gap-2"><h2 className="text-2xl font-bold">My certificates</h2><button onClick={state.reload} className="text-cyan-300 text-sm">Refresh certificates</button></div>
    {state.error&&<p role="alert" className="text-rose-300">{state.error}</p>}
    {state.data&&<div className="grid md:grid-cols-2 gap-4 mt-4">{state.data.content.map(e=><EligibilityCard key={e.trackId} entry={e} reload={state.reload}/>)}</div>}
    {state.data?.content.length===0&&<p className="text-gray-400">Enroll in a learning track to get started.</p>}<Pager state={state}/></section>;
}
function AdminCert({entry,reload}){
  const [reason,setReason]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const c=entry.certificate;
  const revoke=async e=>{e.preventDefault();if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/certificates/'+c.id+'/revoke',{reason});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <article className="p-5 rounded-xl bg-gray-900 border border-gray-800"><h3 className="font-bold">{c.trackTitle}</h3><p className="text-sm text-gray-300">{c.studentName} · {entry.email}</p><p className="text-xs text-gray-400 break-all">{c.code}</p>
    <p className={c.revoked?'text-rose-300':'text-emerald-300'}>{c.revoked?'Revoked':'Valid'} · {date(c.issuedAt)}</p>
    {c.revoked?<p className="text-sm">Revocation reason: {entry.revocationReason}</p>:<form className="mt-3 space-y-2" onSubmit={revoke}><label className="block text-sm">Revocation reason<textarea required maxLength={500} value={reason} onChange={e=>setReason(e.target.value)} className="block w-full bg-gray-800 rounded p-2"/></label><button type="submit" disabled={busy} className="px-4 py-2 rounded-lg bg-rose-700">Revoke Certificate</button></form>}
    {error&&<p role="alert" className="text-rose-300">{error}</p>}</article>;
}
export function AdminCertificates(){
  const state=useCertificates('/api/admin/learning/certificates');
  return <section className="my-10"><div className="flex justify-between"><h2 className="text-2xl font-bold">Issued Nano certificates</h2><button onClick={state.reload} className="text-cyan-300 text-sm">Refresh certificates</button></div>{state.error&&<p role="alert" className="text-rose-300">{state.error}</p>}
    {state.data?.content.length===0&&<p className="text-gray-400">No certificates issued yet.</p>}{state.data&&<div className="grid md:grid-cols-2 gap-4 mt-4">{state.data.content.map(c=><AdminCert key={c.certificate.id} entry={c} reload={state.reload}/>)}</div>}<Pager state={state}/></section>;
}
export default function VerifyCertificate(){
  const {code}=useParams(),[cert,setCert]=useState(null),[error,setError]=useState('');
  useEffect(()=>{let live=true;setCert(null);setError('');apiRequest('/api/academy/certificates/'+encodeURIComponent(code)).then(c=>{if(live)setCert(c);}).catch(()=>{if(live)setError('Certificate could not be verified. Check the certificate code.');});return()=>{live=false;};},[code]);
  return <section className="container mx-auto px-6 py-12">
    {error&&<p role="alert" className="text-rose-300">{error}</p>}
    {!error&&!cert&&<p role="status">Verifying certificate…</p>}
    {cert&&<><div data-testid="public-certificate" className="certificate-print-sheet mx-auto max-w-3xl p-10 border-4 border-double border-cyan-400 rounded-xl text-center bg-gray-900">
      <p className="text-sm tracking-widest text-cyan-300 font-bold uppercase">CodeWINtage Nano Academy</p><h1 className="text-4xl font-extrabold mt-5">Learning Completion Certificate</h1>
      <p className="mt-6 text-gray-400">Awarded to</p><h2 className="text-3xl font-bold mt-2">{cert.studentName}</h2>
      <p className="mt-4 text-gray-400">For successfully completing</p><h3 className="text-2xl font-bold mt-2">{cert.trackTitle}</h3>
      <p className="mt-6">{date(cert.issuedAt)}</p><p className="text-sm mt-3 break-all">{cert.code}</p>
      <p className={'font-bold mt-5 '+(cert.revoked?'text-rose-400':'text-emerald-300')}>{cert.revoked?'Revoked certificate':'Verified certificate'}</p><p className="text-xs text-gray-400 mt-4">CodeWINtage course-completion recognition; not a university degree or accredited qualification.</p>
    </div>{!cert.revoked&&<button onClick={()=>window.print()} className="block mx-auto mt-5 px-5 py-3 bg-blue-600 rounded-xl">Print / Save PDF</button>}</>}
  </section>;
}
