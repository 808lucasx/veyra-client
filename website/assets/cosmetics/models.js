import * as T from './vendor/three.js';
import {unzipSync, strFromU8} from './vendor/fflate.js';

const rad = Math.PI / 180;
const zero = [0,0,0];
const at = ([x,y,z]) => new T.Vector3(x,y,-z);
const angles = ([x,y,z]) => new T.Euler(x*rad, -y*rad, -z*rad,'ZYX');

function surface(image, frames=1) {
  const map = new T.Texture(image);
  map.needsUpdate = true;
  map.colorSpace = T.SRGBColorSpace;
  map.magFilter = map.minFilter = T.NearestFilter;
  map.generateMipmaps = false;
  map.wrapS = map.wrapT = T.RepeatWrapping;
  map.repeat.y = 1 / frames;
  map.offset.y = 1 - map.repeat.y;
  return new T.MeshLambertMaterial({map, side:T.DoubleSide, alphaTest:0.1});
}

// Bedrock coordinates are in pixels with positive Z toward the player's back.
function cube(c, material, width, height, pivot=zero, mirror=false) {
  const [w,h,d] = c.size, extra = 2*(c.inflate || 0);
  const size = c.size.map(v => Math.max(.002, v+extra));
  const box = new T.BoxGeometry(...size);
  let faces = c.uv;
  if (Array.isArray(faces)) {
    const [u,v] = faces;
    faces = {
      north:[u+d,v+d,w,h], south:[u+2*d+w,v+d,w,h],
      east:[u,v+d,d,h], west:[u+d+w,v+d,d,h],
      up:[u+d,v,w,d], down:[u+d+w,v+d,w,-d]
    };
  }
  box.clearGroups();
  const indices = [];
  ['west','east','up','down','north','south'].forEach((side,i) => {
    const face = faces?.[side];
    if (!face) return;
    const [u,v,a,b] = Array.isArray(face) ? face : [...face.uv,...(face.uv_size || [[d,h],[d,h],[w,d],[w,d],[w,h],[w,h]][i])];
    if (!a || !b) return;
    const turn = ((face.uv_rotation || 0)/90 + 4)%4;
    const corners = [[0,0],[1,0],[1,1],[0,1]];
    [0,1,3,2].forEach((corner,j) => {
      const [x,y] = corners[(corner+4-turn)%4];
      // Inset the edge by a fraction of a texel to avoid sampling adjacent
      // atlas tiles on the outer skin layer and transparent wing membranes.
      const du = Math.sign(a)*Math.min(.04,Math.abs(a)/4);
      const dv = Math.sign(b)*Math.min(.04,Math.abs(b)/4);
      box.attributes.uv.setXY(4*i+j, (u+du+(a-2*du)*x)/width, 1-(v+dv+(b-2*dv)*y)/height);
    });
    for (let k=0;k<6;k++) indices.push(box.index.getX(6*i+k));
  });
  box.setIndex(indices);
  const mesh = new T.Mesh(box, material);
  if (c.mirror ?? mirror) mesh.scale.x = -1;
  const center = at(c.origin.map((v,i)=>v+c.size[i]/2));
  if (c.rotation) {
    const anchor = at(c.pivot || pivot);
    mesh.rotation.copy(angles(c.rotation));
    center.sub(anchor).applyEuler(mesh.rotation).add(anchor);
  }
  mesh.position.copy(center.sub(at(pivot)));
  return mesh;
}

export function avatar(image, slim=false) {
  const rig = new T.Group(), bones = new Map(), mat = surface(image);
  const old = image.width === image.height * 2;
  const arm = slim && !old ? 3 : 4;
  function part(name, pivot, origin, size, base, overlay, mirror=false) {
    const node = new T.Group();
    node.position.copy(at(pivot));
    rig.add(node);
    bones.set(name,node);
    for (const [layer,uv] of [base,overlay].entries()) {
      if (!uv || (old && layer && name !== 'head')) continue;
      const inflate = layer ? (name === 'head' ? .5 : .25) : 0;
      node.add(cube({origin,size,uv,inflate,mirror},mat,64,old ? 32 : 64,pivot));
    }
  }
  part('head',[0,24,0],[-4,24,-4],[8,8,8],[0,0],[32,0]);
  part('body',[0,24,0],[-4,12,-2],[8,12,4],[16,16],[16,32]);
  part('rightArm',[-5,22,0],[-4-arm,12,-2],[arm,12,4],[40,16],[40,32]);
  part('leftArm',[5,22,0],[4,12,-2],[arm,12,4],old?[40,16]:[32,48],[48,48],old);
  part('rightLeg',[-1.9,12,0],[-4,0,-2],[4,12,4],[0,16],[0,32]);
  part('leftLeg',[1.9,12,0],[0,0,-2],[4,12,4],old?[0,16]:[16,48],[0,48],old);
  return {root:rig,bones};
}

