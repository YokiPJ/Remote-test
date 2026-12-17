// Incremental parser for the lab's Content-Length framed multipart response.
export function jpegDimensions(b){
  if(b.length<4||b[0]!==255||b[1]!==216||b.at(-2)!==255||b.at(-1)!==217)throw Error('incomplete JPEG');
  for(let i=2;i+3<b.length;){
    if(b[i++]!==255)throw Error('JPEG marker');
    while(b[i]===255)i++;
    let m=b[i++];if(m===0xda||m===0xd9)break;if(m===1||m>=0xd0&&m<=0xd7)continue;
    let n=b.readUInt16BE(i);if(n<2||i+n>b.length)throw Error('JPEG segment');
    if(m>=0xc0&&m<=0xcf&&![0xc4,0xc8,0xcc].includes(m)){if(n<8)throw Error('SOF');return {width:b.readUInt16BE(i+5),height:b.readUInt16BE(i+3)};}
    i+=n;
  }throw Error('SOF missing');
}
export class MjpegParser{
  constructor(){this.buffer=Buffer.alloc(0);}
  push(chunk){
    this.buffer=Buffer.concat([this.buffer,chunk]);let out=[];
    while(this.buffer.length){
      let end=this.buffer.indexOf('\r\n\r\n');if(end<0){if(this.buffer.length>8192)throw Error('MJPEG headers too large');break;}
      let h=this.buffer.subarray(0,end).toString('ascii');
      let size=Number(h.match(/\r\nContent-Length: (\d+)/i)?.[1]);
      if(!h.startsWith('--frame\r\n')||!Number.isInteger(size)||size<4||size>4_000_000)throw Error('MJPEG header');
      let start=end+4;if(this.buffer.length<start+size+2)break;
      let data=this.buffer.subarray(start,start+size);
      if(this.buffer.subarray(start+size,start+size+2).toString()!=='\r\n')throw Error('MJPEG separator');
      out.push({data,...jpegDimensions(data)});this.buffer=this.buffer.subarray(start+size+2);
    }return out;
  }
}
