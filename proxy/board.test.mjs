import { test } from 'node:test'
import assert from 'node:assert/strict'
import { DatabaseSync } from 'node:sqlite'
import { readFileSync } from 'node:fs'
import { board, mint, serve, refresh } from './board.mjs'

const now = 1800000000
const price = {usd:0.00763425,hkd:0.061,jpy:1.3,eur:0.007,last_updated_at:now-65}
const clock = ()=>now*1000
function sample({solana=price,seeker=price,cgOk=true}={}) {
  return async (url, init) => {
    if (url.startsWith('https://api.coingecko.com/api/v3/simple/price?')) {
      assert.equal(init.redirect,'manual')
      assert.equal(new URL(url).searchParams.get('ids'),'solana,seeker')
      return Response.json({solana,seeker},{status:cgOk?200:429})
    }
    assert.fail('Unexpected endpoint')
  }
}
test('normalize integer prices for the pinned token mint',async()=>{
  const v=await board(sample(),clock)
  assert.deepEqual(v.SKR.nanos,{USD:7634250,HKD:61000000,JPY:1300000000,EUR:7000000})
  assert.equal(v.mint,mint)
  assert.equal(v.source,'Data powered by CoinGecko')
})
for(const [label,detail] of Object.entries({nanRate:{seeker:{...price,usd:null}},negative:{seeker:{...price,hkd:-1}},
  stale:{seeker:{...price,last_updated_at:now-181}},futureQuote:{seeker:{...price,last_updated_at:now+6}},missingSKR:{seeker:null}})){
  test(label+' disables SKR only',async()=>{
    const result=await board(sample(detail),clock)
    assert.equal(result.SKR,null)
    assert.ok(result.SOL)
    assert.equal(result.mint,null)
  })
}
test('no price substitution on upstream failure',async()=>{
  await assert.rejects(board(sample({cgOk:false}),clock),/upstream/)
})
test('reject expired, malformed and impossible prices',async()=>{
  for(const change of [{last_updated_at:now-181},{usd:0},{jpy:'12'},{hkd:1e7},{eur:1e-11}]){
    const bad={...price,...change}
    await assert.rejects(board(sample({solana:bad,seeker:bad}),clock),/fresh/)
  }
})
test('deny extra inputs and methods before fetch',async()=>{
  for (const req of [new Request('https://app.test/api/board?url=x'),new Request('https://app.test/api/board',{method:'POST'}),new Request('https://app.test/api/token')]){
    assert.equal((await serve(req)).status,400)
  }
})

function database(){
  const db = new DatabaseSync(':memory:')
  db.exec(readFileSync(new URL('./cache.sql', import.meta.url),'utf8'))
  return {prepare(sql){
    const stmt = db.prepare(sql)
    const run = args => ({first:()=>stmt.get(...args),run:()=>stmt.run(...args)})
    return {bind:(...args)=>run(args),first:()=>stmt.get()}
  }}
}

test('one request per 40s across callers and no key after the sponsored window', async()=>{
  const db = database(), urls = []
  let t = 1797320000
  const api = async(url,init)=>{
    const pro = t < 1798761600
    assert.equal(new URL(url).hostname,pro ? 'pro-api.coingecko.com' : 'api.coingecko.com')
    assert.equal(init.headers['x-cg-pro-api-key'],pro ? 'unit-only' : undefined)
    assert.equal(init.redirect,'manual')
    assert.ok(!url.includes('unit-only'))
    urls.push(url)
    return Response.json({solana:{...price,last_updated_at:t}})
  }
  const first = await refresh(db,'unit-only',t,api)
  assert.ok(!JSON.stringify(first).includes('unit-only'))
  for (let i=0;i<40;i++) assert.deepEqual(first,await refresh(db,'unit-only',t+i,api))
  assert.equal(urls.length,1)
  t+=40
  await refresh(db,'unit-only',t,api)
  assert.equal(urls.length,2)
  t=1798761600
  await refresh(db,'unit-only',t,api)
  assert.equal(urls.length,3)
})

test('concurrent calls and a failing upstream cannot consume repeated credits', async()=>{
  const db = database()
  let calls=0
  const results = await Promise.allSettled(Array.from({length:25}, ()=>
    refresh(db,'unit-only',1797320000,async()=>{ calls++; return new Response('',{status:429}) })))
  assert.equal(calls,1)
  assert.ok(results.every(t=>t.status==='rejected'))
})