export function mannequin() {
  const image = document.createElement('canvas');
  image.width = image.height = 64;
  const ctx=image.getContext('2d');
  function block(x,y,w,h,color) {ctx.fillStyle=color;ctx.fillRect(x,y,w,h)}
  const hair='#332544', face='#dca17e', jacket='#784bcc', dark='#332f4d';
  block(0,0,32,16,hair);
  block(8,10,8,6,face);
  block(8,10,2,1,hair); block(15,10,1,2,hair);
  block(9,12,2,1,'white'); block(13,12,2,1,'white');
  block(10,12,1,1,hair); block(13,12,1,1,hair); block(11,14,2,1,'#925653');
  block(16,16,24,16,jacket);block(22,20,4,12,'#e1ddfa');
  block(40,16,16,16,jacket);block(32,48,16,16,jacket);
  for(const [x,y] of [[40,16],[32,48]]) {
    block(x,y+11,16,2,'#ac91ef');block(x,y+13,16,3,face);
  }
  for(const [x,y] of [[0,16],[16,48]]) {
    block(x,y,16,16,dark);block(x,y+13,16,3,'#e6e2fc');block(x,y+15,16,1,'#9b79e0');
  }
  for(let i=0;i<4;i++) {
    block(32+i,23+i,1,2,'#e3d6ff');block(39-i,23+i,1,2,'#e3d6ff');
  }
  return image;
}

export async function lookup(name) {
  const img = new Image();
  img.crossOrigin='anonymous';
  img.referrerPolicy='no-referrer';
  img.src='https://mc-heads.net/skin/'+encodeURIComponent(name);
  await img.decode();
  if (![1,2].includes(img.width/img.height) || img.width < 64) throw Error('Invalid skin');
  const canvas=document.createElement('canvas');
  canvas.width=64; canvas.height=img.height*64/img.width;
  const ctx=canvas.getContext('2d',{willReadFrequently:true});
  ctx.imageSmoothingEnabled=false;
  ctx.drawImage(img,0,0,64,canvas.height);
  const pixels=ctx.getImageData(0,0,64,canvas.height).data;
  const alpha=(x,y)=>pixels[(y*64+x)*4+3];
  const slim=canvas.height===64 && !alpha(54,24) && !alpha(55,30) && !alpha(46,57);
  // Legacy skins often fill the unused head overlay with opaque black.
  if(canvas.height===32 && ctx.getImageData(32,0,32,16).data.every((v,i)=>i%4!==3 || v===255)) {
    ctx.clearRect(32,0,32,16);
  }
  // The provider returns a Steve texture with HTTP 200 on a lookup miss.
  const hash=await crypto.subtle.digest('SHA-256',pixels);
  const digest=Array.from(new Uint8Array(hash),n=>n.toString(16).padStart(2,'0')).join('');
  const fallback=digest==='2de9f1efb4cf85f020c68465acf41f8211e2402e7425ffc902537b0e7046e4f0';
  return {image:canvas,slim,fallback};
}

function buildGeo(geo,mat,root,bones) {
  const {texture_width:w,texture_height:h}=geo.description;
  for (const b of geo.bones) {
    const node = new T.Group();
    node.userData.pivot = b.pivot || zero;
    node.rotation.copy(angles(b.rotation || zero));
    for (const c of b.cubes || []) node.add(cube(c,mat,w,h,node.userData.pivot,b.mirror));
    bones.set(b.name,node);
  }
  for (const b of geo.bones) {
    const node=bones.get(b.name);
    const parent=bones.get(b.parent) || root;
    node.position.copy(at(node.userData.pivot).sub(at(parent.userData.pivot || zero)));
    parent.add(node);
  }
}

