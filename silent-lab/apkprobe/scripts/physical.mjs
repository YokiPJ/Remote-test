#!/usr/bin/env node
import {spawn,spawnSync} from 'node:child_process';
import fs from 'node:fs';import path from 'node:path';import {fileURLToPath} from 'node:url';
import {FrameParser,reconnectBounded} from '../assets/player.js';import {MjpegParser} from './mjpeg.mjs';import {parseBattery,report,batterySafe,shouldFallback,parseInstrumentation,lockedEvidence} from './results.mjs';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const cfg=JSON.parse(fs.readFileSync(path.join(root,'assets/lab-config.json'),'utf8'));
const pkg='com.yoki.silentprobe';
const opts=Object.fromEntries(process.argv.slice(2).map(a=>{let [k,...v]=a.replace(/^--/,'').split('=');return [k,v.join('=')||'1'];}));
const mode=opts.mode||'avc',scenario=opts.scenario||'normal',seconds=Number(opts.seconds||6),reconnects=Number(opts.reconnects||0);
if(!Number.isInteger(reconnects)||reconnects<0||reconnects>3||(reconnects&&(mode==='gl'||seconds<12||opts['inject-failure'])))throw Error('Reconnects: 0..3, streaming sessions >=12s, no failure injection');
if(!['avc','mjpeg','gl'].includes(mode)||!['normal','locked','background','no-audio'].includes(scenario)||!Number.isInteger(seconds)||seconds<1||seconds>90)throw Error('Invalid mode/scenario/duration');
const adb=(...args)=>{let r=spawnSync('adb',args,{encoding:'utf8',timeout:5000});if(r.status!==0)throw Error('ADB command failed: '+args[0]);return r.stdout.trim();};
const battery=()=>parseBattery(adb('shell','dumpsys','battery'));
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
function safe(b){return batterySafe(b,cfg.thermalStopTenths/10);}
function commit(){let r=spawnSync('git',['rev-parse','HEAD'],{encoding:'utf8',cwd:root});return process.env.COMMIT_SHA|| (r.status===0?r.stdout.trim():null);}
let metadata={commit:commit(),device:adb('shell','getprop','ro.product.model'),android:adb('shell','getprop','ro.build.version.release'),soc:adb('shell','getprop','ro.soc.model')||adb('shell','getprop','ro.board.platform'),scenario};
if(adb('get-state')!=='device')throw Error('Authorized ADB device required');
const installed=adb('shell','dumpsys','package',pkg);metadata.apkVersionCode=Number(installed.match(/versionCode=(\d+)/)?.[1])||null;metadata.apkVersionName=installed.match(/versionName=([^\s]+)/)?.[1]??null;
async function consume(url,kind,signal,stats,cutAfter=0){
  const start=performance.now();let response=await fetch(url,{signal,cache:'no-store'});
  if(!response.ok){await response.body?.cancel();throw Object.assign(Error('stream HTTP '+response.status),{retryable:[409,429,500,502,503,504].includes(response.status)});}
  const parser=kind==='avc'?new FrameParser():new MjpegParser();let previous=null,count=0;
  for await(const chunk of response.body){
    for(const p of parser.push(chunk)){
      if(count===0){
        if(kind==='avc'&&!p.key)throw Object.assign(Error('first AVC packet is not keyframe'),{retryable:false});
        stats.connectionFirstPacketMs.push(Math.round(performance.now()-start));stats.connections++;
      }
      count++;stats.received++;stats.bytes+=p.data.length;
      if(kind==='avc'){if(p.key)stats.keyframes++;if(p.timestamp===previous)stats.duplicatePts++;previous=p.timestamp;}
      else{if(p.width!==640||p.height!==360)throw Error('MJPEG frame dimensions');}
      if(cutAfter&&count>=cutAfter)return true;
    }
  }
  if(kind==='avc')parser.finish();
  if(!count||cutAfter)throw Object.assign(Error('stream ended before requested packets'),{retryable:false});
  return false;
}
async function churn(url,kind,signal,stats){
  for(let i=0;i<=reconnects;i++){
    await reconnectBounded(()=>consume(url,kind,signal,stats,i<reconnects?(kind==='avc'?30:10):0),{
      signal,delays:[250,500,1000,2000],onRetry:()=>stats.connectionRetries++
    });
    if(i<reconnects)stats.intentionalDisconnects++;
  }
}
async function run(kind,fps,size,inject=false){
  const before=battery();if(!safe(before))throw Error('Battery guard: stop (temperature, charge, health or telemetry)');
  if(scenario==='locked'&&!/mWakefulness=(Asleep|Dozing)/.test(adb('shell','dumpsys','power')))throw Error('Lock the phone manually first');
  let port,proc,watch,deadline,controller=new AbortController(),stopped=null,raw='',client=null,clientPromise=null,clientError=null,finished=false;
  try{
    if(kind!=='gl')port=adb('forward','tcp:0','localabstract:'+(kind==='avc'?'yoki_silent_avc_v10':'yoki_silent_game_preview_v8'));
    const probe=kind==='avc'?'AvcProbe':kind==='mjpeg'?'WebProbe':'Probe';
    const args=['shell','am','instrument','-w','-e','fps',String(fps),'-e','size',String(size),'-e','seconds',String(seconds),'-e','scenario',scenario,'-e','seed',String(cfg.seed)];
    if(kind!=='gl')args.push('-e','stream','1','-e','autoplay','1');
    if(inject)args.push('-e','inject_failure','1');
    args.push(pkg+'/.'+probe);
    proc=spawn('adb',args,{stdio:['ignore','pipe','pipe']});
    const done=new Promise((resolve,reject)=>{proc.once('error',reject);proc.once('exit',()=>{finished=true;resolve();});});
    proc.stdout.on('data',v=>raw+=v);proc.stderr.on('data',v=>raw+=v);
    function stop(reason){if(stopped)return;stopped=reason;controller.abort();try{adb('shell','am','force-stop',pkg);}catch{}}
    watch=setInterval(()=>{try{if(!safe(battery()))stop('battery_guard');}catch{stop('telemetry_failed');}},2000);
    deadline=setTimeout(()=>stop('timeout'),(seconds+25)*1000);
    if(port&&!inject){
      const base='http://127.0.0.1:'+port;
      let ready=false;for(let i=0;i<30&&!finished&&!stopped;i++){try{let r=await fetch(base+'/',{signal:AbortSignal.timeout(1000)});if(r.ok){await r.text();ready=true;break;}}catch{}await sleep(200);}
      if(ready){client={received:0,bytes:0,keyframes:0,duplicatePts:0,decoded:null,dropped:null,latencies:[],connections:0,connectionRetries:0,intentionalDisconnects:0,connectionFirstPacketMs:[]};clientPromise=churn(base+(kind==='avc'?'/video':'/stream'),kind,controller.signal,client).catch(e=>{clientError=e.message;});}
      else clientError='server_not_ready';
    }
    await done;if(clientPromise){let completed=false;await Promise.race([clientPromise.then(()=>{completed=true;}),sleep(1500)]);if(!completed){clientError='client_drain_timeout';controller.abort();await clientPromise;}}
    const r=report({metadata:{...metadata,mode:kind,requestedFps:fps,requestedSize:size,expectedInjectedFailure:inject,requestedSeconds:seconds},raw,client,batteryStart:before,batteryEnd:battery()});
    if(stopped||clientError)r.ok=false;
    if(!inject&&scenario==='locked'&&!lockedEvidence(r.details))r.ok=false;
    if(!inject&&kind!=='gl'&&(!client||client.received<1||client.intentionalDisconnects!==reconnects||client.connections<reconnects+1))r.ok=false;
    if(client)r.transport={requestedReconnects:reconnects,intentionalDisconnects:client.intentionalDisconnects,connections:client.connections,retries:client.connectionRetries,firstPacketMs:client.connectionFirstPacketMs,receivedBytes:client.bytes};
    if(!inject&&r.details.display_released!==true)r.ok=false;
    r.stopped=stopped;r.clientError=clientError;
    r.expectedFailurePassed=inject&&!stopped&&parseInstrumentation(raw).result.error==='IOException: injected lifecycle failure'&&r.instrumentationCode===0&&r.details.display_released===true&&r.details.codec_released===true&&r.details.input_surface_released===true&&r.details.mux_released===true&&!r.failureKeys.some(k=>k.startsWith('cleanup_'));
    fs.mkdirSync(path.join(root,'results'),{recursive:true});
    const file=path.join(root,'results',new Date().toISOString().replace(/[:.]/g,'-')+'-'+kind+'.json');
    fs.writeFileSync(file,JSON.stringify(r,null,2)+'\n');console.log(JSON.stringify({file,ok:r.ok,expectedFailurePassed:r.expectedFailurePassed,frames:r.frames,temperatureC:r.batteryEnd.temperatureC,stopped}));
    return r;
  }finally{
    clearInterval(watch);clearTimeout(deadline);controller.abort();
    if(proc&&!finished){try{adb('shell','am','force-stop',pkg);}catch{}proc.kill();}
    if(port)try{adb('forward','--remove','tcp:'+port);}catch{}
  }
}
if(mode==='gl'&&scenario==='locked')throw Error('Locked evidence requires AVC or MJPEG');
if(opts.matrix&&mode==='gl')throw Error('Use AVC for the FPS/resolution matrix');
const matrix=opts.matrix?[[30,360],[60,360],[30,540],[60,540],[30,720],[60,720]]:[[Number(opts.fps||30),Number(opts.size||720)]];
let all=true;
for(const [fps,size] of matrix){
  if(![30,60].includes(fps)||![360,540,720].includes(size))throw Error('FPS 30/60 and size 360/540/720 only');
  let r=await run(mode,fps,size,opts['inject-failure']==='1');
  let ok=opts['inject-failure']?r.expectedFailurePassed:r.ok;
  if(mode==='avc'&&shouldFallback(r,{enabled:opts.fallback==='1',inject:opts['inject-failure']==='1'})&&safe(battery())){
    let fallback=await run('mjpeg',30,size);console.log('Explicit fallback '+(fallback.ok?'passed':'failed')+'; AVC failure retained');
    if(opts['inject-failure']==='1')ok=ok&&fallback.ok;
  }else if(opts.fallback==='1'&&opts['inject-failure']==='1'){ok=false;
  }
  all&&=!!ok;if(!ok)break;if(!safe(battery())&&(fps!==matrix.at(-1)[0]||size!==matrix.at(-1)[1])){all=false;break;}
}
process.exitCode=all?0:1;
