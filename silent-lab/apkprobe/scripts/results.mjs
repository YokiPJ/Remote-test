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
export function parseBattery(raw){
  const fields=Object.fromEntries(raw.split(/\r?\n/).map(line=>line.trim().split(/:\s*/,2)).filter(pair=>pair.length===2));
  const read=k=>/^-?\d+$/.test(fields[k]??'')?Number(fields[k]):null;
  const bool=k=>fields[k]==='true'?true:fields[k]==='false'?false:null;
  const temp=read('temperature'),status=read('status'),sources=['AC powered','USB powered','Wireless powered'].map(bool);
  const charging=sources.includes(true)||status===2||status===5?true:sources.every(v=>v===false)&&status===3?false:null;
  return {temperatureC:temp===null?null:temp/10,level:read('level'),health:read('health'),charging,status,present:bool('present')};
}
export function batterySafe(b,limit=39.5){
  return !!b&&Number.isFinite(b.temperatureC)&&b.temperatureC>=0&&b.temperatureC<limit&&b.health===2&&Number.isInteger(b.level)&&b.level>=25&&b.level<=100&&b.charging===false&&b.status===3&&b.present===true;
}
export function shouldFallback(r,{enabled=false,inject=false}={}){
  return enabled===true&&!r.ok&&!r.stopped&&r.details?.cleanup==='released'&&r.details?.fallback_available===true&&Array.isArray(r.failureKeys)&&!r.failureKeys.some(k=>k.startsWith('cleanup_'))&&(!inject||r.expectedFailurePassed===true);
}
export function report({metadata={},raw='',client=null,batteryStart=null,batteryEnd=null,automatic=true}={}){
  const {result:r,code,ok}=parseInstrumentation(raw),fps=r.sample_ms>0&&Number.isFinite(r.sample_frames)?1000*r.sample_frames/r.sample_ms:null;
  return {schemaVersion:1,date:new Date().toISOString(),...metadata,automatic,instrumentationCode:code,ok,batteryStart,batteryEnd,
    encoder:r.encoder??null,resolution:r.resolution??null,targetFps:r.target_fps??null,encodedFpsMean:r.encoded_frames==null?null:fps,captureFpsMean:r.total_frames==null?null:fps,glFpsMean:r.benchmark_ms>0?1000*r.benchmark_frames/r.benchmark_ms:null,
    frames:{encoded:r.encoded_frames??null,sent:r.live_packets??r.stream_sent??null,received:client?.received??null,decoded:client?.decoded??null,serverDropped:r.live_drops??null,clientDropped:client?.dropped??null,duplicatePts:r.duplicate_pts??null,clientDuplicatePts:client?.duplicatePts??null,keyframes:r.keyframes??null,bytes:r.encoded_bytes??null},
    latencyCanvasMs:client?summarize(client.latencies||[]):null,latencyScope:'game marker to browser canvas; not monitor or input round trip',
    details:Object.fromEntries(Object.entries(r).filter(([k])=>!['display_id','error','drain_error','verify_error','console_error','capture_error'].includes(k)&&!k.startsWith('cleanup_'))),
    failureKeys:Object.keys(r).filter(k=>k==='error'||k.endsWith('_error')||k.startsWith('cleanup_'))};
}

export function lockedEvidence(details){
  const {power_samples:n,locked_samples:l,noninteractive_samples:i}=details??{};
  return Number.isInteger(n)&&n>=2&&l===n&&i===n;
}
