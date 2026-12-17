export const MAX_PACKET=4_000_000;
export class FrameParser {
  constructor(){this.pending=new Uint8Array(0);}
  push(value){
    const a=new Uint8Array(this.pending.length+value.length);a.set(this.pending);a.set(value,this.pending.length);
    let off=0;const packets=[];
    while(a.length-off>=13){
      const v=new DataView(a.buffer,off),n=v.getUint32(0),ts=v.getBigInt64(4),flag=v.getUint8(12);
      if(n===0||n>MAX_PACKET||ts<0n||ts>BigInt(Number.MAX_SAFE_INTEGER)||flag>1)throw Error('Pacote inválido');
      if(a.length-off<13+n)break;
      packets.push({data:a.slice(off+13,off+13+n),timestamp:Number(ts),key:flag===1});off+=13+n;
    }
    this.pending=a.slice(off);if(this.pending.length>MAX_PACKET+13)throw Error('Buffer inválido');return packets;
  }
  finish(){if(this.pending.length)throw Error('Pacote incompleto');}
}
export function codecString(d){
  for(let i=0;i<d.length-7;i++){if(d[i]===0&&d[i+1]===0){let j=d[i+2]===1?i+3:d[i+2]===0&&d[i+3]===1?i+4:-1;if(j>=0&&(d[j]&31)===7)return 'avc1.'+Array.from(d.slice(j+1,j+4),v=>v.toString(16).padStart(2,'0')).join('');}}
  throw Error('SPS ausente');
}
export function readMarker(row,now,offset=0){
  if(row.length<640*4||!Number.isFinite(offset))return null;
  let magic=0,n=0;for(let i=0;i<40;i++){let bit=row[(i*16+8)*4]>128?1:0;if(i<8)magic=(magic<<1)|bit;else n=(n<<1)|bit;}
  if(magic!==165)return null;
  const ms=(((Math.round(now+offset)>>>0)-(n>>>0))>>>0);return ms<10000?ms:null;
}
export function summarize(values){
  if(!values.length)return {count:0,mean:null,median:null,p95:null,p99:null};
  const a=[...values].sort((x,y)=>x-y),q=p=>a[Math.max(0,Math.ceil(a.length*p)-1)];
  return {count:a.length,mean:a.reduce((x,y)=>x+y,0)/a.length,median:a.length%2?a[(a.length-1)/2]:(a[a.length/2-1]+a[a.length/2])/2,p95:q(.95),p99:q(.99)};
}
export function drawFrame(ctx,frame,canvas){
  try{if(canvas.width!==frame.displayWidth||canvas.height!==frame.displayHeight){canvas.width=frame.displayWidth;canvas.height=frame.displayHeight;}ctx.drawImage(frame,0,0,canvas.width,canvas.height);}
  catch(e){throw e;}
}
function boot(){
  const status=document.querySelector('#status'),canvas=document.querySelector('canvas'),ctx=canvas.getContext('2d'),marker=document.createElement('canvas');
  marker.width=640;marker.height=24;const mc=marker.getContext('2d',{willReadFrequently:true});
  const offset=Number(new URLSearchParams(location.search).get('offset')||0);
  const stats=window.liveStats={decoded:0,received:0,error:null,latencies:[],dropped:0,resetPending:0,duplicatePts:0,bytes:0,keyframes:0,state:'connecting'};
  let decoder,controller,timer,epoch=0,lastPts=null,last=0,interval=performance.now(),busy=false;
  function state(s,label){stats.state=s;status.textContent=label;}
  function clear(){clearTimeout(timer);if(decoder&&decoder.state!=='closed')decoder.close();decoder=null;}
  function touch(){clearTimeout(timer);timer=setTimeout(()=>controller.abort(),5000);}
  function config(data){return {codec:codecString(data),optimizeForLatency:true,hardwareAcceleration:'prefer-hardware'};}
  async function run(){
    if(busy)return;busy=true;let id=++epoch;
    controller=new AbortController();stats.error=null;state('connecting','Conectando...');
    let resync=false;
    try{
      if(!window.VideoDecoder)throw Error('WebCodecs indisponível');
      touch();let response=await fetch('/video',{cache:'no-store',signal:controller.signal});
      if(!response.ok)throw Error('HTTP '+response.status);
      const reader=response.body.getReader(),parser=new FrameParser();
      while(true){
        const {done,value}=await reader.read();if(done){parser.finish();break;}touch();
        for(const p of parser.push(value)){
          stats.received++;stats.bytes+=p.data.length;if(p.key)stats.keyframes++;if(lastPts===p.timestamp)stats.duplicatePts++;lastPts=p.timestamp;
          if(!decoder){
            if(!p.key){stats.dropped++;continue;}
            const cfg=config(p.data);if(!(await VideoDecoder.isConfigSupported(cfg)).supported)throw Error('Codec não suportado '+cfg.codec);
            decoder=new VideoDecoder({output:f=>{
              if(id!==epoch){f.close();return;}
              try{
                // Canvas drawing is measured here, not physical monitor presentation.
                drawFrame(ctx,f,canvas);
                if(stats.decoded%5===0&&canvas.width>=640&&canvas.height>=24){
                  mc.drawImage(f,0,0,640,24,0,0,640,24);
                  let ms=readMarker(mc.getImageData(0,12,640,1).data,Date.now(),offset);
                  if(ms!==null){stats.latencies.push(ms);if(stats.latencies.length>120)stats.latencies.shift();}
                }
                stats.decoded++;let now=performance.now();
                if(now-interval>1000){state('connected','LIVE • '+Math.round((stats.decoded-last)*1000/(now-interval))+' FPS • '+stats.decoded+' frames');last=stats.decoded;interval=now;}
              }catch(e){stats.error=String(e);controller.abort();}finally{f.close();}
            },error:e=>{stats.error=String(e);controller.abort();}});decoder.configure(cfg);
          }
          if(decoder.decodeQueueSize>8){resync=true;state('buffering','Buffer atrasado; aguardando keyframe');}
          if(resync){
            if(!p.key){stats.dropped++;continue;}
            stats.resetPending+=decoder.decodeQueueSize;decoder.reset();decoder.configure(config(p.data));resync=false;
          }
          decoder.decode(new EncodedVideoChunk({type:p.key?'key':'delta',timestamp:p.timestamp,data:p.data}));
        }
      }
      if(decoder&&decoder.state==='configured')await Promise.race([decoder.flush(),new Promise(r=>setTimeout(r,1000))]);
      state('ended','Sessão encerrada • '+stats.decoded+' frames');
    }catch(e){stats.error=stats.error||String(e);state('disconnected','Desconectado: '+stats.error);}
    finally{clear();controller.abort();busy=false;}
  }
  document.querySelector('#reconnect').addEventListener('click',()=>{if(!busy)run();});
  window.addEventListener('pagehide',()=>{epoch++;if(controller)controller.abort();clear();});
  run();
}
if(typeof document!=='undefined')boot();
