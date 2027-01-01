import React,{useEffect,useState} from 'react';
import {apiRequest,authMutation} from '../api/auth';
const field='block w-full bg-gray-800 p-2 rounded-lg border border-gray-700 mt-1';
function usePage(path,size=10){
  const [page,setPage]=useState(0),[revision,setRevision]=useState(0),[data,setData]=useState(null),[error,setError]=useState('');
  useEffect(()=>{let active=true;setData(null);setError('');apiRequest(path+'?page='+page+'&size='+size).then(r=>{if(active)setData(r);}).catch(e=>{if(active)setError(e.message);});return()=>{active=false;};},[path,size,page,revision]);
  return {data,error,page,setPage,reload:()=>setRevision(n=>n+1),first:()=>{setPage(0);setRevision(n=>n+1);}};
}
function Pages({state}){return state.data&&<div className="flex justify-between text-sm mt-4"><button disabled={state.page===0} onClick={()=>state.setPage(p=>p-1)}>Previous</button><span>Page {state.page+1} of {Math.max(1,state.data.totalPages)}</span><button disabled={state.page+1>=state.data.totalPages} onClick={()=>state.setPage(p=>p+1)}>Next</button></div>;}
function NewQuiz({reload}){
  const tracks=usePage('/api/admin/learning/tracks',50);
  const [trackId,setTrackId]=useState(''),[title,setTitle]=useState(''),[pass,setPass]=useState('70'),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const create=async e=>{e.preventDefault();if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/quizzes',{trackId,title,passPercent:Number(pass)});setTitle('');reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <form onSubmit={create} className="p-5 bg-gray-900 border border-gray-800 rounded-xl space-y-3"><div className="flex justify-between items-center"><h3 className="text-xl font-bold">Create assessment</h3><button type="button" className="text-cyan-300 text-sm" onClick={tracks.reload}>Refresh assessment tracks</button></div>
    <label className="block">Assessment track<select aria-label="Assessment track" required className={field} value={trackId} onChange={e=>setTrackId(e.target.value)}><option value="">Choose a published track</option>{tracks.data?.content.filter(t=>t.published).map(t=><option key={t.id} value={t.id}>{t.title}</option>)}</select></label>
    <label className="block">Assessment title<input required maxLength={160} value={title} onChange={e=>setTitle(e.target.value)} className={field}/></label>
    <label className="block">Passing score (%)<input required type="number" min={1} max={100} value={pass} onChange={e=>setPass(e.target.value)} className={field}/></label>
    {(error||tracks.error)&&<p role="alert" className="text-rose-300">{error||tracks.error}</p>}<button type="submit" disabled={busy} className="px-4 py-2 bg-purple-600 rounded-lg">Create Draft Assessment</button>
  </form>;
}
function QuestionForm({quiz,reload}){
  const [prompt,setPrompt]=useState(''),[options,setOptions]=useState(['','','','']),[correct,setCorrect]=useState('0'),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const add=async e=>{e.preventDefault();if(busy)return;setBusy(true);setError('');try{await authMutation('/api/admin/learning/quizzes/'+quiz.id+'/questions',{prompt,options,correctIndex:Number(correct)});reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <form onSubmit={add} className="mt-4 space-y-3 border-t border-gray-700 pt-4"><h4 className="font-semibold">Add question</h4>
    <label className="block">Question prompt<textarea required maxLength={2000} className={field} value={prompt} onChange={e=>setPrompt(e.target.value)}/></label>
    {options.map((option,i)=><label className="block" key={i}>Option {i+1}<input value={option} required maxLength={300} className={field} onChange={e=>setOptions(old=>old.map((v,j)=>j===i?e.target.value:v))}/></label>)}
    <label className="block">Correct option<select value={correct} onChange={e=>setCorrect(e.target.value)} className={field}>{options.map((_,i)=><option key={i} value={i}>Option {i+1}</option>)}</select></label>
    {error&&<p role="alert" className="text-rose-300">{error}</p>}<button type="submit" disabled={busy} className="px-4 py-2 bg-purple-600 rounded-lg">Add Question</button>
  </form>;
}
function AdminQuizCard({entry,reload}){
  const {quiz,questions}=entry;const [busy,setBusy]=useState(false),[error,setError]=useState('');
  const publish=async()=>{setBusy(true);setError('');try{await authMutation('/api/admin/learning/quizzes/'+quiz.id+'/publish');reload();}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <article data-testid="admin-quiz" className="p-6 rounded-xl bg-gray-900 border border-gray-800"><h3 className="text-xl font-bold">{quiz.title}</h3><p className="text-sm text-gray-400">{quiz.trackTitle} · Pass {quiz.passPercent}% · {quiz.published?'Published':'Draft'}</p>
    <div className="space-y-3 mt-4">{questions.map(q=><article key={q.id} className="p-3 bg-gray-800 rounded-lg"><h4>{q.position}. {q.prompt}</h4><ol className="text-sm mt-2">{q.options.map((o,i)=><li className={i===q.correctIndex?'text-emerald-300':'text-gray-300'} key={i}>{i+1}. {o}{i===q.correctIndex?' (Correct)':''}</li>)}</ol></article>)}</div>
    {!quiz.published&&<><QuestionForm quiz={quiz} reload={reload}/><button onClick={publish} disabled={busy||questions.length===0} className="mt-4 px-4 py-2 bg-emerald-700 rounded-lg disabled:opacity-50">Publish Assessment</button></>}
    {error&&<p role="alert" className="text-rose-300">{error}</p>}</article>;
}
export function AdminAssessments(){
  const state=usePage('/api/admin/learning/quizzes');
  return <section className="my-10"><h2 className="text-2xl font-bold mb-4">Nano assessments</h2><NewQuiz reload={state.first}/>{state.error&&<p role="alert" className="text-rose-300">{state.error}</p>}
    {state.data&&<div className="grid lg:grid-cols-2 gap-5 mt-4">{state.data.content.map(x=><AdminQuizCard key={x.quiz.id} entry={x} reload={state.reload}/>)}</div>}<Pages state={state}/></section>;
}
export function StudentAssessments(){
  const state=usePage('/api/nano/learning/quizzes');
  const [taking,setTaking]=useState(null),[answers,setAnswers]=useState({}),[result,setResult]=useState(null),[submission,setSubmission]=useState(null),[busy,setBusy]=useState(false),[error,setError]=useState('');
  const start=async id=>{setBusy(true);setError('');setResult(null);try{setTaking(await apiRequest('/api/nano/learning/quizzes/'+id));setAnswers({});setSubmission(crypto.randomUUID());}catch(e){setError(e.message);}finally{setBusy(false);}};
  const submit=async e=>{e.preventDefault();if(!taking||busy)return;setBusy(true);setError('');try{setResult(await authMutation('/api/nano/learning/quizzes/'+taking.quiz.id+'/attempts',{submissionId:submission,answers}));state.reload();window.dispatchEvent(new Event('nano-activity'));}catch(e){setError(e.message);}finally{setBusy(false);}};
  return <section className="my-10"><div className="flex justify-between items-center mb-4"><h2 className="text-2xl font-bold">My assessments</h2><button onClick={state.reload} className="text-cyan-300 text-sm">Refresh assessments</button></div>
    {state.error&&<p role="alert" className="text-rose-300">{state.error}</p>}
    {state.data&&state.data.content.length===0&&<p className="text-gray-400">No assessments are available for your enrolled tracks yet.</p>}
    {state.data&&<div className="grid md:grid-cols-2 gap-4">{state.data.content.map(({quiz,recentAttempts})=><article data-testid="student-quiz" key={quiz.id} className="p-6 bg-gray-900 border border-gray-800 rounded-xl"><h3 className="font-bold text-xl">{quiz.title}</h3><p className="text-sm text-gray-400">{quiz.trackTitle} · {quiz.questionCount} questions · Pass {quiz.passPercent}%</p>
      <button onClick={()=>start(quiz.id)} disabled={busy} className="mt-4 px-4 py-2 bg-purple-600 rounded-lg">Start Assessment</button>
      {recentAttempts.length>0&&<div className="mt-3 text-sm"><h4>Recent attempts</h4>{recentAttempts.map(a=><p key={a.id}>{a.scorePercent}% · {a.passed?'Passed':'Not passed'} · {new Date(a.submittedAt).toLocaleString()}</p>)}</div>}</article>)}</div>}<Pages state={state}/>
    {error&&<p role="alert" className="text-rose-300 mt-4">{error}</p>}
    {taking&&<div className="mt-6 bg-gray-900 p-6 rounded-xl border border-purple-500/30" data-testid="quiz-taking"><h3 className="text-2xl font-bold mb-4">{taking.quiz.title}</h3>
      {!result&&<form onSubmit={submit} className="space-y-4">{taking.questions.map(q=><fieldset key={q.id} className="p-4 rounded-lg bg-gray-800"><legend className="font-semibold">{q.position}. {q.prompt}</legend>{q.options.map((o,i)=><label key={i} className="block my-2"><input type="radio" name={q.id} required checked={answers[q.id]===i} onChange={()=>setAnswers(old=>({...old,[q.id]:i}))} className="mr-2"/>{o}</label>)}</fieldset>)}<button type="submit" disabled={busy||Object.keys(answers).length!==taking.questions.length} className="px-5 py-3 bg-emerald-700 rounded-lg">Submit Assessment</button></form>}
      {result&&<div role="status" className="p-4 bg-gray-800 rounded-lg"><p className="text-2xl font-bold">{result.scorePercent}% — {result.passed?'Passed':'Not passed'}</p><p>{result.correctCount} of {result.totalCount} correct.</p></div>}
      <button onClick={()=>{setTaking(null);setResult(null);}} className="mt-3 text-cyan-300">Close assessment</button></div>}
  </section>;
}
