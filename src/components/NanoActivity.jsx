import React,{useEffect,useState} from 'react';
import {apiRequest,authMutation} from '../api/auth';
const color=n=>n===0?'bg-gray-800':n===1?'bg-emerald-950':n<=3?'bg-emerald-800':n<=6?'bg-emerald-600':'bg-emerald-400';
export default function NanoActivity(){
 const [data,setData]=useState(null),[error,setError]=useState(''),[revision,setRevision]=useState(0),[selected,setSelected]=useState(null),[zone,setZone]=useState(''),[busy,setBusy]=useState(false);
 useEffect(()=>{const refresh=()=>setRevision(n=>n+1);window.addEventListener('nano-activity',refresh);return()=>window.removeEventListener('nano-activity',refresh);},[]);
 useEffect(()=>{let active=true;apiRequest('/api/nano/learning/activity').then(v=>{if(active){setData(v);setZone(v.timezone);setSelected(null);setError('');}}).catch(e=>{if(active)setError(e.message);});return()=>{active=false;};},[revision]);
 const save=async e=>{e.preventDefault();setBusy(true);try{const v=await authMutation('/api/nano/learning/activity/timezone',{timezone:zone});setData(v);setSelected(null);setError('');}catch(e){setError(e.message);}finally{setBusy(false);}};
 const days=data?.days??[],pad=days.length?new Date(days[0].date+'T00:00:00Z').getUTCDay():0,grid=[...Array(pad).fill(null),...days];
 return <section className="p-5 rounded-2xl border border-gray-800 bg-gray-900 mb-8" data-testid="nano-activity"><div className="flex flex-wrap justify-between gap-2"><h2 className="text-2xl font-bold">Learning activity</h2><button className="text-cyan-300" onClick={()=>setRevision(n=>n+1)}>Refresh activity</button></div>
 {error&&<p role="alert" className="text-rose-300">{error}</p>}
 {!data&&!error&&<p role="status">Loading activity…</p>}
 {data&&<><div className="grid sm:grid-cols-3 gap-3 my-4">{[['Current streak',data.currentStreak],['Longest streak',data.longestStreak],['Active days',data.activeDays]].map(([label,value])=><div key={label} className="rounded-xl bg-gray-800 p-4"><p className="text-sm text-gray-300">{label}</p><strong className="text-2xl">{value} days</strong></div>)}</div>
 <p className="text-sm text-gray-300">Last 365 days · {data.timezone}</p><div className="flex gap-2 mt-3 overflow-x-auto pb-3"><div className="grid grid-rows-7 gap-1 text-xs text-gray-400 pt-0.5">{['Sun','Mon','Tue','Wed','Thu','Fri','Sat'].map(d=><span key={d} className="h-3">{d}</span>)}</div><div className="grid grid-flow-col grid-rows-7 auto-cols-max gap-1" aria-label="Daily learning activity">{grid.map((d,i)=>d?<button key={d.date} type="button" title={d.date+': '+d.count+' activities'} aria-label={d.date+': '+d.count+' activities'} aria-pressed={selected?.date===d.date} onClick={()=>setSelected(d)} className={'w-3 h-3 rounded-sm '+color(d.count)+' focus:ring-2 ring-white'}/>:<span key={'pad'+i} className="w-3 h-3"/>)}</div></div>
 <div className="flex items-center gap-1 text-xs text-gray-400">Less {[0,1,3,5,8].map(n=><span key={n} className={'w-3 h-3 rounded-sm '+color(n)}/>)} More</div>
 <p role="status" className="mt-3 text-sm text-gray-200">{selected?selected.date+' — '+selected.count+' activities'+(selected.count?': '+Object.entries(selected.activities).map(([k,v])=>k.toLowerCase()+': '+v).join(', '):''):'Choose a day to see its activity breakdown.'}</p>
 <form onSubmit={save} className="flex flex-wrap gap-2 items-end mt-4"><label className="text-sm">Time zone<input maxLength={64} required className="block bg-gray-800 rounded p-2" value={zone} onChange={e=>setZone(e.target.value)}/></label><button disabled={busy||zone===data.timezone} className="bg-purple-700 rounded p-2 disabled:opacity-40">Save time zone</button></form>
 </>}</section>;
}
