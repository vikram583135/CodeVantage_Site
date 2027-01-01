import React,{useCallback,useEffect,useState} from 'react';
import {apiRequest,authMutation} from '../api/auth';
import {StudentSubmissions} from './NanoSubmissions';

const nano='/api/nano/coding', admin='/api/admin/coding';
const field='w-full rounded-lg bg-gray-800 border border-gray-700 p-2 mt-1';
const button='px-4 py-2 rounded-lg bg-purple-700 disabled:opacity-40';
const secondary='px-4 py-2 rounded-lg bg-gray-800 border border-gray-600 disabled:opacity-40';
const names={JAVA:'Java',PYTHON:'Python',CPP:'C++'};
const starters={
  JAVA:'import java.util.*;\npublic class Main {\n  public static void main(String[] args) {\n    Scanner sc = new Scanner(System.in);\n    // Write your solution here.\n  }\n}\n',
  PYTHON:'# Read from stdin and print your result.\n',
  CPP:'#include <iostream>\nusing namespace std;\nint main() {\n  // Write your solution here.\n  return 0;\n}\n'
};
function useCatalog(path,params={}){
  const [page,setPage]=useState(0),[revision,setRevision]=useState(0),[data,setData]=useState(null),[error,setError]=useState('');
  const query=new URLSearchParams({...params,page:String(page),size:'10'}).toString();
  const refresh=useCallback(()=>setRevision(n=>n+1),[]);
  useEffect(()=>{let active=true;setData(null);setError('');apiRequest(path+'?'+query).then(r=>{if(active)setData(r);}).catch(e=>{if(active)setError(e.message);});return()=>{active=false;};},[path,query,revision]);
  return{page,setPage,data,error,refresh};
}
function Pages({state}){
  return state.data&&state.data.totalPages>1&&<div className="flex items-center gap-4 text-sm mt-4">
    <button className={secondary} disabled={state.page===0} onClick={()=>state.setPage(n=>n-1)}>Previous coding page</button>
    <span>Page {state.page+1} of {state.data.totalPages}</span>
    <button className={secondary} disabled={state.page+1>=state.data.totalPages} onClick={()=>state.setPage(n=>n+1)}>Next coding page</button>
  </div>;
}
function ErrorText({error}){return error?<p role="alert" className="text-rose-300 mt-3">{error}</p>:null;}
function CatalogRows({state,open,adminView=false}){
  return <><ErrorText error={state.error}/>
    {!state.data&&!state.error&&<p role="status">Loading coding problems…</p>}
    {state.data&&<div className="space-y-2 mt-4">
      {state.data.content.length===0&&<p className="text-gray-400">No matching problems yet.</p>}
      {state.data.content.map(p=><article key={p.id} data-testid={adminView?'admin-coding-problem':'student-coding-problem'} className="rounded-xl p-4 bg-gray-900/70 border border-gray-800 flex flex-wrap gap-3 items-center justify-between">
        <div><h3 className="font-semibold">{p.title}</h3><p className="text-sm text-gray-400">{p.topic} · {p.difficulty.toLowerCase()} · v{p.version} · {adminView?p.status.toLowerCase():p.solved?'Solved':'Not solved'}</p></div>
        <button className={secondary} onClick={()=>open(p.id)}>{adminView?'Manage problem':'Open coding problem'}</button>
      </article>)}
    </div>}
    <Pages state={state}/>
  </>;
}
function ProblemStatement({problem:p}){
  return <div className="space-y-3 min-w-0">
    <h3 className="font-bold text-2xl">{p.title}</h3>
    <p className="text-sm text-gray-400">{p.topic} · {p.difficulty.toLowerCase()} · v{p.version} · {p.timeLimitMs} ms · {p.memoryLimitMb} MiB</p>
    {[['Problem',p.statement],['Input format',p.inputFormat],['Output format',p.outputFormat],['Constraints',p.constraintsText]].map(([heading,body])=><div key={heading}><h4 className="font-semibold">{heading}</h4><p className="whitespace-pre-wrap break-words text-gray-300">{body}</p></div>)}
    <h4 className="font-semibold">Sample test cases</h4>
    {p.samples.map((t,i)=><div key={t.id} className="bg-gray-800 rounded-lg p-3">
      <p className="text-xs text-gray-400">Example {i+1}</p><div className="grid sm:grid-cols-2 gap-2"><div className="min-w-0"><span className="text-xs">Input</span><pre className="overflow-x-auto whitespace-pre-wrap break-words">{t.inputText||'(empty)'}</pre></div><div className="min-w-0"><span className="text-xs">Expected output</span><pre className="overflow-x-auto whitespace-pre-wrap break-words">{t.expectedOutput||'(empty)'}</pre></div></div>
    </div>)}
  </div>;
}
function Editor({problem,onClose,onActivity}){
  const [language,setLanguage]=useState(problem.languages[0].language);
  const [source,setSource]=useState(''),[saved,setSaved]=useState(''),[ready,setReady]=useState(false);
  const [saving,setSaving]=useState(false),[error,setError]=useState(''),[savedAt,setSavedAt]=useState(null);
  const [loadRetry,setLoadRetry]=useState(0);
  const path=nano+'/problems/'+problem.id+'/drafts/'+language;
  const dirty=ready&&source!==saved;
  useEffect(()=>{let active=true;setReady(false);setError('');setSavedAt(null);apiRequest(path).then(d=>{if(active){setSource(d.sourceCode);setSaved(d.sourceCode);setSavedAt(d.updatedAt);setReady(true);}}).catch(e=>{if(active)setError(e.message);});return()=>{active=false;};},[path,loadRetry]);
  const save=useCallback(async()=>{
    if(!ready||saving||source===saved)return;
    const snapshot=source;setSaving(true);setError('');
    try{const d=await authMutation(path,{sourceCode:snapshot});setSaved(d.sourceCode);setSavedAt(d.updatedAt);}
    catch(e){setError(e.message);}
    finally{setSaving(false);}
  },[path,source,saved,ready,saving]);
  useEffect(()=>{if(!dirty||saving||error)return;const timer=setTimeout(save,700);return()=>clearTimeout(timer);},[dirty,saving,error,save]);
  useEffect(()=>{
    if(!dirty&&!saving)return;
    const handler=e=>{e.preventDefault();e.returnValue='';};
    window.addEventListener('beforeunload',handler);
    return()=>window.removeEventListener('beforeunload',handler);
  },[dirty,saving]);
  return <article data-testid="coding-editor" className="mt-5 rounded-2xl bg-gray-900 p-4 md:p-6 border border-purple-600/40">
    <div className="flex justify-end"><button className={secondary} disabled={dirty||saving} onClick={onClose}>Close coding problem</button></div>
    <div className="grid lg:grid-cols-2 gap-6 mt-4"><ProblemStatement problem={problem}/>
      <div className="min-w-0 space-y-3">
        <h3 className="font-bold text-xl">Code workspace</h3>
        <label className="block">Programming language<select className={field} value={language} disabled={dirty||saving} onChange={e=>setLanguage(e.target.value)}>{problem.languages.map(l=><option key={l.language} value={l.language}>{names[l.language]}</option>)}</select></label>
        {!ready&&!error&&<p role="status">Loading your draft…</p>}
        {!ready&&error&&<button className={secondary} onClick={()=>setLoadRetry(n=>n+1)}>Retry loading draft</button>}
        <ErrorText error={error}/>
        {ready&&<>
          <label className="block">Source code<textarea data-testid="coding-source" className={field+' font-mono min-h-72 resize-y text-sm'} rows={14} spellCheck={false} autoCapitalize="off" autoComplete="off" maxLength={32768} value={source} onChange={e=>{setSource(e.target.value);setError('');}}/></label>
          <div className="flex flex-wrap gap-3 items-center"><button className={secondary} disabled={!dirty||saving} onClick={save}>Save coding draft</button>{dirty&&!saving&&<button type="button" className={secondary} onClick={()=>{setSource(saved);setError('');}}>Discard unsaved changes</button>}
            <span role="status" className="text-xs text-gray-400">{saving?'Saving draft…':dirty?'Unsaved changes':savedAt?'Draft saved privately':'Starter code loaded'}</span>
            <span className="text-xs text-gray-400">{source.length} / 32768 characters</span>
          </div>
          <p className="text-xs text-gray-400">Your source is stored privately. Save before leaving this problem. A saved draft is not a judged submission.</p>
          <StudentSubmissions versionId={problem.id} language={language} source={source} onAccepted={onActivity}/>
        </>}
      </div>
    </div>
  </article>;
}
export function StudentCoding(){
  const [filters,setFilters]=useState({}),[search,setSearch]=useState(''),[difficulty,setDifficulty]=useState(''),[topic,setTopic]=useState(''),[solved,setSolved]=useState('');
  const [topics,setTopics]=useState([]),[topicError,setTopicError]=useState(''),[problem,setProblem]=useState(null),[error,setError]=useState(''),[busy,setBusy]=useState(false);
  const state=useCatalog(nano+'/problems',filters);
  const refreshTopics=useCallback(()=>apiRequest(nano+'/topics').then(r=>{setTopics(r);setTopicError('');}).catch(e=>setTopicError(e.message)),[]);
  useEffect(()=>{refreshTopics();},[refreshTopics]);
  useEffect(()=>{const refresh=()=>state.refresh();window.addEventListener('nano-activity',refresh);return()=>window.removeEventListener('nano-activity',refresh);},[state.refresh]);
  const open=async id=>{if(problem||busy)return;setBusy(true);setError('');try{setProblem(await apiRequest(nano+'/problems/'+id));}catch(e){setError(e.message);}finally{setBusy(false);}};
  const apply=e=>{e.preventDefault();setFilters(Object.fromEntries(Object.entries({search:search.trim(),difficulty,topic,solved}).filter(([,v])=>v!=='')));state.setPage(0);};
  return <section className="my-10" aria-label="DSA coding practice">
    <div className="flex flex-wrap justify-between gap-2 mb-3"><h2 className="text-2xl font-bold">DSA coding practice</h2><button className="text-cyan-300 text-sm" onClick={()=>{state.refresh();refreshTopics();}}>Refresh coding problems</button></div>
    <p className="text-gray-400 mb-3">Practice data structures and algorithms, preserve your own code drafts, and inspect sample tests.</p>
    {problem?<Editor key={problem.id} problem={problem} onClose={()=>setProblem(null)} onActivity={state.refresh}/>:<>
      <form onSubmit={apply} className="grid sm:grid-cols-2 lg:grid-cols-5 gap-2 bg-gray-900 p-4 rounded-xl items-end">
        <label>Search problems<input className={field} maxLength={160} value={search} onChange={e=>setSearch(e.target.value)}/></label>
        <label>Difficulty<select className={field} value={difficulty} onChange={e=>setDifficulty(e.target.value)}><option value="">All difficulties</option>{['EASY','MEDIUM','HARD'].map(x=><option key={x}>{x}</option>)}</select></label>
        <label>Topic<select className={field} value={topic} onChange={e=>setTopic(e.target.value)}><option value="">All topics</option>{topics.map(x=><option key={x}>{x}</option>)}</select></label>
        <label>Solution status<select className={field} value={solved} onChange={e=>setSolved(e.target.value)}><option value="">All problems</option><option value="true">Solved</option><option value="false">Not solved</option></select></label>
        <button className={button}>Apply coding filters</button>
      </form>
      <ErrorText error={topicError||error}/>
      {busy?<p role="status">Opening problem…</p>:<CatalogRows state={state} open={open}/>}
    </>}
  </section>;
}
const initialForm=()=>({title:'',topic:'',difficulty:'EASY',statement:'',inputFormat:'',outputFormat:'',constraintsText:'',timeLimitMs:1000,memoryLimitMb:256,languages:[{language:'JAVA',starterCode:starters.JAVA}]});
function ProblemForm({problem,onSaved,onCancel}){
  const [form,setForm]=useState(problem?{...problem,languages:problem.languages}:initialForm),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const change=(k,v)=>setForm(f=>({...f,[k]:v}));
  const toggle=l=>change('languages',form.languages.some(x=>x.language===l)?form.languages.filter(x=>x.language!==l):[...form.languages,{language:l,starterCode:starters[l]}]);
  const save=async e=>{e.preventDefault();if(!form.languages.length||busy)return;setBusy(true);setError('');try{
    const body=Object.fromEntries(Object.keys(initialForm()).map(k=>[k,form[k]]));
    body.timeLimitMs=Number(body.timeLimitMs);body.memoryLimitMb=Number(body.memoryLimitMb);
    onSaved(await authMutation(admin+'/problems'+(problem?'/'+problem.id:''),body));
  }catch(e){setError(e.message);}finally{setBusy(false);}};
  return <form onSubmit={save} className="space-y-3 bg-gray-800/40 rounded-xl border border-gray-700 p-4">
    <h3 className="text-xl font-semibold">{problem?'Edit draft version':'Create coding problem'}</h3>
    <div className="grid sm:grid-cols-3 gap-3"><label>Problem title<input required maxLength={160} value={form.title} onChange={e=>change('title',e.target.value)} className={field}/></label>
    <label>Problem topic<input required maxLength={100} value={form.topic} onChange={e=>change('topic',e.target.value)} className={field}/></label>
    <label>Problem difficulty<select className={field} value={form.difficulty} onChange={e=>change('difficulty',e.target.value)}>{['EASY','MEDIUM','HARD'].map(x=><option key={x}>{x}</option>)}</select></label></div>
    {[['Problem statement','statement',12000],['Input format','inputFormat',4000],['Output format','outputFormat',4000],['Constraints','constraintsText',4000]].map(([label,k,max])=><label key={k} className="block">{label}<textarea required maxLength={max} rows={3} value={form[k]} onChange={e=>change(k,e.target.value)} className={field}/></label>)}
    <div className="grid sm:grid-cols-2 gap-3"><label>Time limit (milliseconds)<input className={field} required type="number" min={250} max={5000} value={form.timeLimitMs} onChange={e=>change('timeLimitMs',e.target.value)}/></label><label>Memory limit (MiB)<input className={field} required type="number" min={64} max={512} value={form.memoryLimitMb} onChange={e=>change('memoryLimitMb',e.target.value)}/></label></div>
    <fieldset><legend>Languages and starter code</legend><p className="text-xs text-gray-400">Only verified runtimes can execute submissions; authoring support does not enable execution.</p>
      {Object.entries(names).map(([l,name])=><div className="mt-2" key={l}><label><input type="checkbox" checked={form.languages.some(x=>x.language===l)} onChange={()=>toggle(l)} className="mr-2"/>{name}</label>{form.languages.some(x=>x.language===l)&&<label className="block text-sm">{name} starter code<textarea className={field+' font-mono'} maxLength={32768} rows={5} value={form.languages.find(x=>x.language===l).starterCode} onChange={e=>change('languages',form.languages.map(x=>x.language===l?{...x,starterCode:e.target.value}:x))}/></label>}</div>)}
    </fieldset><ErrorText error={error}/><div className="flex flex-wrap gap-2"><button className={button} disabled={busy||!form.languages.length}>{problem?'Save draft problem':'Create draft problem'}</button><button type="button" className={secondary} onClick={onCancel}>Cancel editing</button></div>
  </form>;
}
function AdminDetail({detail,onChange,onClose}){
  const p=detail.problem,isDraft=p.status==='DRAFT';
  const [editing,setEditing]=useState(false),[sample,setSample]=useState(true),[input,setInput]=useState(''),[output,setOutput]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const action=async(path,body)=>{if(busy)return;setBusy(true);setError('');try{onChange(await authMutation(admin+'/problems/'+p.id+path,body));return true;}catch(e){setError(e.message);return false;}finally{setBusy(false);}};
  const add=async e=>{e.preventDefault();if(await action('/tests',{sample,inputText:input,expectedOutput:output})){setInput('');setOutput('');}};
  if(editing)return <ProblemForm problem={p} onCancel={()=>setEditing(false)} onSaved={d=>{setEditing(false);onChange(d);}}/>;
  const canPublish=detail.tests.some(t=>t.sample)&&detail.tests.some(t=>!t.sample);
  return <article className="bg-gray-900 rounded-xl p-4 border border-purple-500/30 mt-4">
    <div className="flex justify-between items-center mb-3"><h3 className="font-semibold text-xl">Manage {p.title} · v{p.version} ({p.status.toLowerCase()})</h3><button className={secondary} onClick={onClose}>Close problem management</button></div>
    <div className="grid lg:grid-cols-2 gap-5"><ProblemStatement problem={p}/><div>
      <h4 className="font-semibold">Test cases ({detail.tests.length}/40)</h4>
      <p className="text-sm text-gray-400">Hidden cases are available only to authorized administrators and the isolated judge.</p>
      <div className="space-y-2 mt-2">{detail.tests.map(t=><details key={t.id} className="bg-gray-800 rounded p-2">
        <summary>Test {t.position} · {t.sample?'Sample':'Hidden'}</summary><div><span className="text-sm">Input</span><pre className="whitespace-pre-wrap break-words">{t.inputText||'(empty)'}</pre><span className="text-sm">Expected output</span><pre className="whitespace-pre-wrap break-words">{t.expectedOutput||'(empty)'}</pre>{isDraft&&<button disabled={busy} className="text-rose-300 text-sm mt-1" onClick={()=>action('/tests/'+t.id+'/remove')}>Remove test {t.position}</button>}</div>
      </details>)}</div>
      {isDraft&&<form onSubmit={add} className="space-y-2 mt-4 bg-gray-800/60 rounded-lg p-3"><h4 className="font-semibold">Add test case</h4>
        <label>Visibility<select aria-label="Test visibility" className={field} value={sample?'sample':'hidden'} onChange={e=>setSample(e.target.value==='sample')}><option value="sample">Sample</option><option value="hidden">Hidden</option></select></label>
        <label className="block">Test input<textarea className={field+' font-mono'} maxLength={8192} value={input} onChange={e=>setInput(e.target.value)} rows={3}/></label>
        <label className="block">Expected test output<textarea className={field+' font-mono'} maxLength={8192} value={output} onChange={e=>setOutput(e.target.value)} rows={3}/></label>
        <button className={button} disabled={busy||detail.tests.length>=40}>Add coding test</button>
      </form>}
    </div></div>
    <ErrorText error={error}/>
    <div className="flex flex-wrap gap-2 mt-4">
      {isDraft?<><button className={secondary} disabled={busy} onClick={()=>setEditing(true)}>Edit coding draft</button><button className="px-4 py-2 rounded-lg bg-emerald-700 disabled:opacity-40" disabled={busy||!canPublish} onClick={()=>action('/publish')}>Publish coding problem</button>{!canPublish&&<p className="text-gray-400 self-center text-sm">One sample and one hidden test required.</p>}</>:<><button className={secondary} disabled={busy} onClick={()=>action('/revisions')}>Create draft revision</button>{p.status==='PUBLISHED'&&<button className="px-4 py-2 rounded-lg bg-rose-900 disabled:opacity-40" disabled={busy} onClick={()=>action('/archive')}>Archive coding problem</button>}</>}
    </div>
    {!isDraft&&<p className="text-gray-400 text-sm mt-2">Published versions are immutable; edit via a draft revision.</p>}
  </article>;
}
export function AdminCoding(){
  const state=useCatalog(admin+'/problems');
  const [create,setCreate]=useState(false),[detail,setDetail]=useState(null),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const change=d=>{setCreate(false);setDetail(d);state.refresh();};
  const open=async id=>{if(busy)return;setBusy(true);setError('');try{setDetail(await apiRequest(admin+'/problems/'+id));}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <section className="my-10" aria-label="DSA problem management">
    <div className="flex flex-wrap justify-between gap-2"><h2 className="text-2xl font-bold">Nano coding problem management</h2><button className={button} disabled={busy||create||!!detail} onClick={()=>setCreate(true)}>New coding problem</button></div>
    <ErrorText error={error}/>
    {create?<div className="mt-4"><ProblemForm onSaved={change} onCancel={()=>setCreate(false)}/></div>:detail?<AdminDetail key={detail.problem.id} detail={detail} onChange={change} onClose={()=>{setDetail(null);state.refresh();}}/>:busy?<p role="status">Opening problem…</p>:<CatalogRows state={state} open={open} adminView/>}
  </section>;
}
