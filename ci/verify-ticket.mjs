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
// A decoder independent of the Android app can supply the QR text as UTF-8.
const wire = readFileSync(process.argv[2], 'utf8').replace(/\r?\n$/, '').replaceAll('\r\n', '\n')
const lines = wire.split('\n')
assert.equal(lines.length, 12)
assert.equal(lines[0], 'Palm Relay 1 | Solana mainnet | No transfer')
assert.equal(lines[10], 'Data powered by CoinGecko')
const signature = decode(lines.pop().match(/^Proof (\w+)$/)[1])
const publicKey = decode(lines[8].match(/^Seller (\w+)$/)[1])
assert.equal(signature.length, 64)
assert.equal(publicKey.length, 32)
const key = createPublicKey({key: Buffer.concat([Buffer.from('302a300506032b6570032100','hex'), publicKey]),format:'der',type:'spki'})
const message = lines.join('\n')
assert.equal(verify(null, Buffer.from(message), key, signature), true)
const altered = lines.with(2,lines[2]+'1').join('\n')
assert.equal(verify(null, Buffer.from(altered), key, signature), false)
console.log(JSON.stringify({ed25519:true, alteredPriceRejected:true, signatureBytes:signature.length,
  messageSHA256:createHash('sha256').update(message).digest('hex'), expires:lines[7].slice(5),
  scope:'Signature check only. Does not establish current validity, identity or settlement.'}))
