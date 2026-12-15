import { readFileSync } from 'node:fs'
import { createPublicKey, createHash, verify } from 'node:crypto'
import { strict as assert } from 'node:assert'
const b58 = '123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz'
function decode(s) {
  let n = 0n
  for (const c of s) {
    const v = b58.indexOf(c)
    assert.ok(v >= 0)
    n = n*58n + BigInt(v)
  }
  const h = n ? n.toString(16) : ''
  return Buffer.concat([Buffer.alloc(s.match(/^1*/)[0].length), Buffer.from(h.padStart(h.length + h.length%2, '0'), 'hex')])
}
const [address, result] = readFileSync(process.argv[2], 'utf8').trim().split(/\r?\n/)
const publicKey = decode(address), signed = decode(result)
assert.equal(publicKey.length, 32)
const key = createPublicKey({key: Buffer.concat([Buffer.from('302a300506032b6570032100','hex'), publicKey]),format:'der',type:'spki'})
const text = 'Hello from Kotlin Compose Minimal!'
const message = Buffer.from(text)
if (signed.length !== 64) assert.deepEqual(signed.subarray(0,-64), message)
const sig = signed.subarray(-64)
assert.equal(verify(null,message,key,sig),true)
assert.equal(verify(null,Buffer.from(text+'!'),key,sig),false)
console.log(JSON.stringify({utc:new Date().toISOString(),test:'Solana Mobile Kotlin Compose Minimal + official Fake Wallet',address,message:text,returnedBytes:signed.length,signatureBytes:sig.length,signatureDigest:createHash('sha256').update(sig).digest('hex'),ed25519:true,tamperRejected:true,amountTransferred:0}))