function buildObj(text,mat,root,bones,prop) {
  const v=[null],uv=[null];
  let name='', positions=[], coords=[];
  function flush() {
    if (!positions.length) return;
    const geom=new T.BufferGeometry();
    geom.setAttribute('position',new T.Float32BufferAttribute(positions,3));
    geom.setAttribute('uv',new T.Float32BufferAttribute(coords,2));
    geom.computeVertexNormals();
    const mesh=new T.Mesh(geom,mat);
    root.add(mesh);
    if (name) bones.set(name,mesh);
    positions=[]; coords=[];
  }
  for(const line of text.split(/\r?\n/)) {
    const [op,...values]=line.trim().split(/\s+/);
    if(op==='o'){flush(); name=values[0]}
    if(op==='v') v.push([(prop?-16:16)*values[0],16*values[1],-16*values[2]]);
    if(op==='vt') uv.push([+values[0],+values[1]]);
    if(op!=='f') continue;
    const face=values.map(pair=>pair.split('/').map(Number));
    for(let i=2;i<face.length;i++) {
      for(const [p,t] of [face[0],face[i-1],face[i]]) {
        positions.push(...v[p<0?v.length+p:p]);
        coords.push(...(uv[t<0?uv.length+t:t] || [0,0]));
      }
    }
  }
  flush();
}

// Interpret the numeric, idle-pose subset of Molang. Asset strings never run as JS.
const math = {
  sin:x=>Math.sin(x*rad),cos:x=>Math.cos(x*rad), abs:Math.abs,
  clamp:(x,a,b)=>Math.max(a,Math.min(x,b)),min:Math.min,max:Math.max,
  pow:Math.pow, sqrt:Math.sqrt, floor:Math.floor, mod:(x,y)=>x%y
};
function scalar(value,fallback) {
  if(Number.isFinite(+value)) return ()=>+value;
  if(typeof value!=='string' || value.length>700) return ()=>fallback;
  try {
    const tokens=value.toLowerCase().replace(/\s/g,'').match(/[a-z_][\w.]*|\d*\.\d+|\d+|./g);
    let pos=0;
    function parse(min=0) {
      const token=tokens[pos++];
      let fn;
      if(token==='(') {fn=parse(); if(tokens[pos++]!==')') throw Error()}
      else if(token==='-') {const a=parse(3);fn=t=>-a(t)}
      else if(token==='query.life_time'||token==='query.anim_time') fn=t=>t;
      else if(token?.startsWith('query.')) fn=()=>0;
      else if(Number.isFinite(+token)) fn=()=>+token;
      else if(token?.startsWith('math.') && Object.hasOwn(math,token.slice(5)) && tokens[pos++]==='(') {
        const f=math[token.slice(5)], args=[parse()];
        while(tokens[pos]===','){pos++;args.push(parse())}
        if(tokens[pos++]!==')') throw Error();
        fn=t=>f(...args.map(a=>a(t)));
      } else throw Error();
      while(true) {
        const op=tokens[pos], prec=op==='+'||op==='-'?1:op==='*'||op==='/'?2:0;
        if(prec<=min) return fn;
        pos++;
        const a=fn, b=parse(prec);
        fn=t=>op==='+'?a(t)+b(t):op==='-'?a(t)-b(t):op==='*'?a(t)*b(t):a(t)/b(t);
      }
    }
    const result=parse();
    if(pos===tokens.length) return t=>{const n=result(t);return Number.isFinite(n)?n:fallback};
  } catch { /* Unsupported expressions keep the rest pose. */ }
  return ()=>fallback;
}

function track(channel,fallback) {
  const vector=x=>{
    const v=x?.post ?? x?.pre ?? x?.vector ?? x ?? fallback;
    const fns=(Array.isArray(v)?v:[v,v,v]).map(n=>scalar(n,fallback));
    return t=>fns.map(fn=>fn(t));
  };
  if(!channel || typeof channel!=='object' || Array.isArray(channel)) return vector(channel);
  const keys=Object.entries(channel).filter(([time])=>Number.isFinite(+time))
    .map(([time,v])=>[+time,vector(v)]).sort((a,b)=>a[0]-b[0]);
  if(!keys.length) return vector(channel);
  let i=0;
  return t=>{
    while(i>0 && keys[i][0]>t) i--;
    while(i+1<keys.length && keys[i+1][0]<=t) i++;
    const [time,read]=keys[i], a=read(t), after=keys[i+1];
    if(!after || t<=time) return a;
    const b=after[1](t), mix=(t-time)/(after[0]-time);
    return a.map((n,j)=>n+(b[j]-n)*mix);
  };
}
function animate(clip,bones) {
  const updates=[];
  for(const [name,data] of Object.entries(clip?.bones || {})) {
    const node=bones.get(name);
    if(!node) continue;
    const pos=node.position.clone(), rotation=node.rotation.clone();
    const move=track(data.position,0), spin=track(data.rotation,0), size=track(data.scale,1);
    updates.push(t=>{
      node.position.copy(pos).add(at(move(t)));
      const r=angles(spin(t));
      node.rotation.set(rotation.x+r.x,rotation.y+r.y,rotation.z+r.z,'ZYX');
      node.scale.fromArray(size(t));
    });
  }
  return seconds=>{
    const time=clip?.animation_length ? seconds%clip.animation_length : seconds;
    for(const update of updates) update(time);
  };
}

