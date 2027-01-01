import React,{useEffect,useRef,useState} from 'react';
import {apiRequest,authMutation} from '../api/auth';

const pending=s=>['QUEUED','COMPILING','TESTING'].includes(s);
const label=s=>s?.replaceAll('_',' ').toLowerCase().replace(/^./,c=>c.toUpperCase());
const verdictColor=s=>s==='ACCEPTED'?'text-emerald-300':pending(s)?'text-amber-300':'text-rose-300';

export function StudentSubmissions({versionId,language,source}){
  const [config,setConfig]=useState(null),[history,setHistory]=useState(null);
  const [busy,setBusy]=useState(false),[error,setError]=useState(''),[status,setStatus]=useState('');
  const [page,setPage]=useState(0),[revision,setRevision]=useState(0),[detail,setDetail]=useState(null);
  const request=useRef(null),seenAccepted=useRef(new Set());
  useEffect(()=>{
    let current=true;
    setConfig(null);
    apiRequest('/api/nano/coding/config').then(value=>{if(current)setConfig(value);})
      .catch(()=>{if(current)setConfig({enabled:false,languages:[]});});
    return()=>{current=false;};
  },[versionId]);
  useEffect(()=>{
    request.current=null;seenAccepted.current.clear();setPage(0);setHistory(null);setDetail(null);setStatus('');setError('');
  },[versionId]);
  useEffect(()=>{
    if(!versionId)return;
    let current=true,timer,delay=2000;
    const controller=new AbortController();
    const refresh=async()=>{
      try{
        const response=await apiRequest('/api/nano/coding/submissions?versionId='+encodeURIComponent(versionId)+'&page='+page+'&size=20',{signal:controller.signal});
        if(!current)return;
        setHistory(response);
        for(const row of response.content){
          if(row.status==='ACCEPTED'&&!seenAccepted.current.has(row.id)){
            seenAccepted.current.add(row.id);
            window.dispatchEvent(new Event('nano-activity'));
          }
        }
        // Poll only while useful. Back off to 15 seconds for longer-running jobs.
        if(response.content.some(x=>pending(x.status))){
          timer=setTimeout(refresh,delay);
          delay=Math.min(delay*1.5,15000);
        }
      }catch(e){if(current)setError(e.message);}
    };
    refresh();
    return()=>{current=false;clearTimeout(timer);controller.abort();};
  },[versionId,page,revision]);

  const canSubmit=Boolean(config?.enabled&&config.languages.includes(language)&&source?.trim()&&!busy);
  const submit=async()=>{
    if(!canSubmit)return;
    if(new TextEncoder().encode(source).length>32768){setError('Code must be at most 32 KiB.');return;}
    setBusy(true);setError('');setStatus('');
    const previous=request.current;
    // If a response was lost, retry the identical submission with the same server-side idempotency key.
    if(!previous||previous.versionId!==versionId||previous.language!==language||previous.source!==source)
      request.current={versionId,language,source,requestId:crypto.randomUUID()};
    try{
      const submitted=await authMutation('/api/nano/coding/submissions',request.current);
      request.current=null;
      setStatus('Submission '+label(submitted.status)+'.');
      setPage(0);setRevision(n=>n+1);
    }catch(e){setError(e.message);}
    finally{setBusy(false);}
  };
  const viewSource=async id=>{
    try{setDetail(await apiRequest('/api/nano/coding/submissions/'+id));}catch(e){setError(e.message);}
  };

  return <section className="mt-6 border-t border-gray-700 pt-4" aria-label="Coding submissions">
    <div className="flex flex-wrap gap-3 items-center justify-between">
      <div><h4 className="font-semibold text-lg">Submissions</h4><p className="text-gray-400 text-sm">Hidden tests run on an isolated judging worker when enabled.</p></div>
      <button type="button" disabled={!canSubmit} onClick={submit} className="px-4 py-2 rounded-xl bg-emerald-700 disabled:opacity-40">{busy?'Submitting…':'Submit solution'}</button>
    </div>
    {(!config?.enabled||!config.languages.includes(language))&&<p className="mt-2 text-sm text-gray-400">Live judging is not available for this runtime. You can save and edit your solution.</p>}
    {status&&<p role="status" className="mt-2 text-cyan-300">{status}</p>}
    {error&&<p role="alert" className="mt-2 text-rose-300">{error}</p>}
    <button className="mt-3 text-sm text-cyan-300" type="button" onClick={()=>{setError('');setRevision(n=>n+1);}}>Refresh submissions</button>
    {history&&<><div className="overflow-x-auto mt-2">
      <table className="w-full text-left text-sm">
        <thead><tr><th className="p-2">Submitted</th><th className="p-2">Language</th><th className="p-2">Verdict</th><th className="p-2">Tests</th><th className="p-2">Runtime</th><th className="p-2">Memory</th><th className="p-2">Source</th></tr></thead>
        <tbody>{history.content.map(row=><tr key={row.id} className="border-t border-gray-700">
          <td className="p-2 whitespace-nowrap">{new Date(row.createdAt).toLocaleString()}</td><td className="p-2">{row.language}</td>
          <td className={'p-2 '+verdictColor(row.status)}>{label(row.status)}</td>
          <td className="p-2">{row.passedTests==null?'—':row.passedTests+'/'+row.totalTests}</td>
          <td className="p-2">{row.runtimeMs==null?'—':row.runtimeMs+' ms'}</td><td className="p-2">{row.memoryKb==null?'—':row.memoryKb+' KB'}</td>
          <td className="p-2"><button type="button" onClick={()=>viewSource(row.id)} className="text-cyan-300">View</button></td>
        </tr>)}</tbody>
      </table>
    </div>{history.content.length===0&&<p className="text-gray-400 text-sm mt-2">No submissions yet.</p>}
      <div className="flex justify-between text-sm mt-3"><button type="button" disabled={page===0} onClick={()=>setPage(p=>p-1)} className="disabled:opacity-40">Previous submissions</button><span>Page {page+1} of {Math.max(1,history.totalPages)}</span><button type="button" disabled={page+1>=history.totalPages} onClick={()=>setPage(p=>p+1)} className="disabled:opacity-40">Next submissions</button></div>
    </>}
    {detail&&<div className="mt-4 rounded-xl p-3 bg-gray-800"><div className="flex justify-between"><h5 className="font-semibold">Submitted source</h5><button type="button" className="text-cyan-300" onClick={()=>setDetail(null)}>Close source</button></div><pre className="overflow-auto mt-2 whitespace-pre-wrap break-words text-xs">{detail.source}</pre></div>}
    <p className="mt-4 text-xs text-gray-400">Runtime is measured elapsed time where available. A missing memory metric is not an estimate. Only an accepted solution adds coding progress.</p>
  </section>;
}

export function AdminJudgeQueue(){
  const [queue,setQueue]=useState(null),[error,setError]=useState(''),[revision,setRevision]=useState(0);
  useEffect(()=>{
    let current=true;
    apiRequest('/api/admin/coding/queue').then(value=>{if(current){setQueue(value);setError('');}})
      .catch(e=>{if(current)setError(e.message);});
    return()=>{current=false;};
  },[revision]);
  return <div className="mb-4 p-4 border border-gray-700 bg-gray-900 rounded-xl" aria-label="Judge queue status">
    <div className="flex justify-between items-center"><h4 className="font-semibold">Judge queue</h4><button type="button" className="text-cyan-300 text-sm" onClick={()=>setRevision(n=>n+1)}>Refresh queue</button></div>
    {queue&&<p className="mt-2 text-sm text-gray-300">{queue.enabled?'Judging configured':'Judging disabled'} · {queue.queued} queued · {queue.running} running · {queue.failed} system errors{queue.oldestQueuedSeconds==null?'':' · oldest queued '+queue.oldestQueuedSeconds+' s'}</p>}
    {error&&<p role="alert" className="text-rose-300">{error}</p>}
  </div>;
}
