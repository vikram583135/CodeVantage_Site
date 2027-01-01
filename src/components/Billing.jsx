import React, { useEffect, useState } from 'react';
import { apiRequest, authMutation } from '../api/auth';

const money = new Intl.NumberFormat('en-IN', { currency: 'INR', style: 'currency' });
const input = 'block w-full rounded-lg bg-gray-800 border border-gray-700 p-2 mt-1';
const statusLabel = { DRAFT:'Draft', ISSUED:'Issued', PARTIAL:'Partially paid', PAID:'Paid', OVERDUE:'Overdue' };

export function InvoiceCreator({ project, onCreated }) {
  const [description,setDescription]=useState('');
  const [amount,setAmount]=useState('');
  const [dueDate,setDueDate]=useState('');
  const [busy,setBusy]=useState(false);
  const [error,setError]=useState('');
  const [success,setSuccess]=useState('');
  const submit=async e=>{
    e.preventDefault(); if(busy)return;
    setBusy(true);setError('');setSuccess('');
    try {
      await authMutation('/api/admin/projects/'+project.id+'/invoices',{description,amount,dueDate});
      setDescription('');setAmount('');setDueDate('');
      setSuccess('Draft invoice created. Issue it from Billing.');
      onCreated();
    } catch(err){setError(err.message);} finally{setBusy(false);}
  };
  return <details className="mt-4 border-t border-gray-700 pt-4">
    <summary className="cursor-pointer text-cyan-300 font-semibold">Create invoice</summary>
    <form onSubmit={submit} className="space-y-3 mt-3" aria-label="Create invoice">
      <label className="block text-sm">Invoice description<textarea className={input} rows={2} required maxLength={2000} value={description} onChange={e=>setDescription(e.target.value)}/></label>
      <label className="block text-sm">Invoice amount (INR)<input className={input} type="number" min="0.01" max="9999999999.99" step="0.01" required value={amount} onChange={e=>setAmount(e.target.value)}/></label>
      <label className="block text-sm">Invoice due date<input className={input} type="date" required value={dueDate} onChange={e=>setDueDate(e.target.value)}/></label>
      {error && <p role="alert" className="text-rose-300">{error}</p>}
      {success && <p role="status" className="text-emerald-300">{success}</p>}
      <button disabled={busy} className="px-4 py-2 rounded-lg bg-blue-600" type="submit">Create Draft Invoice</button>
    </form>
  </details>;
}

function PaymentForm({invoice,reload}){
  const [amount,setAmount]=useState('');
  const [method,setMethod]=useState('UPI');
  const [paymentDate,setPaymentDate]=useState('');
  const [reference,setReference]=useState('');
  const [busy,setBusy]=useState(false);
  const [error,setError]=useState('');
  const record=async e=>{
    e.preventDefault(); if(busy)return;
    setBusy(true);setError('');
    try{
      await authMutation('/api/admin/invoices/'+invoice.id+'/payments',{amount,method,paymentDate,reference});
      reload();
    }catch(err){setError(err.message);}finally{setBusy(false);}
  };
  return <form onSubmit={record} aria-label="Record payment" className="mt-4 border-t border-gray-700 pt-4 space-y-3">
    <h4 className="font-semibold">Record an existing payment</h4>
    <p className="text-gray-400 text-xs">This updates the ledger only; it does not transfer money.</p>
    <label className="block text-sm">Payment amount (INR)<input type="number" min="0.01" max={invoice.balance} step="0.01" required className={input} value={amount} onChange={e=>setAmount(e.target.value)}/></label>
    <label className="block text-sm">Payment method<select value={method} onChange={e=>setMethod(e.target.value)} className={input}>
      <option value="UPI">UPI</option><option value="BANK_TRANSFER">Bank transfer</option><option value="CASH">Cash</option><option value="OTHER">Other</option>
    </select></label>
    <label className="block text-sm">Payment date<input type="date" required className={input} value={paymentDate} onChange={e=>setPaymentDate(e.target.value)}/></label>
    <label className="block text-sm">Payment reference (not bank/card details)<input required maxLength={120} className={input} value={reference} onChange={e=>setReference(e.target.value)}/></label>
    {error && <p role="alert" className="text-rose-300">{error}</p>}
    <button type="submit" disabled={busy} className="px-4 py-2 rounded-lg bg-emerald-700">Record Payment</button>
  </form>;
}

