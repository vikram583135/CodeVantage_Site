import React from 'react';
import {useAuth} from '../context/AuthContext';
import PortalGate from './PortalGate';
import NanoActivity from './NanoActivity';
import {StudentLearning} from './NanoLearning';
import {StudentCoding} from './NanoCoding';
import {StudentAssessments} from './NanoAssessments';
import {StudentCertificates} from './NanoCertificates';
import {StudentResources,StudentOpportunities} from './NanoResources';

function StudentHome(){
  const {user}=useAuth();
  return <section className="container mx-auto px-6 py-12">
    <div className="rounded-3xl border border-purple-500/20 bg-gradient-to-br from-purple-950/40 to-gray-900 p-8 mb-8">
      <p className="text-purple-300 font-semibold mb-2">Nano Student</p>
      <h1 className="text-3xl md:text-4xl font-bold">Welcome, {user.name}</h1>
      <p className="text-gray-400 mt-2">{user.email} · {user.stream || 'Learning stream not selected'}</p>
    </div>
    <NanoActivity/>
    <StudentLearning/>
    <StudentAssessments/>
    <StudentCoding/>
    <StudentCertificates/>
    <StudentResources/>
    <StudentOpportunities/>
  </section>;
}
export default function StudentHub(){return <PortalGate role="nano" title="Student Hub"><StudentHome/></PortalGate>;}
