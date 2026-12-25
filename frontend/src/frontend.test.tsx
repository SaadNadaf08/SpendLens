import { describe, expect, it, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { act } from '@testing-library/react'
import { money, changeCategory } from './api'
import { UploadResult } from './Upload'
import { ThemeToggle } from './ThemeToggle'

it.each([['dark','Light mode'],['light','Dark mode']])('offers the opposite theme from %s', (theme,label)=>{
  vi.stubGlobal('document',{documentElement:{dataset:{theme}}})
  try {
    expect(renderToStaticMarkup(<ThemeToggle/>)).toContain('aria-label="'+label+'"')
  } finally { vi.unstubAllGlobals() }
})

describe('statement presentation', () => {
  it('formats integer paise with Indian grouping', () => {
    expect(money(123456789)).toBe('₹12,34,567.89')
    expect(money(5)).toBe('₹0.05')
    expect(money(-101)).toBe('-₹1.01')
    expect(money(0)).toBe('₹0.00')
  })
  it('shows all counts and expandable rejection details', () => {
    const html = renderToStaticMarkup(<UploadResult result={{acceptedCount:21,duplicateCount:4,rejectedCount:1,
      rejectedRows:[{rowNumber:16,reason:'Invalid date',rawLine:'bad'}]}}/>)
    expect(html).toContain('Accepted <b>21')
    expect(html).toContain('Duplicates <b>4')
    expect(html).toContain('Rejected <b>1')
    expect(html).toContain('<details>')
    expect(html).toContain('Row 16 · Invalid date')
  })
  it('sends an authenticated category correction', async () => {
    vi.stubGlobal('sessionStorage',{getItem:()=> 'example'})
    const request = vi.fn().mockResolvedValue({status:204})
    vi.stubGlobal('fetch',request)
    await act(async () => { await changeCategory('row',3) })
    expect(request).toHaveBeenCalledWith(expect.stringContaining('/api/transactions/row/category'),
      expect.objectContaining({method:'PATCH',body:'{"categoryId":3}'}))
    expect(request.mock.calls[0][1].headers.get('Authorization')).toBe('Bearer example')
    vi.unstubAllGlobals()
  })
})
