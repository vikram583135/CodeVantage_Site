import React,{useEffect,useState} from 'react';
import {apiRequest,authMutation} from '../api/auth';
import {useAuth} from '../context/AuthContext';

export function ProjectMessaging({project,admin}){
  const {user}=useAuth();
  const [open,setOpen]=useState(false),[page,setPage]=useState(0),[revision,setRevision]=useState(0),[data,setData]=useState(null),[error,setError]=useState(''),[text,setText]=useState(''),[busy,setBusy]=useState(false);
  const path='/api/'+(admin?'admin':'pro')+'/projects/'+project.id+'/messages';
  useEffect(()=>{
    if(!open)return;
    let active=true;setError('');
    const read=()=>apiRequest(path+'?page='+page+'&size=30').then(r=>{if(active)setData(r);}).catch(e=>{if(active)setError(e.message);});
    read();const timer=setInterval(read,30000);
    return()=>{active=false;clearInterval(timer);};
  },[open,path,page,revision]);
  const send=async e=>{
    e.preventDefault();if(busy||!text.trim())return;setBusy(true);setError('');
    try{await authMutation(path,{body:text});setText('');setPage(0);setRevision(n=>n+1);}
    catch(err){setError(err.message);}finally{setBusy(false);}
  };
  return <details onToggle={e=>setOpen(e.currentTarget.open)} className="mt-4 border-t border-gray-700 pt-4" data-testid="project-messaging">
    <summary className="cursor-pointer text-cyan-300 font-semibold">Project conversation</summary>
    {open&&<div className="mt-3 space-y-3">
      <div className="flex justify-between items-center"><h4 className="font-semibold">Messages</h4><button onClick={()=>setRevision(n=>n+1)} className="text-sm text-cyan-300">Refresh messages</button></div>
      {!data&&!error&&<p role="status" className="text-gray-400">Loading messages…</p>}
      {data&&<><div className="max-h-96 overflow-y-auto space-y-2" aria-live="polite">
        {data.content.length===0&&<p className="text-gray-400 text-sm">No messages yet.</p>}
        {[...data.content].reverse().map(m=><div key={m.id} className={'p-3 rounded-xl '+(m.senderId===user.id?'bg-blue-950/60':'bg-gray-800')}><div className="text-xs text-gray-400 flex flex-wrap justify-between gap-2"><span>{m.senderId===user.id?'You':m.senderName} ({m.senderRole==='admin'?'Project team':'Client'})</span><time>{new Date(m.createdAt).toLocaleString()}</time></div><p className="text-sm mt-1 whitespace-pre-wrap break-words">{m.body}</p></div>)}
      </div><div className="flex justify-between text-xs"><button disabled={page===0} onClick={()=>setPage(p=>p-1)}>Newer</button><button disabled={page+1>=data.totalPages} onClick={()=>setPage(p=>p+1)}>Older</button></div></>}
      <form onSubmit={send} className="space-y-2"><label className="block text-sm">Project message<textarea value={text} onChange={e=>setText(e.target.value)} required maxLength={3000} rows={3} className="mt-1 p-3 rounded-xl bg-gray-800 w-full"/></label>
      <button type="submit" disabled={busy||!text.trim()} className="px-4 py-2 rounded-lg bg-blue-600 font-semibold">Send Message</button></form>
      {error&&<p role="alert" className="text-rose-300">{error}</p>}
    </div>}
  </details>;
}
export function Notifications({admin=false}){
  const [data,setData]=useState(null),[page,setPage]=useState(0),[revision,setRevision]=useState(0),[error,setError]=useState(''),[busy,setBusy]=useState(null);
  const path='/api/'+(admin?'admin':'pro')+'/notifications';
  useEffect(()=>{
    let active=true;setError('');
    const read=()=>apiRequest(path+'?page='+page+'&size=10').then(r=>{if(active)setData(r);}).catch(e=>{if(active)setError(e.message);});
    read();const timer=setInterval(read,30000);
    return()=>{active=false;clearInterval(timer);};
  },[path,page,revision]);
  const mark=async id=>{setBusy(id);setError('');try{await authMutation(path+'/'+id+'/read');setRevision(n=>n+1);}catch(e){setError(e.message);}finally{setBusy(null);}};
  return <details className="my-6 p-5 bg-gray-900 border border-gray-800 rounded-xl" data-testid="notifications">
    <summary className="cursor-pointer font-bold text-lg">Notifications <span className="ml-2 text-sm text-cyan-300">{data?data.unreadCount+' unread':'Loading…'}</span></summary>
    <div className="mt-4"><button onClick={()=>setRevision(n=>n+1)} className="text-cyan-300 text-sm mb-3">Refresh notifications</button>
      {error&&<p role="alert" className="text-rose-300">{error}</p>}
      {data&&<><ul className="space-y-2">{data.items.content.map(n=><li key={n.id} className={'rounded-lg p-3 '+(n.readAt?'bg-gray-800/50':'bg-blue-950/40 border border-blue-800')}><div className="flex gap-4 justify-between items-center"><div><p>{n.summary}</p><p className="text-gray-400 text-xs">{new Date(n.createdAt).toLocaleString()}</p></div>{!n.readAt&&<button disabled={busy===n.id} onClick={()=>mark(n.id)} className="text-sm text-cyan-300">Mark read</button>}</div></li>)}</ul>
      {data.items.content.length===0&&<p className="text-gray-400">No notifications yet.</p>}
      <div className="flex justify-between text-sm mt-3"><button disabled={page===0} onClick={()=>setPage(p=>p-1)}>Previous</button><button disabled={page+1>=data.items.totalPages} onClick={()=>setPage(p=>p+1)}>Next</button></div></>}
    </div>
  </details>;
}
