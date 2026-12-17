// Seeded random input and a simulation controller independent of the WebGL view.
export function makeRng(seed) {
  let n=seed>>>0;
  return ()=>{n=(n+0x6D2B79F5)>>>0;let t=n;t=Math.imul(t^t>>>15,t|1);t^=t+Math.imul(t^t>>>7,t|61);return ((t^t>>>14)>>>0)/4294967296;};
}
export function createSimulation(adapter) {
  const state={rounds:1,ticks:0,totalShots:0,totalKills:0,playTicks:0};
  return {state,shot(){state.totalShots++;},kill(){state.totalKills++;},
    tick(){state.ticks++;let s=adapter.snapshot();
      if(s.mode==='end'||s.mode==='pause'){adapter.restart();state.rounds++;s=adapter.snapshot();}
      if(s.mode!=='play')return;state.playTicks++;
      const closest=s.bots.filter(b=>b.alive).map(b=>({dx:b.x-s.x,dz:b.z-s.z,d:Math.hypot(b.x-s.x,b.z-s.z)})).sort((a,b)=>a.d-b.d)[0];
      if(closest)adapter.input({yaw:Math.atan2(closest.dx,closest.dz),pitch:.04,forward:closest.d>9,back:closest.d<4,left:state.ticks%60<20,right:state.ticks%60>=40,fire:closest.d<35});
      if(s.ammo===0)adapter.reload();
    }};
}
export function markerBits(ms) {
  return [...Array(40)].map((_,i)=>i<8?(0xa5>>>(7-i))&1:((ms>>>0)>>>(39-i))&1);
}
export function installMarker(document, raf=globalThis.requestAnimationFrame) {
  const marker=document.createElement('canvas');marker.width=640;marker.height=24;
  marker.style.cssText='position:fixed;left:0;top:0;width:640px;height:24px;z-index:2147483647;pointer-events:none';
  document.body.appendChild(marker);const mc=marker.getContext('2d');
  function stamp(){markerBits(Date.now()).forEach((v,i)=>{mc.fillStyle=v?'#fff':'#000';mc.fillRect(i*16,0,16,24);});raf(stamp);}
  stamp();
}
