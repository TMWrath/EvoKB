// SPDX-License-Identifier: Apache-2.0
// node tools/voice/test-cleanup.mjs [input.pcm reference.pcm ...]
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
const read = name => readFileSync(new URL('../../app/src/main/assets/voice/'+name,import.meta.url));
const wasm = read('cleanup.wasm');
assert.deepEqual(WebAssembly.Module.imports(new WebAssembly.Module(wasm)), []);
const page = read('page.js').toString().split('// evokb-whistle-page.js\n')[1];
assert.equal(page, readFileSync(new URL('evokb-whistle-page.js',import.meta.url),'utf8').split('\n').slice(1).join('\n'));
const filter = fetch => Function('fetch','window',page+'\nreturn cleanPcm;')(fetch, {});
const clean = filter(async path => ({ok:path==='/voice/cleanup.wasm',arrayBuffer:()=>wasm}));
const signal = Int16Array.from({length: 653}, (_,i)=>i%2 ? -32768 : 32767);
const result = await clean(signal);
assert.notDeepEqual(result,signal);
assert.equal(result.length,signal.length);
assert.deepEqual(await clean(signal),result);
assert.deepEqual(await clean(new Int16Array(961)),new Int16Array(961));
assert.deepEqual(await filter(async()=>{throw Error('missing')})(signal),signal);
for (let i=2;i<process.argv.length;i+=2) {
  const raw = new Int16Array(Uint8Array.from(readFileSync(process.argv[i])).buffer);
  const expected = readFileSync(process.argv[i+1]);
  assert.ok(Buffer.from((await clean(raw)).buffer).equals(expected));
  const partial = await clean(raw.slice(0,-1));
  assert.equal(partial.length,raw.length-1);
  // Only the final frame may change gain when its last sample is replaced with silence.
  assert.ok(Buffer.from(partial.buffer).subarray(0,expected.length-640).equals(expected.subarray(0,-640)));
}
console.log('Cleanup: no imports, bundle parity, reset, partial frame, silence, fallback; reference clips:',(process.argv.length-2)/2);
