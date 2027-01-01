import React from 'react';
import {useAuth} from '../context/AuthContext';
import PortalGate from './PortalGate';
import {StudentLearning} from './NanoLearning';
import {StudentAssessments} from './NanoAssessments';
import {StudentCertificates} from './NanoCertificates';

function StudentHome(){
  const {user}=useAuth();
  return <section className="container mx-auto px-6 py-12">
    <div className="rounded-3xl border border-purple-500/20 bg-gradient-to-br from-purple-950/40 to-gray-900 p-8 mb-8">
      <p className="text-purple-300 font-semibold mb-2">Nano Student</p>
      <h1 className="text-3xl md:text-4xl font-bold">Welcome, {user.name}</h1>
      <p className="text-gray-400 mt-2">{user.email} · {user.stream || 'Learning stream not selected'}</p>
    </div>
    <StudentLearning/>
    <StudentAssessments/>
    <StudentCertificates/>
    <div className="grid md:grid-cols-2 gap-5">{['Resource vault & internships'].map(label=><article key={label} className="p-6 rounded-2xl border border-gray-800 bg-gray-900"><h2 className="font-bold">{label}</h2><p className="text-gray-400 mt-2">Planned for a later Nano development chunk.</p></article>)}</div>
  </section>;
}
export default function StudentHub(){return <PortalGate role="nano" title="Student Hub"><StudentHome/></PortalGate>;}
