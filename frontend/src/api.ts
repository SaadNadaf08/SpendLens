export const money = (paise: number) => {
  if (!Number.isSafeInteger(paise)) throw new Error('Invalid paise')
  const value = BigInt(paise)
  const absolute = value < 0n ? -value : value
  return (value < 0n ? '-' : '') + '₹' + (absolute / 100n).toLocaleString('en-IN')
    + '.' + String(absolute % 100n).padStart(2, '0')
}

export async function api<T>(path: string, method = 'GET', data?: unknown): Promise<T> {
  const headers = new Headers()
  const token = sessionStorage.getItem('token')
  if (token) headers.set('Authorization', 'Bearer ' + token)
  if (data && !(data instanceof FormData)) headers.set('Content-Type', 'application/json')
  const response = await fetch((import.meta.env.VITE_API_URL || 'http://localhost:18081') + '/api/' + path,
    { method, headers, body: data instanceof FormData ? data : JSON.stringify(data) })
  if (response.status === 401 && token) {
    sessionStorage.removeItem('token')
    location.assign('/login')
  }
  if (response.status === 204) return undefined as T
  const result = await response.json()
  if (!response.ok) throw new Error(result.message || 'Request failed')
  return result
}

export function changeCategory(id: string, categoryId: number) {
  return api('transactions/' + id + '/category', 'PATCH', { categoryId })
}

export function currentMonth() {
  const today = new Date()
  return today.getFullYear() + '-' + String(today.getMonth()+1).padStart(2,'0')
}
