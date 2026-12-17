import test from 'node:test';
import assert from 'node:assert/strict';
import {FrameParser,codecString,readMarker,summarize,drawFrame,reconnectBounded} from '../assets/player.js';
import {makeRng,createSimulation,markerBits} from '../assets/game/lab-simulation.js';
const packet=(data,pts,key)=>{let b=Buffer.alloc(13+data.length);b.writeUInt32BE(data.length);b.writeBigInt64BE(BigInt(pts),4);b[12]=+key;Buffer.from(data).copy(b,13);return b;};
test('frame parser fragmented and coalesced packets',()=>{let p=new FrameParser(),a=packet([1,2,3],12,true),b=packet([4],13,false);assert.deepEqual(p.push(a.subarray(0,8)),[]);let out=p.push(Buffer.concat([a.subarray(8),b]));assert.equal(out.length,2);assert.equal(out[0].timestamp,12);assert.equal(out[0].key,true);assert.deepEqual([...out[1].data],[4]);p.finish();});
test('rejects invalid sizes, flags and incomplete input',()=>{let p=new FrameParser();assert.throws(()=>p.push(Buffer.alloc(13)));let q=new FrameParser(),a=packet([1],0,false);q.push(a.subarray(0,7));assert.throws(()=>q.finish());a[12]=2;assert.throws(()=>new FrameParser().push(a));});
test('SPS profile and marker latency including rollover',()=>{assert.equal(codecString(Uint8Array.from([0,0,0,1,0x67,0x64,0,0x20,1,1,1])),'avc1.640020');let a=new Uint8ClampedArray(640*4);markerBits(4294967290).forEach((v,i)=>a[(i*16+8)*4]=v*255);assert.equal(readMarker(a,20),26);assert.equal(readMarker(new Uint8ClampedArray(640*4),20),null);});
test('canvas dimensions and actual draw invocation',()=>{let canvas={width:1280,height:720},args,closed=false;let f={displayWidth:640,displayHeight:360,close(){closed=true;}};drawFrame({drawImage(...x){args=x;}},f,canvas);assert.deepEqual([canvas.width,canvas.height],[640,360]);assert.equal(args[0],f);assert.equal(closed,false);assert.throws(()=>drawFrame({drawImage(){throw Error('draw');}},f,canvas));assert.equal(closed,false);});
test('seeded simulation inputs and restart',()=>{let a=makeRng(187),b=makeRng(187);assert.deepEqual(Array.from({length:20},a),Array.from({length:20},b));let mode='end',input,reloaded=0;let s=createSimulation({snapshot:()=>({mode,ammo:0,x:0,z:0,bots:[{x:0,z:10,alive:true}]}),restart:()=>{mode='play';},reload:()=>reloaded++,input:v=>input=v});s.tick();s.shot();s.kill();assert.equal(s.state.rounds,2);assert.equal(s.state.playTicks,1);assert.equal(s.state.totalShots,1);assert.equal(s.state.totalKills,1);assert.equal(input.forward,true);assert.equal(reloaded,1);});
test('statistics are distinct',()=>{assert.deepEqual(summarize([1,2,3,100]),{count:4,mean:26.5,median:2.5,p95:100,p99:100});assert.equal(summarize([]).median,null);});

test('large fragmented payload is assembled once and truncation fails',()=>{
 const data=Buffer.alloc(1024*1024,0x7f),wire=packet(data,123,true),p=new FrameParser();let frames=[];
 for(let i=0;i<wire.length;i+=257)frames.push(...p.push(wire.subarray(i,i+257)));
 p.finish();assert.equal(frames.length,1);assert.deepEqual(Buffer.from(frames[0].data),data);
 const q=new FrameParser();q.push(wire.subarray(0,-1));assert.throws(()=>q.finish());
});
test('bounded reconnect recovers and never retries permanent failures',async()=>{
 const signal=new AbortController().signal;let calls=0,delays=[];
 let result=await reconnectBounded(async()=>{if(++calls<3)throw Error('drop');return 'ok';},{signal,wait:async ms=>delays.push(ms)});
 assert.equal(result,'ok');assert.deepEqual(delays,[250,500]);
 calls=0;await assert.rejects(reconnectBounded(async()=>{calls++;throw Object.assign(Error('codec'),{retryable:false});},{signal,wait:async()=>{}}),/codec/);assert.equal(calls,1);
 calls=0;await assert.rejects(reconnectBounded(async()=>{calls++;throw Error('lost');},{signal,wait:async()=>{}}),/lost/);assert.equal(calls,5);
});
test('abort during backoff prevents further attempts',async()=>{
 const c=new AbortController();let calls=0;
 await assert.rejects(reconnectBounded(async()=>{calls++;throw Error('lost');},{signal:c.signal,onRetry:()=>c.abort()}));assert.equal(calls,1);
});
test('real loopback HTTP reconnect: 409, truncated frame, then recovery',async()=>{
 const {createServer}=await import('node:http');let attempts=0;
 const wire=packet([0,0,0,1,0x65,1],300,true);
 const server=createServer((req,res)=>{
   attempts++;
   if(attempts===1){res.writeHead(409);res.end();return;}
   res.writeHead(200,{'Content-Type':'application/octet-stream','Connection':'close'});
   if(attempts===2){res.end(wire.subarray(0,15));return;}
   res.write(wire.subarray(0,8));res.end(wire.subarray(8));
 });
 await new Promise((resolve,reject)=>{server.once('error',reject);server.listen(0,'127.0.0.1',resolve);});
 try{
   const signal=AbortSignal.timeout(5000),url='http://127.0.0.1:'+server.address().port;
   const frames=await reconnectBounded(async()=>{
     const r=await fetch(url,{signal});if(!r.ok)throw Error('HTTP '+r.status);
     const parser=new FrameParser(),out=[];for await(const chunk of r.body)out.push(...parser.push(chunk));
     parser.finish();return out;
   },{signal,delays:[10,20,40]});
   assert.equal(attempts,3);assert.equal(frames.length,1);assert.equal(frames[0].key,true);assert.equal(frames[0].timestamp,300);
 }finally{server.closeAllConnections();await new Promise(resolve=>server.close(resolve));}
});
