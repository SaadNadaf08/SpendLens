import { it, expect } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { Analysis, compare, change, intensity } from './Analysis'
import { period } from './Dashboard'

const props = {
  month:'2024-02', previous:'2024-01', total:200, previousTotal:100,
  current:[{category:'Travel',spendPaise:200}],
  prior:[{category:'Rent',spendPaise:100}],
  days:[{date:'2024-02-01',spendPaise:100},{date:'2024-02-29',spendPaise:100}]
}

it('compares January to December across the year boundary',()=>{
  expect(period('2025-01').slice(-2)).toEqual(['2024-12','2025-01'])
})
it('rounds fractional percent changes half up and handles zero baselines',()=>{
  expect(change('X',16,17).percent).toBe('+6.3%')
  expect(change('X',16,15).percent).toBe('−6.3%')
  expect(change('X',0,1).percent).toBe('New')
  expect(change('X',0,0).percent).toBe('—')
  expect(change('X',10,10).percent).toBe('0.0%')
})
it('ranks changes across both months including categories that disappeared',()=>{
  const rows = compare(props.current,props.prior)
  expect(rows.map(r=>r.delta)).toEqual([200,-100])
  expect(rows[1].percent).toBe('−100.0%')
  expect(compare([{category:'Zoo',spendPaise:100}],props.prior)[0].category).toBe('Rent')
})
it('summarizes the biggest category change and earliest peak on ties',()=>{
  const html = renderToStaticMarkup(<Analysis {...props}/>)
  expect(html).toContain('<details><summary>Spending heatmap')
  expect(html.indexOf('Smart financial insights')).toBeLessThan(html.indexOf('<details>'))
  expect(html).toContain('Total spending rose by ₹1.00 (100.0%)')
  expect(html).toContain('Travel spending rose by ₹2.00')
  expect(html).toContain('Highest spending day was 1 February at ₹1.00')
})
it('aligns a leap month to Monday and includes accessible zero dates',()=>{
  const html = renderToStaticMarkup(<Analysis {...props}/>)
  expect(html.match(/<button/g)).toHaveLength(29)
  expect(html).toContain('grid-column-start:4')
  expect(html).toContain('aria-label="2 February 2024 · ₹0.00"')
  expect(html).toContain('29 February 2024 · ₹1.00')
  expect([0,5,6,20,21,50,51,100].map(v=>intensity(v,100))).toEqual([0,1,2,2,3,3,4,4])
})
it('distinguishes missing data from a recorded month with zero spending',()=>{
  const empty = {...props,days:[],current:[]}
  for (const missing of [{total:undefined},{previousTotal:undefined}]) {
    const html = renderToStaticMarkup(<Analysis {...empty} {...missing}/>)
    expect(html).toContain('Both months need data')
    expect(html).not.toContain('spending fell')
  }
  const zero = renderToStaticMarkup(<Analysis {...empty} total={0}/>)
  expect(zero).toContain('Total spending fell by ₹1.00 (100.0%)')
  expect(zero).toContain('No eligible spending')
})
