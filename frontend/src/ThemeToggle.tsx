import {useState} from 'react'

export function ThemeToggle() {
  const [dark,setDark] = useState(document.documentElement.dataset.theme === 'dark')
  const label = dark ? 'Light mode' : 'Dark mode'
  function toggle() {
    const next = dark ? 'light' : 'dark'
    document.documentElement.dataset.theme = next
    setDark(!dark)
    try { localStorage.setItem('spendlens-theme',next) } catch { /* Storage may be disabled. */ }
  }
  return <button className="theme" onClick={toggle} title={label} aria-label={label}>
    <svg aria-hidden="true" viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round">
      {dark ? <><circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1.5 1.5m11 11L19 19M5 19l1.5-1.5m11-11L19 5"/></>
        : <path d="M21 14A9.4 9.4 0 0 1 10 3a9.2 9.2 0 1 0 11 11Z"/>}
    </svg>
    <span>{label}</span>
  </button>
}