function InvoiceCard({entry,admin,reload}){
  const {invoice,projectTitle,owner}=entry;
  const [busy,setBusy]=useState(false);
  const [error,setError]=useState('');
  const issue=async()=>{
    if(busy)return;setBusy(true);setError('');
    try{await authMutation('/api/admin/invoices/'+invoice.id+'/issue');reload();}
    catch(err){setError(err.message);}finally{setBusy(false);}
  };
  return <article className="p-6 rounded-2xl border border-gray-800 bg-gray-900" data-testid="invoice">
    <div className="flex justify-between flex-wrap gap-3"><h3 className="font-bold text-lg">{projectTitle || 'Project invoice'}</h3><span className="rounded-full px-3 py-1 bg-gray-800 text-cyan-300 text-sm">{statusLabel[invoice.status]}</span></div>
    <p className="text-xs text-gray-400 break-all mt-2">{invoice.invoiceNumber}</p>
    {owner && <p className="text-xs text-cyan-300 mt-1">{owner.company || owner.name} · {owner.email}</p>}
    <p className="whitespace-pre-wrap break-words my-4">{invoice.description}</p>
    <dl className="grid grid-cols-2 gap-3 text-sm">
      <div><dt className="text-gray-400">Amount</dt><dd>{money.format(invoice.amount)}</dd></div>
      <div><dt className="text-gray-400">Paid</dt><dd>{money.format(invoice.paidAmount)}</dd></div>
      <div><dt className="text-gray-400">Balance</dt><dd className="font-bold text-cyan-200">{money.format(invoice.balance)}</dd></div>
      <div><dt className="text-gray-400">Due date</dt><dd>{invoice.dueDate}</dd></div>
    </dl>
    {invoice.payments.length>0 && <div className="mt-4"><h4 className="font-semibold text-sm">Recorded payments</h4>
      <ul className="text-xs space-y-2 mt-2">{invoice.payments.map(p=><li key={p.id} className="p-3 rounded-lg bg-gray-800 break-words">{money.format(p.amount)} · {p.paymentDate} · {p.method.replace('_',' ')} · {p.reference}</li>)}</ul></div>}
    {admin && invoice.status==='DRAFT' && <div className="mt-4">
      <p className="text-gray-400 text-xs mb-2">Issuing makes this billing record visible to the client.</p>
      {error && <p role="alert" className="text-rose-300">{error}</p>}
      <button disabled={busy} onClick={issue} className="px-4 py-2 bg-blue-700 rounded-lg">Issue Invoice</button>
    </div>}
    {admin && invoice.status!=='DRAFT' && invoice.balance>0 && <PaymentForm invoice={invoice} reload={reload}/>}
  </article>;
}

function InvoiceList({admin=false,revision=0}){
  const [page,setPage]=useState(0);
  const [refresh,setRefresh]=useState(0);
  const [data,setData]=useState(null);
  const [error,setError]=useState('');
  const reload=()=>setRefresh(n=>n+1);
  const path=admin?'/api/admin/invoices':'/api/pro/invoices';
  useEffect(()=>{
    let active=true;setData(null);setError('');
    apiRequest(path+'?page='+page+'&size=10').then(r=>{if(active)setData(r);}).catch(e=>{if(active)setError(e.message);});
    return()=>{active=false;};
  },[path,page,refresh,revision]);
  return <section className="my-10"><div className="flex justify-between items-center mb-4"><h2 className="text-2xl font-bold">{admin?'Billing & payment ledger':'My invoices & payments'}</h2><button className="text-cyan-300 text-sm" onClick={reload}>Refresh invoices</button></div>
    {error && <p role="alert" className="text-rose-300">{error}</p>}
    {!data&&!error&&<p role="status">Loading invoices…</p>}
    {data&&<>
      {data.content.length===0&&<p className="text-gray-400">No invoices yet.</p>}
      <div className="grid lg:grid-cols-2 gap-4">{data.content.map(entry=><InvoiceCard key={entry.invoice.id} entry={entry} admin={admin} reload={reload}/>)}</div>
      <div className="flex items-center justify-between mt-4 text-sm"><button disabled={page===0} onClick={()=>setPage(p=>p-1)}>Previous</button><span>Page {page+1} of {Math.max(1,data.totalPages)}</span><button disabled={page+1>=data.totalPages} onClick={()=>setPage(p=>p+1)}>Next</button></div>
    </>}
  </section>;
}
export function ClientInvoices(){return <InvoiceList/>;}
export function AdminInvoices({revision}){return <InvoiceList admin revision={revision}/>;}
