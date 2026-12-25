import { useState } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Routes, Route, Link, NavLink, Navigate, useNavigate } from 'react-router-dom'
import { Dashboard } from './Dashboard'
import { ThemeToggle } from './ThemeToggle'
import { Transactions } from './Transactions'
import { Upload } from './Upload'
import { api } from './api'
import './style.css'

function Auth({register=false}:{register?:boolean}) {
  const [error,setError] = useState('')
  const navigate = useNavigate()
  const [opening,setOpening] = useState(false)
  async function demo() {
    setOpening(true)
    try {
      const result = await api<{token:string}>('auth/demo','POST')
      sessionStorage.setItem('token', result.token)
      sessionStorage.setItem('demo','true')
      navigate('/')
    } catch (err) { setError((err as Error).message) }
    finally { setOpening(false) }
  }
  const action = register ? 'Create account' : 'Log in'
  return <main className="auth">
    <form onSubmit={async e=>{
      e.preventDefault()
      const data = Object.fromEntries(new FormData(e.currentTarget))
      try {
        const result = await api<{token:string}>(register ? 'auth/register' : 'auth/login','POST',data)
        sessionStorage.removeItem('demo')
        sessionStorage.setItem('token',result.token)
        navigate(register ? '/upload' : '/')
      } catch (err) { setError((err as Error).message) }
    }}>
      <h1>{action}</h1>
      <label>Email<input name="email" type="email" autoComplete="email" required/></label>
      <label>Password<input name="password" type="password" autoComplete={register?'new-password':'current-password'} required/></label>
      {error && <p role="alert">{error}</p>}
      <button disabled={opening}>{action}</button>
      <button type="button" className="quiet" disabled={opening} onClick={demo}>
        {opening?'Opening demo…':'Explore demo'}
      </button>
      <small>Try six months of synthetic transactions without signing up.</small>
      <p>{register?'Already registered? ':'New to SpendLens? '}<Link to={register?'/login':'/register'}>{register?'Log in':'Create account'}</Link></p>
    </form>
  </main>
}

function PrivatePages() {
  const demo = sessionStorage.getItem('demo') === 'true'
  const navigate = useNavigate()
  function leave() {
    sessionStorage.removeItem('token')
    sessionStorage.removeItem('demo')
    navigate('/login',{replace:true})
  }
  if (!sessionStorage.getItem('token')) return <Navigate to="/login" replace/>
  return <>
    <nav>
      <NavLink to="/">Dashboard</NavLink>
      <NavLink to="/transactions">Transactions</NavLink>
      {!demo && <NavLink to="/upload">Upload</NavLink>}
      <button className="quiet" onClick={leave}>{demo?'Exit demo':'Log out'}</button>
    </nav>
    {demo && <div className="demo">Demo mode · Read-only synthetic data · January–June 2025</div>}
    <Routes>
      <Route path="/" element={<Dashboard demo={demo}/>}/>
      <Route path="/transactions" element={<Transactions demo={demo}/>}/>
      <Route path="/upload" element={demo?<Navigate to="/" replace/>:<Upload/>}/>
    </Routes>
  </>
}

createRoot(document.getElementById('root')!).render(<BrowserRouter>
  <header><Link className="brand" to="/">SpendLens</Link><ThemeToggle/></header>
  <Routes>
    <Route path="/login" element={<Auth/>}/>
    <Route path="/register" element={<Auth register/>}/>
    <Route path="*" element={<PrivatePages/>}/>
  </Routes>
</BrowserRouter>)
