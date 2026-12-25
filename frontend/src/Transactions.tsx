import { useState, useEffect } from 'react'
import { api, money, changeCategory } from './api'

type Transaction = {id:string, date:string, description:string, categoryId:number, amountPaise:number, direction:string}
type Category = {id:number, name:string}

export function Transactions({demo}:{demo:boolean}) {
  const [categories,setCategories] = useState<Category[]>([])
  const [rows,setRows] = useState<Transaction[]>([])
  const [month,setMonth] = useState('')
  const [category,setCategory] = useState('')
  const [q,setQ] = useState('')
  const [page,setPage] = useState(0)
  const [version,refresh] = useState(0)
  const [error,setError] = useState('')
  useEffect(() => {
    api<Category[]>('categories').then(setCategories).catch(e => setError(e.message))
  },[])
  useEffect(() => {
    let active = true
    const params = new URLSearchParams({q,page:String(page)})
    if (month) params.set('month',month)
    if (category) params.set('categoryId',category)
    api<Transaction[]>('transactions?' + params).then(data => {
      if (active) setRows(data)
    }).catch(e => { if (active) setError(e.message) })
    return () => {active = false}
  },[month,category,q,page,version])
  const options = categories.map(c => <option key={c.id} value={c.id}>{c.name}</option>)
  return <main>
    <h1>Transactions</h1>
    <div className="filters" onChange={() => setPage(0)}>
      <input aria-label="Month" type="month" value={month} onChange={e => setMonth(e.target.value)}/>
      <select aria-label="Category" value={category} onChange={e => setCategory(e.target.value)}>
        <option value="">All categories</option>{options}
      </select>
      <input type="search" aria-label="Search" placeholder="Search descriptions" value={q} onChange={e => setQ(e.target.value)}/>
    </div>
    {!demo && <p>Changing a category updates all past and future transactions for that merchant.</p>}
    {error && <p role="alert">{error}</p>}
    <section className="table"><table>
      <thead><tr><th>Date</th><th>Description</th><th>Category</th><th>Amount</th></tr></thead>
      <tbody>{rows.map(row => <tr key={row.id}>
        <td>{row.date}</td><td>{row.description}</td>
        <td><select disabled={demo} aria-label={'Category for ' + row.description} value={row.categoryId}
          onChange={async e => {
            try {
              await changeCategory(row.id,Number(e.target.value))
              setError('')
              refresh(v => v+1)
            } catch (err) { setError((err as Error).message) }
          }}>{options}</select></td>
        <td className={row.direction === 'CREDIT' ? 'credit' : ''}>
          {row.direction === 'DEBIT' ? '−' : '+'}{money(row.amountPaise)}
        </td>
      </tr>)}</tbody>
    </table>{!rows.length && <p>No matching transactions.</p>}</section>
    <div className="row">
      <button disabled={!page} onClick={() => setPage(page-1)}>Previous</button>
      Page {page+1}
      <button disabled={rows.length<25} onClick={() => setPage(page+1)}>Next</button>
    </div>
  </main>
}
