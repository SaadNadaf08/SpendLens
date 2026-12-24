import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from './api'

type Summary = {
  acceptedCount: number
  duplicateCount: number
  rejectedCount: number
  rejectedRows: {rowNumber:number, reason:string, rawLine:string}[]
}

export function UploadResult({ result }: { result: Summary }) {
  return <section>
    <h2>Upload complete</h2>
    <div className="counts">
      <p>Accepted <b>{result.acceptedCount}</b></p>
      <p>Duplicates <b>{result.duplicateCount}</b></p>
      <p>Rejected <b>{result.rejectedCount}</b></p>
    </div>
    {result.rejectedCount > 0 && <details>
      <summary>Review rejected rows</summary>
      {result.rejectedRows.map(row => <p key={row.rowNumber}>
        Row {row.rowNumber} · {row.reason}<br/><code>{row.rawLine}</code>
      </p>)}
    </details>}
  </section>
}

export function Upload() {
  const [file,setFile] = useState<File>()
  const [busy,setBusy] = useState(false)
  const [error,setError] = useState('')
  const [result,setResult] = useState<Summary>()
  return <main className="narrow">
    <h1>Upload statement</h1>
    <form onSubmit={async event => {
      event.preventDefault()
      if (!file) return
      const body = new FormData()
      body.set('file',file)
      setBusy(true)
      setError('')
      setResult(undefined)
      try { setResult(await api<Summary>('uploads','POST',body)) }
      catch (err) { setError((err as Error).message) }
      finally { setBusy(false) }
    }}>
      <label>Bank statement CSV
        <input type="file" accept=".csv,text/csv" required onChange={e => setFile(e.target.files?.[0])}/>
      </label>
      <p>Up to 5 MB and 20,000 rows. Remove account numbers from descriptions before uploading.</p>
      <button disabled={busy || !file}>{busy ? 'Analyzing…' : 'Upload statement'}</button>
      {error && <p role="alert">{error}</p>}
    </form>
    {result && <><UploadResult result={result}/><Link to="/">View dashboard →</Link></>}
  </main>
}
