import {useState} from 'react'
import {money} from './api'

export type Day = {date:string, spendPaise:number}
type Spend = {category:string, spendPaise:number}
type Props = {
  month:string
  previous:string
  current:Spend[]
  prior:Spend[]
  days:Day[]
  total?:number
  previousTotal?:number
}

function label(date:string, options:Intl.DateTimeFormatOptions) {
  return new Date(date).toLocaleDateString('en-IN',{...options,timeZone:'UTC'})
}

export function change(category:string, before:number, now:number) {
  const delta = now - before
  let percent = now ? 'New' : '—'
  if (before) {
    const base = BigInt(before)
    const tenths = (BigInt(Math.abs(delta))*1000n + base/2n) / base
    const sign = delta > 0 ? '+' : delta < 0 ? '−' : ''
    percent = sign + tenths/10n + '.' + tenths%10n + '%'
  }
  return {category,before,now,delta,percent}
}

export function compare(current:Spend[], prior:Spend[]) {
  const now = new Map(current.map(c=>[c.category,c.spendPaise]))
  const before = new Map(prior.map(c=>[c.category,c.spendPaise]))
  return [...new Set([...now.keys(),...before.keys()])]
    .map(name=>change(name,before.get(name) ?? 0,now.get(name) ?? 0))
    .sort((a,b)=>Math.abs(b.delta)-Math.abs(a.delta) || a.category.localeCompare(b.category))
}

function observation(row:ReturnType<typeof change>, previous:string) {
  if (!row.delta) return row.category + ' spending was unchanged from ' + previous + '.'
  const direction = row.delta > 0 ? 'rose' : 'fell'
  const by = row.before ? ' (' + row.percent.slice(1) + ')' : ''
  return row.category + ' spending ' + direction + ' by ' + money(Math.abs(row.delta)) + by + ' from ' + previous + '.'
}

export function intensity(value:number, peak:number) {
  if (!value) return 0
  return 1 + [5n,20n,50n].filter(p=>BigInt(value)*100n > BigInt(peak)*p).length
}

function Heatmap({month,days,peak}:{month:string,days:Day[],peak?:Day}) {
  const [focus,setFocus] = useState(peak?.date ?? month+'-01')
  const values = new Map(days.map(d=>[d.date,d.spendPaise]))
  const first = new Date(month+'-01')
  const offset = (first.getUTCDay()+6)%7
  const length = new Date(Date.UTC(first.getUTCFullYear(),first.getUTCMonth()+1,0)).getUTCDate()
  const fullDate = (d:string)=>label(d,{day:'numeric',month:'long',year:'numeric'})
  return <section>
    <h2>Spending heatmap</h2>
    <div className="calendar">
      {['Mon','Tue','Wed','Thu','Fri','Sat','Sun'].map(d=><span key={d}>{d}</span>)}
      {Array.from({length},(_,i)=>{
        const date = month+'-'+String(i+1).padStart(2,'0')
        const amount = values.get(date) ?? 0
        const description = fullDate(date)+' · '+money(amount)
        return <button key={date} style={i===0 ? {gridColumnStart:offset+1} : undefined}
          data-level={intensity(amount,peak?.spendPaise ?? 0)} aria-label={description}
          title={description} aria-pressed={focus===date}
          onFocus={()=>setFocus(date)} onClick={()=>setFocus(date)} onMouseEnter={()=>setFocus(date)}>
          {i+1}
        </button>
      })}
    </div>
    <div className="line"><output>{fullDate(focus)} · <strong>{money(values.get(focus) ?? 0)}</strong></output>
      <span className="scale">Less {[0,1,2,3,4].map(n=><i key={n} data-level={n}/>)} More</span>
    </div>
  </section>
}

export function Analysis({month,previous,current,prior,days,total,previousTotal}:Props) {
  const peak = days.reduce<Day|undefined>((best,d)=>!best || d.spendPaise>best.spendPaise ? d : best,undefined)
  const rows = compare(current,prior)
  const summary = total !== undefined && previousTotal !== undefined
    ? change('Total',previousTotal,total) : undefined
  const prev = label(previous+'-01',{month:'short',year:'numeric'})
  const selected = label(month+'-01',{month:'short',year:'numeric'})
  return <>
    <section className="observations">
      <h2>Smart financial insights</h2>
      {total === undefined ? <p>No transactions recorded for {selected}.</p> :
        <ul>
          {summary && <li>{observation(summary,prev)}</li>}
          {summary && !!rows[0]?.delta && <li>{observation(rows[0],prev)}</li>}
          {peak ? <li>Highest spending day was {label(peak.date,{day:'numeric',month:'long'})} at {money(peak.spendPaise)}.</li>
            : <li>No eligible spending recorded.</li>}
        </ul>}
      <small>Based on uploaded transactions only. Partial months can affect the comparison.</small>
    </section>
    <details>
    <summary>Spending heatmap &amp; monthly comparison</summary>
    <div className="grid analysis">
      <Heatmap key={month} month={month} days={days} peak={peak}/>
      <section>
        <h2>Month-over-month comparison</h2>
        {!summary ? <p>No transactions recorded for {total===undefined ? selected : prev}. Both months need data for a comparison.</p> :
          <div className="comparison"><table>
            <thead><tr><th>Spending</th><th>{prev}</th><th>{selected}</th><th>Change</th></tr></thead>
            <tbody>{[summary,...rows].map(row=><tr key={row.category}>
              <td>{row.category}</td><td>{money(row.before)}</td><td>{money(row.now)}</td>
              <td className={row.delta>0?'rise':row.delta<0?'credit':''}>
                {row.delta>0?'+':''}{money(row.delta)}<small>{row.percent}</small>
              </td>
            </tr>)}</tbody>
          </table></div>}
      </section>
    </div>
    </details>
  </>
}
