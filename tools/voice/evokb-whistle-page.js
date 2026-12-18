import { Whistle } from 'cactus-needle/browser';
window.transcribe = async token => {
  let recognizer;
  try {
    const response = await fetch('/audio/' + token);
    if (!response.ok) throw Error('Recording unavailable');
    const bytes = new DataView(await response.arrayBuffer());
    const samples = new Float32Array(bytes.byteLength / 2);
    for (let i = 0; i < samples.length; i++) samples[i] = bytes.getInt16(i * 2, true) / 32768;
    recognizer = new Whistle({model:'/voice/models/whistle.cact', modelSha256:'b6e02f048568ac5d01a2042556c658061e699acbc0aa2a1439f52f3d461dffeb', wasmUrl:'/voice/whistle/needle.wasm', workerUrl:'/voice/inference.js', cache:false});
    const result = await recognizer.transcribe(samples, {language:'en'});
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
