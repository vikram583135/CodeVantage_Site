import React from 'react';
import {Link} from 'react-router-dom';
import {useAuth} from '../context/AuthContext';

export default function ResourceVault(){
  const {user,openAuthModal}=useAuth();
  return <section className="py-20 bg-gray-950 text-white"><div className="container mx-auto px-6 text-center"><h2 className="text-4xl font-bold mb-4 bg-gradient-to-r from-purple-400 to-pink-600 bg-clip-text text-transparent">The Resource Vault</h2><p className="text-gray-400 max-w-2xl mx-auto">Explore administrator-curated learning references, videos, and project resources in your Nano student portal.</p>
    {user?.role==='nano'?<Link to="/student-hub" className="inline-block mt-6 px-6 py-3 rounded-xl bg-purple-600">Open My Resource Vault</Link>:!user?<button onClick={()=>openAuthModal('login')} className="mt-6 px-6 py-3 rounded-xl bg-purple-600">Sign in to Nano</button>:<p className="mt-6 text-gray-400">This vault is available to Nano student accounts.</p>}
  </div></section>;
}
