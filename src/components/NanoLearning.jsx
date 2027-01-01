import React,{useEffect,useState} from 'react';
import {Link,useNavigate} from 'react-router-dom';
import {apiRequest,authMutation} from '../api/auth';
import {useAuth} from '../context/AuthContext';

const input='block w-full bg-gray-800 border border-gray-700 p-3 rounded-xl mt-1';
const nice=level=>level.charAt(0)+level.slice(1).toLowerCase();
function useCatalog(path){
  const [page,setPage]=useState(0),[revision,setRevision]=useState(0),[data,setData]=useState(null),[error,setError]=useState('');
  useEffect(()=>{let active=true;setData(null);setError('');apiRequest(path+'?page='+page+'&size=10').then(r=>{if(active)setData(r);}).catch(e=>{if(active)setError(e.message);});return()=>{active=false;};},[path,page,revision]);
  return {page,setPage,data,error,reload:()=>setRevision(v=>v+1),first:()=>{setPage(0);setRevision(v=>v+1);}};
}
function Pages({state}){
  return state.data&&<div className="flex justify-between items-center text-sm mt-5"><button disabled={state.page===0} onClick={()=>state.setPage(p=>p-1)} className="disabled:opacity-40">Previous</button><span>Page {state.page+1} of {Math.max(1,state.data.totalPages)}</span><button disabled={state.page+1>=state.data.totalPages} onClick={()=>state.setPage(p=>p+1)} className="disabled:opacity-40">Next</button></div>;
}
function TrackHeader({track}){
  return <><div className="flex justify-between flex-wrap gap-2"><h3 className="text-xl font-bold">{track.title}</h3><span className="px-3 py-1 rounded-full bg-purple-950/60 text-purple-300 text-xs">{nice(track.level)}</span></div><p className="text-cyan-300 text-sm mt-1">{track.category}</p><p className="text-gray-300 mt-3 whitespace-pre-wrap break-words">{track.description}</p><p className="text-xs text-gray-400 mt-2">{track.modules.length} modules · {track.modules.reduce((sum,m)=>sum+m.lessons.length,0)} lessons</p></>
}
function Outline({track,renderLesson}){
  return <div className="mt-4 space-y-3">{track.modules.map(m=><div key={m.id} className="p-3 rounded-xl bg-gray-800/50"><h4 className="font-semibold">{m.position}. {m.title}</h4>{m.description&&<p className="text-xs text-gray-400 mt-1">{m.description}</p>}<ul className="mt-2 space-y-1 text-sm">{m.lessons.map(l=><li key={l.id}>{renderLesson?renderLesson(l):<span className="text-gray-300">{l.position}. {l.title}</span>}</li>)}</ul></div>)}</div>
}
function PublicCard({track}){
  const {user,loading,openAuthModal}=useAuth();const navigate=useNavigate();
  const [busy,setBusy]=useState(false),[error,setError]=useState('');
  const enroll=async()=>{
    if(!user){openAuthModal('login');return;}
    if(user.role!=='nano'||busy)return;
    setBusy(true);setError('');
    try{await authMutation('/api/nano/learning/tracks/'+track.id+'/enroll');navigate('/student-hub');}
    catch(e){setError(e.message);}finally{setBusy(false);}
  };
  return <article data-testid="learning-track" className="p-6 bg-gray-900 border border-gray-800 rounded-2xl"><TrackHeader track={track}/><Outline track={track}/>{error&&<p role="alert" className="text-rose-300 mt-2">{error}</p>}
    {(!user||user.role==='nano')&&<button onClick={enroll} disabled={loading||busy} className="mt-5 px-5 py-3 bg-purple-600 rounded-xl font-semibold">{user?'Enroll in Track':'Sign in to Enroll'}</button>}
    {user&&user.role!=='nano'&&<p className="text-sm text-gray-400 mt-4">Enrollment is available to Nano student accounts.</p>}
  </article>;
}
export function AcademyCatalog(){
  const state=useCatalog('/api/academy/tracks');
  return <section className="container mx-auto px-6 py-12">
    <header className="text-center mb-10"><span className="text-purple-300 text-sm font-semibold">Nano Academy</span><h1 className="text-4xl md:text-5xl font-bold mt-3">Learn by Building</h1><p className="text-gray-400 max-w-2xl mx-auto mt-4">Explore published learning tracks, enroll and access structured modules and lessons.</p></header>
    {state.error&&<p role="alert" className="text-rose-300">{state.error}</p>}
    {!state.data&&!state.error&&<p role="status">Loading learning tracks…</p>}
    {state.data&&state.data.content.length===0&&<p className="text-gray-400 text-center p-8">No learning tracks have been published yet.</p>}
    {state.data&&<div className="grid md:grid-cols-2 gap-5">{state.data.content.map(track=><PublicCard key={track.id} track={track}/>)}</div>}
    <Pages state={state}/>
  </section>;
}
export function StudentLearning(){
  const state=useCatalog('/api/nano/learning/progress');const [lesson,setLesson]=useState(null),[error,setError]=useState(''),[busy,setBusy]=useState(false),[completed,setCompleted]=useState(false),[engagement,setEngagement]=useState(null);
  useEffect(()=>{setEngagement(null);if(!lesson||completed||lesson.format!=='ARTICLE')return;let active=true,inFlight=false;const signal=async()=>{if(document.hidden||inFlight)return;inFlight=true;try{const result=await authMutation('/api/nano/learning/lessons/'+lesson.id+'/engagement');if(active)setEngagement(result);}catch(e){if(active)setError(e.message);}finally{inFlight=false;}};signal();const timer=setInterval(signal,5000);return()=>{active=false;clearInterval(timer);};},[lesson,completed]);
  const open=async (id,isComplete)=>{setBusy(true);setError('');setLesson(null);setCompleted(isComplete);try{setLesson(await apiRequest('/api/nano/learning/lessons/'+id));}catch(e){setError(e.message);}finally{setBusy(false);}};
  const complete=async()=>{if(!lesson||busy||completed)return;setBusy(true);setError('');try{await authMutation('/api/nano/learning/lessons/'+lesson.id+'/complete');setCompleted(true);state.reload();window.dispatchEvent(new Event('nano-activity'));}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <section className="mb-8"><div className="flex items-center justify-between flex-wrap gap-3 mb-4"><h2 className="text-2xl font-bold">My learning tracks</h2><Link to="/academy" className="text-cyan-300">Browse academy</Link></div>
      {state.error&&<p role="alert" className="text-rose-300">{state.error}</p>}
      {!state.data&&!state.error&&<p role="status">Loading enrollments…</p>}
      {state.data&&state.data.content.length===0&&<p className="text-gray-400">You haven't enrolled in any tracks yet.</p>}
      {state.data&&<div className="grid md:grid-cols-2 gap-5">{state.data.content.map(({track,progress})=><article data-testid="enrolled-track" key={track.id} className="p-6 bg-gray-900 border border-gray-800 rounded-2xl"><TrackHeader track={track}/>
        <div className="mt-4"><div className="flex justify-between text-sm text-gray-300 mb-2"><span>{progress.completedLessons} of {progress.totalLessons} lessons completed</span><strong>{progress.percentage}%</strong></div>
        <div role="progressbar" aria-label="Learning progress" aria-valuemin={0} aria-valuemax={100} aria-valuenow={progress.percentage} className="h-3 rounded-full bg-gray-800 overflow-hidden"><div className="h-full bg-gradient-to-r from-purple-500 to-cyan-400" style={{width:progress.percentage+'%'}}/></div></div>
        <Outline track={track} renderLesson={l=>{const done=progress.completedLessonIds.includes(l.id);return <button className="text-cyan-300 underline text-left" onClick={()=>open(l.id,done)}>{l.title}{done?' ✓':''}</button>;}}/></article>)}</div>}
      <Pages state={state}/>
      {busy&&!lesson&&<p role="status" className="my-4">Loading lesson…</p>}
      {error&&<p role="alert" className="text-rose-300 my-4">{error}</p>}
      {lesson&&<article data-testid="lesson-content" className="p-6 mt-6 rounded-2xl bg-gray-900 border border-purple-700"><h2 className="text-2xl font-bold">{lesson.title}</h2><p className="text-gray-200 leading-relaxed whitespace-pre-wrap break-words mt-4">{lesson.body}</p>
        {lesson.format==='VIDEO'&&<div className="mt-4"><a className="text-cyan-300 underline" href={lesson.videoUrl} target="_blank" rel="noopener noreferrer">Open approved video ({Math.ceil(lesson.durationSeconds/60)} min)</a><p className="text-sm text-gray-400 mt-2">After watching, confirm completion below. External playback is self-reported.</p></div>}
        {lesson.format==='ARTICLE'&&!completed&&<p className="text-sm text-gray-400 mt-3">Reading progress: {engagement?.seconds??0} / {engagement?.requiredSeconds??'…'} seconds. Confirm once you finish reading.</p>}
        <div className="flex flex-wrap items-center gap-4 mt-5">{completed?<p role="status" className="text-emerald-300">Lesson completed</p>:<button disabled={busy||(lesson.format==='ARTICLE'&&(!engagement||engagement.seconds<engagement.requiredSeconds))} onClick={complete} className="px-4 py-2 rounded-xl bg-emerald-700">Mark Lesson Complete</button>}<button onClick={()=>setLesson(null)} className="text-cyan-300">Close lesson</button></div></article>}
  </section>;
}
function NewTrack({reload}){
  const [title,setTitle]=useState(''),[description,setDescription]=useState(''),[category,setCategory]=useState(''),[level,setLevel]=useState('BEGINNER'),[error,setError]=useState(''),[busy,setBusy]=useState(false);
  const submit=async e=>{e.preventDefault();if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/tracks',{title,description,category,level});setTitle('');setDescription('');setCategory('');reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <form onSubmit={submit} className="p-6 bg-gray-900 rounded-2xl border border-purple-500/30 space-y-3"><h3 className="text-xl font-bold">Create learning track</h3>
    <label className="block">Track title<input required maxLength={160} className={input} value={title} onChange={e=>setTitle(e.target.value)}/></label>
    <label className="block">Track description<textarea required maxLength={2000} className={input} value={description} onChange={e=>setDescription(e.target.value)}/></label>
    <label className="block">Track category<input required maxLength={80} className={input} value={category} onChange={e=>setCategory(e.target.value)}/></label>
    <label className="block">Track level<select className={input} value={level} onChange={e=>setLevel(e.target.value)}>{['BEGINNER','INTERMEDIATE','ADVANCED'].map(v=><option key={v} value={v}>{nice(v)}</option>)}</select></label>
    {error&&<p role="alert" className="text-rose-300">{error}</p>}<button type="submit" disabled={busy} className="px-5 py-2 rounded-lg bg-purple-600">Create Draft Track</button>
  </form>;
}
function AddModule({track,reload}){
  const [title,setTitle]=useState(''),[description,setDescription]=useState(''),[error,setError]=useState(''),[busy,setBusy]=useState(false);
  const save=async e=>{e.preventDefault();if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/tracks/'+track.id+'/modules',{title,description});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <form onSubmit={save} className="space-y-2 mt-4 border-t border-gray-700 pt-4"><h4 className="font-semibold">Add module</h4>
    <label className="block">Module title<input required maxLength={160} value={title} onChange={e=>setTitle(e.target.value)} className={input}/></label>
    <label className="block">Module description<textarea maxLength={1000} value={description} onChange={e=>setDescription(e.target.value)} className={input}/></label>
    {error&&<p role="alert" className="text-rose-300">{error}</p>}<button type="submit" disabled={busy} className="bg-purple-700 px-4 py-2 rounded-lg">Add Module</button></form>;
}
function AddLesson({track,module,reload}){
  const [title,setTitle]=useState(''),[body,setBody]=useState(''),[error,setError]=useState(''),[busy,setBusy]=useState(false),[format,setFormat]=useState('TEXT'),[videoUrl,setVideoUrl]=useState(''),[duration,setDuration]=useState('');
  const save=async e=>{e.preventDefault();if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/tracks/'+track.id+'/modules/'+module.id+'/lessons',{title,body,format,...(format==='VIDEO'?{videoUrl,durationSeconds:Number(duration)}:{})});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <form onSubmit={save} className="space-y-2 mt-3"><h5 className="text-sm font-semibold">Add lesson</h5>
    <label className="block text-sm">Lesson title<input required maxLength={160} value={title} onChange={e=>setTitle(e.target.value)} className={input}/></label>
    <label className="block text-sm">Lesson format<select value={format} onChange={e=>setFormat(e.target.value)} className={input}><option value="TEXT">Text lesson</option><option value="ARTICLE">Article</option><option value="VIDEO">Video</option></select></label>
    {format==='VIDEO'&&<><label className="block text-sm">Approved video URL<input required type="url" maxLength={2048} value={videoUrl} onChange={e=>setVideoUrl(e.target.value)} className={input}/></label><label className="block text-sm">Duration (seconds)<input required type="number" min={1} max={14400} value={duration} onChange={e=>setDuration(e.target.value)} className={input}/></label><p className="text-xs text-gray-400">YouTube and Vimeo links are supported as external videos.</p></>}
    <label className="block text-sm">Lesson content<textarea required maxLength={20000} rows={5} value={body} onChange={e=>setBody(e.target.value)} className={input}/></label>
    {error&&<p role="alert" className="text-rose-300">{error}</p>}<button type="submit" disabled={busy} className="bg-purple-700 px-4 py-2 rounded-lg">Add Lesson</button></form>;
}
function EditDraft({track,reload}){
  const [title,setTitle]=useState(track.title),[description,setDescription]=useState(track.description),[category,setCategory]=useState(track.category),[level,setLevel]=useState(track.level),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const save=async e=>{e.preventDefault();if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/tracks/'+track.id+'/update',{title,description,category,level});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <details className="mt-3"><summary className="cursor-pointer text-cyan-300">Edit draft details</summary><form onSubmit={save} className="space-y-2 mt-3">
    <label className="block">Draft name<input required maxLength={160} className={input} value={title} onChange={e=>setTitle(e.target.value)}/></label>
    <label className="block">Draft description<textarea required maxLength={2000} className={input} value={description} onChange={e=>setDescription(e.target.value)}/></label>
    <label className="block">Draft category<input required maxLength={80} className={input} value={category} onChange={e=>setCategory(e.target.value)}/></label>
    <label className="block">Draft level<select className={input} value={level} onChange={e=>setLevel(e.target.value)}>{['BEGINNER','INTERMEDIATE','ADVANCED'].map(v=><option key={v} value={v}>{nice(v)}</option>)}</select></label>
    {error&&<p role="alert" className="text-rose-300">{error}</p>}<button type="submit" disabled={busy} className="px-4 py-2 bg-purple-700 rounded-lg">Save Draft Details</button></form></details>;
}
function AdminTrack({track,reload}){
  const [error,setError]=useState(''),[busy,setBusy]=useState(false),[preview,setPreview]=useState(null);
  const publish=async()=>{if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/tracks/'+track.id+'/publish');reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  const toggleArchive=async()=>{if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/tracks/'+track.id+'/archive',{archived:!track.archived});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  const inspect=async id=>{try{setPreview(await apiRequest('/api/admin/learning/lessons/'+id));}catch(e){setError(e.message);}};
  return <article data-testid="admin-learning-track" className="rounded-2xl p-6 bg-gray-900 border border-gray-800"><TrackHeader track={track}/><p className="text-xs text-cyan-300 mt-3">{track.archived?'Archived':track.published?'Published':'Draft'}</p>
    <div className="space-y-4 mt-4">{track.modules.map(m=><div key={m.id} className="bg-gray-800/40 rounded-xl p-4"><h4 className="font-semibold">{m.title}</h4><ul>{m.lessons.map(l=><li key={l.id}><button className="text-cyan-300 underline text-sm" onClick={()=>inspect(l.id)}>{l.title}</button></li>)}</ul>{!track.published&&<AddLesson track={track} module={m} reload={reload}/>}</div>)}</div>
    {preview&&<div className="mt-4 p-4 rounded-xl bg-gray-800"><h4 className="font-semibold">{preview.title}</h4><p className="whitespace-pre-wrap break-words text-sm">{preview.body}</p><button onClick={()=>setPreview(null)} className="text-cyan-300">Close preview</button></div>}
    {track.published&&<div className="mt-4"><button onClick={toggleArchive} disabled={busy} className="px-4 py-2 bg-gray-700 rounded-lg">{track.archived?'Restore Catalog Listing':'Archive Catalog Listing'}</button><p className="text-xs text-gray-400 mt-1">Archiving prevents new enrollments; existing students keep their lessons.</p></div>}
    {!track.published&&<><EditDraft track={track} reload={reload}/><AddModule track={track} reload={reload}/><button disabled={busy||track.modules.length===0||track.modules.some(m=>m.lessons.length===0)} onClick={publish} className="mt-4 px-4 py-2 rounded-lg bg-emerald-700 disabled:opacity-50">Publish Track</button><p className="text-xs text-gray-400 mt-1">Published content is immutable in this version.</p></>}
    {error&&<p role="alert" className="text-rose-300 mt-3">{error}</p>}
  </article>;
}
function AdminProgress(){
  const state=useCatalog('/api/admin/learning/progress');
  return <details className="mt-6 p-5 bg-gray-900 border border-gray-800 rounded-xl"><summary className="cursor-pointer text-lg font-bold">Student progress overview</summary>
    <div className="mt-4"><button className="text-cyan-300 text-sm" onClick={state.reload}>Refresh progress</button>
      {state.error&&<p role="alert" className="text-rose-300">{state.error}</p>}
      {state.data&&<div className="overflow-x-auto mt-3"><table className="w-full text-left text-sm"><thead><tr>{['Student','Track','Lessons completed','Progress'].map(t=><th key={t} className="p-2">{t}</th>)}</tr></thead><tbody>
      {state.data.content.map(row=><tr key={row.studentId+row.trackId} className="border-t border-gray-700"><td className="p-2">{row.name}<br/><span className="text-gray-400 text-xs">{row.email}</span></td><td className="p-2">{row.trackTitle}</td><td className="p-2">{row.completedLessons}/{row.totalLessons}</td><td className="p-2">{row.percentage}%</td></tr>)}
      </tbody></table>{state.data.content.length===0&&<p>No enrollments yet.</p>}</div>}
      <Pages state={state}/></div></details>;
}
export function AdminLearning(){
  const state=useCatalog('/api/admin/learning/tracks');
  return <section className="my-10"><h2 className="text-2xl font-bold mb-4">Nano learning management</h2><NewTrack reload={state.first}/>
  {state.error&&<p role="alert" className="text-rose-300 mt-3">{state.error}</p>}
  {state.data&&<div className="grid lg:grid-cols-2 gap-5 mt-5">{state.data.content.map(t=><AdminTrack key={t.id} track={t} reload={state.reload}/>)}</div>}<Pages state={state}/><AdminProgress/></section>;
}