export function url(key,ext) {
  if(key.includes('/')) return '/veyra/plus-files/'+key;
  return '/veyra/dist/wardrobe/'+key+ext;
}

export async function load(item,signal) {
  const response=await fetch(url(item.asset,'.zip'),{signal});
  if(!response.ok) throw Error('Asset unavailable');
  const bytes=new Uint8Array(await response.arrayBuffer());
  let total=0;
  const files=bytes[0]===137 ? {'cape.png':bytes} : unzipSync(bytes,{filter:entry=>{
    total+=entry.originalSize;
    if(total>64*1024*1024) throw Error('Oversize model');
    return true;
  }});
  const names=Object.keys(files);
  function json(path) {
    return path && JSON.parse(strFromU8(files[path]).replace(/^\uFEFF/,''));
  }
  const geo=json(names.find(k=>k.endsWith('.geo.json')))?.['minecraft:geometry']?.[0];
  const obj=names.find(k=>k.endsWith('.obj'));
  const texture=files['cape.sheet'] || files['skin.png'] ||
    files[names.find(k=>k.endsWith('.png') && !k.includes('glow') && !k.startsWith('veyra_particles/'))];
  const animation=json(names.find(k=>k.endsWith('.animation.json')) ||
    (item.kind==='emote' && names.find(k=>k.endsWith('.json') && k!=='manifest.json')))?.animations;
  const clip=animation && (animation.main || animation.idle || Object.values(animation)[0]);
  const root=new T.Group(), bones=new Map();
  let mat,frames=1,rate=10,sequence;
  if(texture) {
    const image=await createImageBitmap(new Blob([texture],{type:'image/png'}),{imageOrientation:'flipY',premultiplyAlpha:'none'});
    const layout=json('mesh.json' in files?'mesh.json':null);
    const [w,h]=item.kind==='cape'?[64,32]:(layout?.texture_size ||
      [geo?.description.texture_width,geo?.description.texture_height]);
    const n=image.height*w/(image.width*h);
    if(Number.isInteger(n) && n>1) frames=n;
    const meta=json(files['cape.png.mcmeta']?'cape.png.mcmeta':null)?.animation;
    if(meta?.frametime) rate=20/meta.frametime;
    if(meta?.frames?.length) sequence=meta.frames.flatMap(f=>typeof f==='number'?[f]:Array(Math.min(f.time||1,50)).fill(f.index));
    mat=surface(image,frames);
    if(item.kind==='cape') {
      const panel=cube({origin:[-5,8,2.3],size:[10,16,1],uv:{
        south:{uv:[1,1],uv_size:[10,16]},north:{uv:[12,1],uv_size:[10,16]},
        west:{uv:[0,1],uv_size:[1,16]},east:{uv:[11,1],uv_size:[1,16]},
        up:{uv:[1,0],uv_size:[10,1]},down:{uv:[11,0],uv_size:[10,1]}
      }},mat,64,32,[0,24,2.3]);
      root.position.set(0,24,-2.3);
      root.add(panel);
    } else if(geo) buildGeo(geo,mat,root,bones);
    else if(obj) buildObj(strFromU8(files[obj]),mat,root,bones,item.kind==='emote');
    else throw Error('Missing model');
  } else if(!clip) throw Error('Missing animation');
  if(item.kind==='pet') root.position.set(13,0,1);
  const update=animate(clip,bones);
  function tick(time) {
    update(time);
    if(item.kind==='cape') root.rotation.x=.18+.035*Math.sin(time*2.7);
    if(frames>1) {
      const i=Math.floor(time*rate);
      const frame=sequence?sequence[i%sequence.length]:i%frames;
      mat.map.offset.y=1-(frame+1)/frames;
    }
  }
  tick(0);
  return {root,tick,bind:player=>animate(clip,player.bones)};
}

export function dispose(root) {
  const materials=new Set();
  root.traverse(node=>{if(node.isMesh){node.geometry.dispose();materials.add(node.material)}});
  for(const mat of materials) {
    mat.map?.image?.close?.();
    mat.map?.dispose();
    mat.dispose();
  }
  root.removeFromParent();
}

