import { useState } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Routes, Route, Link, NavLink, Navigate, useNavigate } from 'react-router-dom'
import { Dashboard } from './Dashboard'
import { Transactions } from './Transactions'
import { Upload } from './Upload'
import { api } from './api'
import './style.css'

function Auth({register=false}:{register?:boolean}) {
  const [error,setError] = useState('')
  const navigate = useNavigate()
  const action = register ? 'Create account' : 'Log in'
  return <main className="auth">
    <form onSubmit={async e=>{
      e.preventDefault()
      const data = Object.fromEntries(new FormData(e.currentTarget))
      try {
        const result = await api<{token:string}>(register ? 'auth/register' : 'auth/login','POST',data)
        sessionStorage.setItem('token',result.token)
        navigate(register ? '/upload' : '/')
      } catch (err) { setError((err as Error).message) }
    }}>
      <h1>{action}</h1>
      <label>Email<input name="email" type="email" autoComplete="email" required/></label>
      <label>Password<input name="password" type="password" autoComplete={register?'new-password':'current-password'} required/></label>
      {error && <p role="alert">{error}</p>}
      <button>{action}</button>
      <p>{register?'Already registered? ':'New to SpendLens? '}<Link to={register?'/login':'/register'}>{register?'Log in':'Create account'}</Link></p>
    </form>
  </main>
}

function PrivatePages() {
  if (!sessionStorage.getItem('token')) return <Navigate to="/login" replace/>
  return <>
    <nav>
      <NavLink to="/">Dashboard</NavLink>
      <NavLink to="/transactions">Transactions</NavLink>
      <NavLink to="/upload">Upload</NavLink>
    </nav>
    <Routes>
      <Route path="/" element={<Dashboard/>}/>
      <Route path="/transactions" element={<Transactions/>}/>
      <Route path="/upload" element={<Upload/>}/>
    </Routes>
  </>
}

createRoot(document.getElementById('root')!).render(<BrowserRouter>
  <header><Link className="brand" to="/">SpendLens</Link></header>
  <Routes>
    <Route path="/login" element={<Auth/>}/>
    <Route path="/register" element={<Auth register/>}/>
    <Route path="*" element={<PrivatePages/>}/>
  </Routes>
</BrowserRouter>)
