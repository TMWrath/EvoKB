import { Whistle } from 'cactus-needle/browser';
// One independent filter per utterance. Never trim speech or send padding to Whistle.
async function cleanPcm(raw) {
  try {
    const response = await fetch('/voice/cleanup.wasm');
    if (!response.ok) return raw;
    const { instance } = await WebAssembly.instantiate(await response.arrayBuffer());
    const dsp = instance.exports;
    const frame = new Int16Array(dsp.memory.buffer, dsp.frame_address(), 320);
    const output = new Int16Array(raw.length);
    for (let offset = 0; offset < raw.length; offset += frame.length) {
      const part = raw.subarray(offset, offset + frame.length);
      if (part.length < frame.length) frame.fill(0);
      frame.set(part);
      dsp.clean_frame();
      output.set(frame.subarray(0, part.length), offset);
    }
    return output;
  } catch { return raw; }
}

// SPDX-License-Identifier: Apache-2.0
// 20 ms windows, three Goertzel probes per perceptual band. Mean removal
// and unit length make distance independent of microphone gain.
function fingerprint(pcm) {
  const edges = [100,250,400,550,700,850,1050,1250,1450,1700,2000,2350,2750,3200,3850,4800,6400];
  const coeff = Array.from({length:48},(_,i)=>{
    const j = Math.floor(i/3);
    return 2*Math.cos(Math.PI*(edges[j]+(edges[j+1]-edges[j])*(i%3+0.5)/3)/8000);
  });
  const window = Float64Array.from({length:320},(_,i)=>0.5-0.5*Math.cos(2*Math.PI*i/319));
  const work = new Float64Array(320), levels = [];
  for(let t=0;t+320<=pcm.length;t+=320){
    let energy=0;
    for(let i=t;i<t+320;i++) energy+=pcm[i]*pcm[i];
    levels.push(energy/320);
  }
  const gate = Math.max(90**2,Math.max(...levels)*0.004);
  const start = levels.findIndex(x=>x>=gate);
  let end = levels.length-1;
  while(end>=0 && levels[end]<gate) end--;
  if(start<0 || end-start<5 || levels.filter(x=>x>=gate).length<6) return null;
  const frames=[];
  for(let t=start;t<=end;t++){
    if(levels[t]<gate/4){ frames.push(...Array(16).fill(0)); continue; }
    for(let i=0;i<320;i++) work[i]=pcm[t*320+i]*window[i];
    const bands=Array(16).fill(0);
    for(let j=0;j<48;j++){
      let a=0,b=0;
      const c=coeff[j];
      for(let i=0;i<320;i++){ const y=work[i]+c*a-b; b=a; a=y; }
      bands[Math.floor(j/3)]+=Math.max(0,a*a+b*b-c*a*b);
    }
    const floor=Math.max(...bands)*0.0001+1;
    const logs=bands.map(x=>Math.log(x+floor));
    const avg=logs.reduce((a,b)=>a+b)/16;
    const centered=logs.map(x=>x-avg);
    const scale=120/Math.max(0.01,Math.hypot(...centered));
    frames.push(...centered.map(x=>Math.round(x*scale)));
  }
  return frames;
}

async function matchVoice(pcm,refs){
  if(!refs?.length) return null;
  const live=fingerprint(pcm);
  if(!live) return null;
  const response=await fetch('/voice/cleanup.wasm');
  const dsp=(await WebAssembly.instantiate(await response.arrayBuffer())).instance.exports;
  new Int8Array(dsp.memory.buffer,dsp.live_address(),24000).set(live);
  const buffer=new Int8Array(dsp.memory.buffer,dsp.example_address(),4800);
  const scores=new Map();
  for(const [label,frames] of refs.slice(0,24)){
    if(!frames?.length || frames.length>4800 || frames.length%16) continue;
    buffer.set(frames);
    const distance=dsp.voice_distance(live.length/16,frames.length/16);
    scores.set(label,Math.min(scores.get(label)??2,distance));
  }
  return chooseMatch(scores);
}

function chooseMatch(scores){
  const ranked=[...scores].sort((a,b)=>a[1]-b[1]);
  // A phrase and its own constituent words are not competing transcriptions.
  for(const [phrase,score] of ranked){
    if(score>0.14) break;
    if(!phrase.includes(' ')) continue;
    const words=new Set(phrase.split(' '));
    const support=[...words].filter(w=>w.length>=3 && (scores.get(w)??2)<=0.14);
    if(support.length<2) continue;
    const conflict=ranked.some(([label,d])=>label!==phrase && !words.has(label) && d-score<0.045);
    if(!conflict) return phrase;
  }
  const [best,next]=ranked;
  if(!best || best[1]>0.14 || (next && next[1]-best[1]<0.045)) return null;
  return best[0];
}

async function buildProfile(){
  try {
    const decoder=new OfflineAudioContext(1,16000,16000);
    const labels=await (await fetch('/training/index')).json();
    const refs=[];
    for(let i=0;i<labels.length;i++){
      try {
        const response=await fetch('/training/'+i);
        if(!response.ok) continue;
        const audio=await decoder.decodeAudioData(await response.arrayBuffer());
        if(audio.duration>8 || audio.sampleRate!==16000) continue;
        const raw=Int16Array.from(audio.getChannelData(0),x=>Math.max(-32768,Math.min(32767,x*32768)));
        const frames=fingerprint(await cleanPcm(raw));
        if(frames && frames.length<=4800) refs.push([labels[i],frames]);
      } catch { /* Skip unreadable samples without losing the rest. */ }
    }
    EvoTrainer.finish(JSON.stringify(refs));
  } catch { EvoTrainer.finish('[]'); }
}
if(window.EvoTrainer) buildProfile();
async function trainerHints(token) {
  try {
    const response = await fetch('/hints/' + token);
    return response.ok ? await response.json() : [];
  } catch { return []; }
}

window.transcribe = async token => {
  let recognizer;
  try {
    const response = await fetch('/audio/' + token);
    if (!response.ok) throw Error('Recording unavailable');
    const [pcm, profile] = await Promise.all([
      cleanPcm(new Int16Array(await response.arrayBuffer())), trainerHints(token)
    ]);
    const hints = Array.isArray(profile) ? profile : profile.hints;
    const match = await matchVoice(pcm,profile.refs).catch(()=>null);
    const keywords = match ? [...new Set([match,...hints])] : hints;
    const samples = Float32Array.from(pcm, value => value / 32768);
    recognizer = new Whistle({model:'/voice/models/whistle.cact', modelSha256:'b6e02f048568ac5d01a2042556c658061e699acbc0aa2a1439f52f3d461dffeb', wasmUrl:'/voice/whistle/needle.wasm', workerUrl:'/voice/inference.js', cache:false});
    const plain = () => recognizer.transcribe(samples, {language:'en'});
    const result = keywords.length
      ? await recognizer.transcribe(samples, {language:'en', keywords}).catch(plain)
      : await plain();
    EvoSpeech.result(token, result.text || '');
  } catch (error) {
    const msg = String(error);
    const codes = ['UNSUPPORTED_ENVIRONMENT', 'INVALID_ARGUMENT', 'WORKER_ERROR', 'MODEL_ERROR', 'INFERENCE_ERROR', 'NETWORK_ERROR'];
    const code = msg.includes('Recording unavailable') ? 'recording-unavailable' : msg.includes('Failed to fetch') ? 'fetch-failed' : codes.includes(error?.code) ? error.code : 'OTHER';
    EvoSpeech.failure(token, code);
  } finally {
    await recognizer?.close().catch(() => {});
  }
};