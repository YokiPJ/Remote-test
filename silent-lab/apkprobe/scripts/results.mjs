import {summarize} from '../assets/player.js';
export function parseInstrumentation(raw){
  const result={};let code=null;
  for(const line of raw.split(/\r?\n/)){
    const m=line.match(/^INSTRUMENTATION_RESULT: ([a-zA-Z0-9_]+)=(.*)$/);
    if(m){let v=m[2];if(/^-?\d+(\.\d+)?$/.test(v))v=Number(v);else if(v==='true'||v==='false')v=v==='true';else if(/^[{"[]/.test(v)){try{v=JSON.parse(v);if(typeof v==='string'&&v.startsWith('{'))v=JSON.parse(v);}catch{}}result[m[1]]=v;}
    const c=line.match(/^INSTRUMENTATION_CODE: (-?\d+)$/);if(c)code=Number(c[1]);
  }
  return {code,result,ok:code===-1&&!Object.keys(result).some(k=>k==='error'||k.endsWith('_error')||k.startsWith('cleanup_'))};
}
export function parseBattery(raw){const read=k=>{let v=raw.match(new RegExp('^\\s*'+k+':\\s*(\\d+)','m'));return v?Number(v[1]):null;};let temp=read('temperature'),status=read('status');return {temperatureC:temp===null?null:temp/10,level:read('level'),health:read('health'),charging:status===null?null:status===2||status===5,status};}
export function report({metadata={},raw='',client=null,batteryStart=null,batteryEnd=null,automatic=true}={}){
  const {result:r,code,ok}=parseInstrumentation(raw),fps=r.sample_ms>0&&Number.isFinite(r.sample_frames)?1000*r.sample_frames/r.sample_ms:null;
  return {schemaVersion:1,date:new Date().toISOString(),...metadata,automatic,instrumentationCode:code,ok,batteryStart,batteryEnd,
    encoder:r.encoder??null,resolution:r.resolution??null,targetFps:r.target_fps??null,encodedFpsMean:r.encoded_frames==null?null:fps,captureFpsMean:r.total_frames==null?null:fps,glFpsMean:r.benchmark_ms>0?1000*r.benchmark_frames/r.benchmark_ms:null,
    frames:{encoded:r.encoded_frames??null,sent:r.live_packets??r.stream_sent??null,received:client?.received??null,decoded:client?.decoded??null,serverDropped:r.live_drops??null,clientDropped:client?.dropped??null,duplicatePts:r.duplicate_pts??null,clientDuplicatePts:client?.duplicatePts??null,keyframes:r.keyframes??null,bytes:r.encoded_bytes??null},
    latencyCanvasMs:client?summarize(client.latencies||[]):null,latencyScope:'game marker to browser canvas; not monitor or input round trip',
    details:Object.fromEntries(Object.entries(r).filter(([k])=>!['display_id','error','drain_error','verify_error','console_error','capture_error'].includes(k)&&!k.startsWith('cleanup_'))),
    failureKeys:Object.keys(r).filter(k=>k==='error'||k.endsWith('_error')||k.startsWith('cleanup_'))};
}
