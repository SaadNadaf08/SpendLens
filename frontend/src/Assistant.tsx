import {useEffect,useRef,useState} from 'react'
import {api,money} from './api'
import {change, type Day} from './Analysis'

type Totals = {incomePaise:number,spendPaise:number}
type Context = {
  month:string
  selected?:Totals
  previous?:Totals
  categoryNames?:string[]
  categories:{category:string,spendPaise:number}[]
  merchants:{merchant:string,spendPaise:number}[]
  recurring:{merchant:string,typicalAmountPaise:number}[]
  days:Day[]
}
type Reply = {topic:string,source:'OLLAMA'|'RULE'}
type Turn = {question:string,answer:string,source:string}
const examples = ['How much did I spend?', 'Top category?', 'Compare last month', 'Recurring payments?']
const help = 'Ask about recorded spending, income, categories, top merchants, the peak day, monthly changes or recurring payments.'

export function answer(data:Context, text:string, topic:string) {
  const {selected,previous,days,merchants,categories,recurring,month} = data
  const question = text.toLowerCase()
  if (/\b(should|advice|recommend|forecast|predict|buy|sell|loan|invest)\b/.test(question)) return help
  if (topic==='RECURRING' && !question.includes('subscriptions')) {
    return recurring.length ? 'Monthly patterns across all months: '+recurring.map(r=>r.merchant+' '+money(r.typicalAmountPaise)).join(', ')+'.'
      : 'No recurring payments detected across your statements.'
  }
  if (!selected) return 'No transactions recorded for '+month+'.'
  const categoryName = (data.categoryNames ?? categories.map(c=>c.category)).find(name=>name.toLowerCase().split(' & ').some(part=>
    !['income','salary'].includes(part) && question.split(/\W+/).includes(part)))
  const named = categories.find(c=>c.category===categoryName)
  const merchant = merchants.find(m=>m.merchant && (' '+question.toUpperCase().replace(/[^A-Z0-9]+/g,' ')+' ').includes(' '+m.merchant+' '))
  if (topic==='COMPARISON') {
    if (!previous) return 'There are no records for the previous calendar month.'
    const row = change('Total',previous.spendPaise,selected.spendPaise)
    if (!row.delta) return 'Spending was unchanged at '+money(row.now)+'.'
    return 'Spending went from '+money(row.before)+' to '+money(row.now)+', '
      +(row.delta>0?'up ':'down ')+money(Math.abs(row.delta))+' ('+row.percent+').'
  }
  if (categoryName && !named) return 'No eligible spending recorded for '+categoryName+'.'
  if (named) return named.category+' spending was '+money(named.spendPaise)+'.'
  if (merchant) return 'You spent '+money(merchant.spendPaise)+' at '+merchant.merchant+'.'
  if (/\b(spend|spent|paid) (on|at|for) /.test(question)) return 'I could not match that to a spending category or top merchant for this month.'
  if (topic==='INCOME') return 'Credits totalled '+money(selected.incomePaise)+'.'
  if (topic==='SPENDING') return 'You spent '+money(selected.spendPaise)+', excluding transfers and investments.'
  if (!selected.spendPaise) return 'No eligible spending recorded this month.'
  if (topic==='CATEGORY' && categories.length) {
    const top = categories[0]
    return top.category+' led spending at '+money(top.spendPaise)+'.'
  }
  if (topic==='MERCHANT' && merchants.length) {
    const top = merchants[0]
    return 'Your top merchant was '+(top.merchant || 'unnamed')+' at '+money(top.spendPaise)+'.'
  }
  if (topic==='PEAK_DAY' && days.length) {
    const peak = days.reduce((a,b)=>a.spendPaise>=b.spendPaise?a:b)
    return 'Your highest spending day was '+peak.date+' at '+money(peak.spendPaise)+'.'
  }
  return help
}

export function Assistant(data:Context) {
  const panel = useRef<HTMLDialogElement>(null)
  const history = useRef<HTMLDivElement>(null)
  const [text,setText] = useState('')
  const [turns,setTurns] = useState<Turn[]>([])
  const [busy,setBusy] = useState(false)
  const [error,setError] = useState('')
  useEffect(()=>{
    if (history.current) history.current.scrollTop = history.current.scrollHeight
  },[turns,busy])
  async function ask(value:string) {
    const question = value.trim()
    if (busy || !question) return
    setBusy(true)
    setError('')
    try {
      const reply = await api<Reply>('assistant','POST',{question})
      const turn = {question,answer:answer(data,question,reply.topic),
        source:reply.source==='OLLAMA'?'Local Ollama':'Local rules'}
      setTurns(list=>[...list.slice(-4),turn])
      setText('')
    } catch {
      setError('Could not reach SpendLens. Please try again.')
    } finally { setBusy(false) }
  }
  return <>
    <button className="ask" aria-haspopup="dialog" onClick={()=>panel.current?.showModal()}>
      <svg width="19" height="19" viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round">
        <path d="M5 3h14a3 3 0 0 1 3 3v9a3 3 0 0 1-3 3H9l-6 4V6a3 3 0 0 1 2-3Z"/><path d="M7 9h11M7 13h7"/>
      </svg>Ask SpendLens
    </button>
    <dialog ref={panel} className="assistant" aria-labelledby="assistant-title"
      onClick={e=>{if(e.target===panel.current) panel.current?.close()}}>
    <div className="panel">
    <div className="row">
      <h2 id="assistant-title">Ask SpendLens</h2>
      <button className="quiet" aria-label="Close assistant" onClick={()=>panel.current?.close()}>✕</button>
    </div>
    <p>Ask about {new Date(data.month+'-01').toLocaleDateString('en-IN',{month:'long',year:'numeric',timeZone:'UTC'})}. Figures come from your dashboard.</p>
    <div className="history" ref={history}>
    <div className="suggestions">{examples.map(q=>
      <button key={q} className="quiet" disabled={busy} onClick={()=>ask(q)}>{q}</button>)}</div>
    <div aria-live="polite">
      {turns.map((turn,i)=><div className="reply" key={i}>
        <strong>{turn.question}</strong><div>{turn.answer}</div><small>{turn.source}</small>
      </div>)}
      {busy && <p>Checking your question…</p>}
      {error && <p role="alert">{error}</p>}
    </div>
    </div>
    <form onSubmit={e=>{e.preventDefault();ask(text)}}>
      <input aria-label="Financial question" placeholder="Which day cost the most?" maxLength={240}
        value={text} disabled={busy} onChange={e=>setText(e.target.value)}/>
      <button disabled={busy || !text.trim()}>Ask</button>
    </form>
    <small>Keep account numbers and personal details out of questions. Changing months clears this chat.</small>
    </div>
    </dialog>
  </>
}
