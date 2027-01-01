import React,{useState} from 'react';
import {useLocation,Link} from 'react-router-dom';
import {authMutation} from '../api/auth';
import {useAuth} from '../context/AuthContext';

export default function AccountAction(){
  const location=useLocation(),{openAuthModal,refreshSession}=useAuth();
  const [action]=useState(()=>{
    const fragment=new URLSearchParams(location.hash.slice(1)),query=new URLSearchParams(location.search);
    const token=fragment.get('token'),purpose=fragment.get('purpose');
    if(token&&['verify','reset'].includes(purpose))return {mode:purpose,token};
    return {mode:query.get('mode')==='resend'?'resend':'forgot',token:null};
  });
  const [email,setEmail]=useState(''),[password,setPassword]=useState(''),[message,setMessage]=useState(''),[error,setError]=useState(''),[busy,setBusy]=useState(false);
  const mode=action.mode;
  const submit=async e=>{
    e.preventDefault();if(busy)return;setBusy(true);setError('');setMessage('');
    try{
      if(mode==='verify'){
        await authMutation('/api/auth/verify-email',{token:action.token});
        setMessage('Email verified. You can now sign in.');
      } else if(mode==='reset'){
        await authMutation('/api/auth/reset-password',{token:action.token,password});
        await refreshSession();setPassword('');setMessage('Password reset. Sign in with your new password.');
      } else {
        await authMutation(mode==='resend'?'/api/auth/request-verification':'/api/auth/forgot-password',{email});
        setMessage('If an eligible account exists, an email will be sent. Check your inbox.');
      }
    }catch(err){setError(err.status===400?'This link may be invalid or expired, or the details are not valid.':err.message);}
    finally{setBusy(false);}
  };
  const title={forgot:'Reset your password',resend:'Resend verification email',verify:'Verify your email',reset:'Choose a new password'}[mode];
  return <section className="container mx-auto px-6 py-16"><div className="max-w-lg mx-auto p-8 rounded-2xl bg-gray-900 border border-gray-800">
    <h1 className="text-3xl font-bold mb-4">{title}</h1>
    {!message&&<form onSubmit={submit} className="space-y-4">
      {['forgot','resend'].includes(mode)&&<label className="block">Email address<input type="email" autoComplete="email" required maxLength={254} value={email} onChange={e=>setEmail(e.target.value)} className="block w-full bg-gray-800 p-3 rounded mt-2"/></label>}
      {mode==='reset'&&<label className="block">New password<input type="password" autoComplete="new-password" required minLength={12} maxLength={72} value={password} onChange={e=>setPassword(e.target.value)} className="block w-full bg-gray-800 p-3 rounded mt-2"/></label>}
      {mode==='verify'&&<p className="text-gray-400">Confirm that you want to verify the account associated with this one-time link.</p>}
      {error&&<p role="alert" className="text-rose-300">{error}</p>}
      <button type="submit" disabled={busy} className="rounded-xl bg-blue-600 px-6 py-3 font-bold">{busy?'Please wait…':mode==='verify'?'Verify Email':mode==='reset'?'Reset Password':'Send Email'}</button>
    </form>}
    {message&&<p role="status" className="text-emerald-300">{message}</p>}
    <div className="mt-6 flex gap-4"><button onClick={()=>openAuthModal('login')} className="text-cyan-300 underline">Sign In</button><Link to="/" className="text-gray-400">Back home</Link></div>
  </div></section>;
}
