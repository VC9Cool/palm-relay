// No request data leaves this service. All sellers read the same four-currency board.
export const mint = 'SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3'
const fiat = ['usd', 'hkd', 'jpy', 'eur']
const priceUrl = 'https://api.coingecko.com/api/v3/simple/price?ids=solana,seeker&vs_currencies=' +
  fiat.join(',') + '&include_last_updated_at=true&precision=full'

async function prices(fetcher, key) {
  const headers = { Accept:'application/json', 'User-Agent':'PalmRelay/1.0 (+https://github.com/VC9Cool/palm-relay)' }
  const url = key ? priceUrl.replace('api.coingecko.com','pro-api.coingecko.com') : priceUrl
  if (key) headers['x-cg-pro-api-key'] = key
  const res = await fetcher(url, { headers, redirect:'manual', signal:AbortSignal.timeout(5600) })
  if (!res.ok) throw Error('upstream ' + res.status)
  return res.json()
}

function card(source, now) {
  const seen = source?.last_updated_at
  if (!Number.isSafeInteger(seen) || seen > now+5 || now-seen > 180) return null
  const nanos = {}
  for (const c of fiat) {
    const value = source[c]
    if (!Number.isFinite(value) || value < 0.000000001 || value > 1000000) return null
    nanos[c.toUpperCase()] = Math.round(value * 1e9)
  }
  return {seen,nanos}
}

export async function board(fetcher = fetch, time = Date.now, key = "") {
  const cg = await prices(fetcher, key)
  const asOf = Math.floor(time()/1000)
  const sol = card(cg?.solana,asOf)
  const skr = card(cg?.seeker,asOf)
  if (!sol && !skr) throw Error('No fresh rate')
  return {version:1,asOf,network:'solana:mainnet',source:'Data powered by CoinGecko',
    link:'https://www.coingecko.com/en/api',SOL:sol,SKR:skr,
    mint:skr ? mint : null}
}

// A single row coordinates distinct Worker instances. A cold burst or API failure
// cannot spend more than one sponsored lookup per 40 seconds across the service.
export async function refresh(db, key, now, fetcher = fetch) {
  const attempt = await db.prepare(
    'INSERT INTO rate_cache (id,attempted) VALUES (1,?) ' +
    'ON CONFLICT(id) DO UPDATE SET attempted=excluded.attempted ' +
    'WHERE rate_cache.attempted <= excluded.attempted-40 RETURNING attempted'
  ).bind(now).first()
  if (attempt) {
    const sponsored = now < Date.parse('2027-01-01T00:00:00Z')/1000
    const data = await board(fetcher, () => now * 1000, sponsored ? key : '')
    await db.prepare('UPDATE rate_cache SET payload=? WHERE id=1 AND attempted=?')
      .bind(JSON.stringify(data),now).run()
    return data
  }
  const row = await db.prepare('SELECT payload FROM rate_cache WHERE id=1').first()
  const stored = row?.payload && JSON.parse(row.payload)
  if (!stored || now < stored.asOf || now - stored.asOf >= 55) throw Error('Refresh pending')
  return stored
}

let recent
export async function serve(request, db, key = '') {
  const url = new URL(request.url)
  if (url.pathname !== '/api/board' || url.search || request.method !== 'GET') {
    return new Response('Use GET /api/board without parameters.', {status:400})
  }
  try {
    const now = Math.floor(Date.now()/1000)
    const data = recent && now >= recent.asOf && now-recent.asOf < 15 ? recent : await refresh(db,key,now)
    recent = data
    return Response.json(data,{headers:{'Cache-Control':'public, max-age=4','X-Content-Type-Options':'nosniff'}})
  } catch (err) {
    const reason = /^(upstream [0-9]{3}|No fresh rate|Refresh pending)$/.test(err.message) ? err.message : 'connection'
    console.warn('Board unavailable', reason)
    return Response.json({error:'Prices unavailable. Try again shortly.'},
      {status:503, headers:{'Retry-After':'25','Cache-Control':'no-store'}})
  }
}
