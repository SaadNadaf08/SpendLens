import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { BarChart, Bar, XAxis, CartesianGrid, ResponsiveContainer, PieChart, Pie, Cell, Tooltip } from 'recharts'
import { api, currentMonth, money } from './api'
import { Assistant } from './Assistant'
import { Analysis, type Day } from './Analysis'

type Month = {month:string, incomePaise:number, spendPaise:number}
type Category = {category:string, spendPaise:number, percentage:number}
type Merchant = {merchant:string, spendPaise:number}
type Recurring = {merchant:string, typicalAmountPaise:number, lastDate:string, nextDueDate:string}
type Flag = {id:string, merchant:string, type:string, reason:string}
const colors = ['var(--income)','var(--spend)','#6479ca','#b07db8','#8aad72','#ceb153','#ca697d']
const titles: Record<string,string> = {
  LARGE_FOR_CATEGORY:'Unusual amount', POSSIBLE_DUPLICATE:'Possible duplicate', NEW_MERCHANT_LARGE:'Large first payment'
}

export function period(month:string) {
  const [year,m] = month.split('-').map(Number)
  return Array.from({length:6},(_,i) => new Date(Date.UTC(year,m-6+i,1)).toISOString().slice(0,7))
}

export function Dashboard({demo}:{demo:boolean}) {
  const [month,pick] = useState('')
  useEffect(() => {
    api<{date:string}[]>('transactions?size=1')
      .then(rows => pick(rows[0]?.date.slice(0,7) || currentMonth()))
      .catch(e => setError(e.message))
  },[])
  const [months,setMonths] = useState<Month[]>([])
  const [categoryNames,setCategoryNames] = useState<string[]>([])
  const [categories,setCategories] = useState<Category[]>([])
  const [prior,setPrior] = useState<Category[]>([])
  const [days,setDays] = useState<Day[]>([])
  const [totals,setTotals] = useState<Month[]>([])
  const [merchants,setMerchants] = useState<Merchant[]>([])
  const [recurring,setRecurring] = useState<Recurring[]>([])
  const [flags,setFlags] = useState<Flag[]>([])
  const [error,setError] = useState('')
  useEffect(() => {
    if (!month) return
    let active = true
    const range = period(month)
    Promise.all([
      api<Month[]>('insights/monthly?from='+range[0]+'&to='+month),
      api<Category[]>('insights/categories?month='+month),
      api<Merchant[]>('insights/top-merchants?month='+month),
      api<Recurring[]>('insights/recurring'), api<Flag[]>('anomalies'),
      api<Category[]>('insights/categories?month='+range[4]),
      api<Day[]>('insights/daily?month='+month),
      api<{name:string}[]>('categories')
    ]).then(([totals,groups,top,due,alerts,previous,daily,names]) => {
      if (!active) return
      setCategoryNames(names.map(c=>c.name))
      setTotals(totals)
      setPrior(previous)
      setDays(daily)
      setMonths(range.map(m => totals.find(t=>t.month===m) || {month:m, incomePaise:0, spendPaise:0}))
      setCategories(groups)
      setMerchants(top)
      setRecurring(due)
      setFlags(alerts)
      setError('')
    }).catch(e => { if (active) setError(e.message) })
    return () => {active=false}
  },[month])
  const selected = months.at(-1)
  return <main>
    <div className="row dashboard-head">
      <h1>Dashboard</h1>
      <input type="month" aria-label="Month" value={month} onChange={e=>{if(e.target.value) pick(e.target.value)}}/>
      {selected?.month===month && <Assistant categoryNames={categoryNames} key={month} month={month} selected={totals.find(t=>t.month===month)}
        previous={totals.find(t=>t.month===months[4].month)} categories={categories}
        merchants={merchants} recurring={recurring} days={days}/>}
    </div>
    {error && <p role="alert">{error}</p>}
    {selected?.month !== month ? !error && <p>Loading dashboard…</p> : <>
    {!totals.some(t=>t.month===month) &&
      <p>No activity for this month. Choose another month{!demo && <> or <Link to="/upload">upload a statement</Link></>}.</p>}
    <div className="grid">
      <section>
        <h2>Income and spending</h2>
        <div className="counts">
          <p><i style={{background:colors[0]}}/>Income<b>{money(selected?.incomePaise ?? 0)}</b></p>
          <p><i style={{background:colors[1]}}/>Spending<b>{money(selected?.spendPaise ?? 0)}</b></p>
        </div>
        <ResponsiveContainer width="100%" height={196}>
          <BarChart data={months}>
            <CartesianGrid vertical={false} stroke="var(--line)"/>
            <XAxis dataKey="month" stroke="var(--muted)" axisLine={false} tickLine={false} fontSize={12}
              tickFormatter={m=>new Date(m+'-01').toLocaleDateString('en-IN',{month:'short', timeZone:'UTC'})}/>
            <Tooltip cursor={{fill:'var(--soft)'}} formatter={value=>money(Number(value))}/>
            <Bar dataKey="incomePaise" name="Income" fill={colors[0]} radius={[4,4,0,0]}/>
            <Bar dataKey="spendPaise" name="Spending" fill={colors[1]} radius={[4,4,0,0]}/>
          </BarChart>
        </ResponsiveContainer>
      </section>
      <section>
        <h2>Spending by category</h2>
        {!categories.length ? <p>No spending recorded.</p> : <div className="donut">
          <PieChart width={180} height={190}>
            <Pie data={categories} dataKey="spendPaise" stroke="var(--surface)" nameKey="category" innerRadius={56} outerRadius={84} paddingAngle={2}>
              {categories.map((c,i)=><Cell key={c.category} fill={colors[i%colors.length]}/>)}
            </Pie>
            <Tooltip formatter={v=>money(Number(v))}/>
          </PieChart>
          <div>{categories.map((c,i)=><div className="line" key={c.category}>
            <span><i style={{background:colors[i%colors.length]}}/>{c.category}</span><strong>{c.percentage}%</strong>
          </div>)}</div>
        </div>}
        <small>Spending excludes transfers and investments.</small>
      </section>
    </div>
    <Analysis month={month} previous={months[4].month} current={categories} prior={prior} days={days}
      total={totals.find(t=>t.month===month)?.spendPaise}
      previousTotal={totals.find(t=>t.month===months[4].month)?.spendPaise}/>
    <details>
      <summary>Top merchants &amp; recurring payments</summary>
      <div className="grid">
      <section><h2>Top merchants</h2>
        {!merchants.length && <p>No merchants for this month.</p>}
        {merchants.map(m=><div className="line" key={m.merchant}>{m.merchant}<strong>{money(m.spendPaise)}</strong></div>)}
      </section>
      <section><h2>Recurring payments</h2>
        {!recurring.length && <p>No monthly payment patterns found.</p>}
        {recurring.map(r=><div className="line" key={r.merchant}>
          <span>{r.merchant}<small>Last {r.lastDate} · Due {r.nextDueDate}</small></span>
          <strong>{money(r.typicalAmountPaise)}</strong></div>)}
      </section>
    </div>
    </details>
    <details>
      <summary>Transactions to review <span className="badge">{flags.length}</span></summary>
      <section>
      {!flags.length && <p>No open flags.</p>}
      {flags.map(flag=><div className="line" key={flag.id}>
        <span>{flag.merchant} · {titles[flag.type]}<small>{flag.reason.replace(/(\d+)(?:\.\d+)? paise/g,(_,n)=>money(Number(n)))}</small></span>
        {!demo && <button className="quiet" onClick={async ()=>{
          try {
            await api('anomalies/'+flag.id+'/dismiss','POST')
            setFlags(list=>list.filter(f=>f.id!==flag.id))
          } catch (err) { setError((err as Error).message) }
        }}>Dismiss</button>}
      </div>)}
    </section>
    </details>
    </>}
  </main>
}
