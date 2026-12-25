import {it,expect} from 'vitest'
import {answer,Assistant} from './Assistant'
import {renderToStaticMarkup} from 'react-dom/server'

const data = {
  month:'2025-06',
  selected:{spendPaise:12345678,incomePaise:99999},
  previous:{spendPaise:12345677,incomePaise:99},
  categories:[{category:'Rent',spendPaise:12345000},{category:'Food & Dining',spendPaise:678}],
  merchants:[{merchant:'SWIGGY',spendPaise:678}],
  days:[{date:'2025-06-01',spendPaise:12345000}],
  recurring:[{merchant:'NETFLIX',typicalAmountPaise:49900}]
}

it('answers from integer dashboard amounts',()=>{
  expect(answer(data,'total','SPENDING')).toContain('₹1,23,456.78')
  expect(answer(data,'income','INCOME')).toContain('₹999.99')
  expect(answer(data,'food','SPENDING')).toContain('₹6.78')
  expect(answer(data,'top category','CATEGORY')).toContain('Rent')
  expect(answer(data,'merchant','MERCHANT')).toContain('SWIGGY')
  expect(answer(data,'peak','PEAK_DAY')).toContain('2025-06-01')
  expect(answer(data,'recurring','RECURRING')).toContain('NETFLIX ₹499.00')
  expect(answer(data,'change','COMPARISON')).toContain('up ₹0.01')
})
it('handles missing months and avoids advice',()=>{
  expect(answer({...data,selected:undefined},'total','SPENDING')).toContain('No transactions')
  expect(answer({...data,previous:undefined},'compare','COMPARISON')).toContain('no records')
  expect(answer(data,'Should I invest?','SPENDING')).toContain('Ask about')
  expect(answer({...data,categoryNames:['Health']},'spent on health','SPENDING')).toContain('No eligible spending')
  expect(answer(data,'spent at random','SPENDING')).toContain('could not match')
  expect(answer(data,'unknown','UNKNOWN')).toContain('Ask about')
})
it('starts with a closed, labelled assistant dialog and a keyboard-accessible launcher',()=>{
  const html=renderToStaticMarkup(<Assistant {...data}/>)
  expect(html).toContain('aria-haspopup="dialog"')
  expect(html).toContain('<dialog class="assistant" aria-labelledby="assistant-title"')
  expect(html).not.toMatch(/<dialog[^>]* open/)
  expect(html).toContain('aria-label="Close assistant"')
})
it('offers short prompts and a bounded input',()=>{
  const html=renderToStaticMarkup(<Assistant {...data}/>)
  expect(html).toContain('Ask SpendLens')
  expect(html).toContain('Compare last month')
  expect(html).toContain('maxLength="240"')
})
