import {load, lookup, url, dispose} from './models.js';
import {fitting, thumbnail} from './viewer.js';

const $=id=>document.getElementById(id);
const types={all:'All',cape:'Capes',wings:'Wings',hat:'Hats',glasses:'Face',backpack:'Back',
  shoulder:'Shoulders',pet:'Pets',aura:'Auras',boots:'Boots',glove:'Hands',emote:'Emotes'};
const labels={cape:'Cape',wings:'Wings',hat:'Hat',glasses:'Face',backpack:'Back',shoulder:'Shoulder',
  pet:'Pet',aura:'Aura',boots:'Boots',glove:'Hand',emote:'Emote'};
let viewer, items=[], selected='all', page=0, results=[], controller,observer;
let lookupId=0;
const pending=new Map(), limit=20;
const number=n=>n.toLocaleString('en-US');
const mobile=()=>matchMedia('(max-width:760px)').matches;

function notice(text='') {
  $('notice').textContent=text;
  $('notice').hidden=!text;
}
function button(text,click) {
  const b=document.createElement('button');
  b.type='button'; b.textContent=text; b.onclick=click;
  return b;
}
function feedback(text,error=false) {
  $('feedback').textContent=text;
  $('feedback').classList.toggle('error',error);
}
function cancel(slot) {
  pending.get(slot)?.abort();
  pending.delete(slot);
}
function sync() {
  $('worn').replaceChildren();
  for(const {item} of viewer.equipped.values()) {
    const b=button(item.title+'  ×',()=>toggle(item));
    b.setAttribute('aria-label','Remove '+item.title);
    $('worn').append(b);
  }
  $('clear').disabled=!viewer.equipped.size && !pending.size;
  if(!viewer.equipped.size) $('worn').textContent='Choose a cosmetic to try it on.';
  for(const b of $('items').children) {
    b.setAttribute('aria-pressed',String(viewer.equipped.get(b.dataset.slot)?.item.id===+b.dataset.id));
  }
}
async function toggle(item,scroll=false) {
  if(!viewer) return;
  const {slot,id}=item;
  cancel(slot);
  notice();
  if(viewer.equipped.get(slot)?.item.id===id) {
    viewer.drop(slot);
    sync();
    return;
  }
  if(scroll && mobile()) $('model').scrollIntoView({block:'start'});
  const request=new AbortController();
  pending.set(slot,request);
  sync();
  notice('Loading '+item.title+'…');
  try {
    const model=await load(item,request.signal);
    if(request.signal.aborted) {dispose(model.root);return}
    viewer.wear(item,model);
    notice();
  } catch(e) {
    if(!request.signal.aborted) {
      console.error('Preview failed',id,e);
      notice('Could not load '+item.title+'. Select it to retry.');
    }
  } finally {
    if(request===pending.get(slot)) pending.delete(slot);
    sync();
  }
}
function controls() {
  viewer=fitting($('model'));
  $('front').onclick=()=>viewer.face(false);
  $('back').onclick=()=>viewer.face(true);
  $('plus').onclick=()=>viewer.scale(1.18);
  $('minus').onclick=()=>viewer.scale(1/1.18);
  function pauseState() {
    const title=viewer.paused?'Play animations':'Pause animations';
    $('pause').title=title;
    $('pause').setAttribute('aria-label',title);
    $('pause').textContent=viewer.paused?'▶':'Ⅱ';
  }
  pauseState();
  $('pause').onclick=()=>{viewer.toggle();pauseState()};
  $('clear').onclick=()=>{
    for(const slot of pending.keys()) cancel(slot);
    notice();viewer.clear();sync();
  };
  $('default').onclick=()=>{
    lookupId++;
    viewer.setSkin();
    $('default').hidden=true;
    $('username').value='';
    feedback('Drag to rotate. Skin lookup uses MCHeads.');
  };
  $('lookup').onsubmit=async e=>{
    e.preventDefault();
    const id=++lookupId, name=$('username').value.trim();
    if(!/^[A-Za-z0-9_]{1,16}$/.test(name)) {
      feedback('Use only Minecraft name letters, numbers and underscores.',true);return;
    }
    feedback('Looking up '+name+'…');
    try {
      const skin=await lookup(name);
      if(id!==lookupId) return;
      viewer.setSkin(skin);
      $('default').hidden=false;
      if(skin.fallback) feedback('MCHeads returned the default Steve skin. Check the name.',true);
      else feedback(name+' · '+(skin.slim?'Slim':'Classic')+' skin via MCHeads');
    } catch {
      if(id===lookupId) feedback('Skin unavailable. Check the name or try again later.',true);
    }
  };
}
try {controls()} catch(e) {
  console.error(e);
  notice('Enable WebGL 2 to try on cosmetics in 3D.');
  for(const input of document.querySelectorAll('aside button,aside input')) input.disabled=true;
}

function filter() {
  const query=$('search').value.toLowerCase().trim().split(/\s+/);
  results=items.filter(item=>(selected==='all'||item.kind===selected) && query.every(word=>item.search.includes(word)));
  page=0;
  renderPage();
}
function renderPage() {
  controller?.abort();
  observer?.disconnect();
  controller=new AbortController();
  const {signal}=controller;
  const pages=Math.ceil(results.length/limit);
  const start=page*limit, subset=results.slice(start,start+limit);
  $('pages').textContent=(pages?page+1:0)+' / '+pages;
  $('count').textContent=subset.length ? number(start+1)+'–'+number(start+subset.length)+' of '+number(results.length) : '0 results';
  $('prev').disabled=!page;
  $('next').disabled=page+1>=pages;
  $('more').hidden=page+1>=pages;
  $('empty').hidden=!!results.length;
  $('items').replaceChildren();
  const queue=[];
  let active=0;
  function pump() {
    while(queue.length && active<3 && !signal.aborted) {
      const [item,art]=queue.shift();
      const canvas=document.createElement('canvas');
      active++;
      thumbnail(item,canvas,signal).then(()=>{
        if(!signal.aborted) art.replaceChildren(canvas);
      }).catch(e=>{if(!signal.aborted)console.warn('Thumbnail',item.id,e)})
        .finally(()=>{active--;pump()});
    }
  }
  observer=new IntersectionObserver(entries=>{
    if(signal.aborted) return;
    for(const entry of entries) if(entry.isIntersecting) {
      observer.unobserve(entry.target);
      queue.push([subset[entry.target.dataset.index],entry.target]);
    }
    pump();
  },{rootMargin:'140px'});
  subset.forEach((item,index)=>{
    const card=button('',()=>toggle(item,true));
    card.className='card';card.dataset.id=item.id;card.dataset.slot=item.slot;
    card.disabled=!viewer;
    const art=document.createElement('div'), label=document.createElement('strong'), type=document.createElement('small');
    art.className='art';art.dataset.index=index;
    art.setAttribute('aria-hidden','true');
    const custom=item.asset.includes('/');
    if(item.cover!==null && (custom || item.kind==='cape' || item.kind==='emote' || !viewer)) {
      const image=new Image();
      image.alt='';image.loading='lazy';
      image.onerror=()=>{if(viewer && !signal.aborted)observer.observe(art)};
      image.src=url(item.cover||item.asset,'.png');
      art.append(image);
    } else if(viewer) observer.observe(art);
    label.textContent=item.title;
    type.textContent=labels[item.kind] || item.kind;
    card.append(art,label,type);
    $('items').append(card);
  });
  if(viewer) sync();
}
function category(key) {
  selected=key;
  for(const b of $('filters').children) b.setAttribute('aria-pressed',String(b.dataset.category===key));
  filter();
}
function advance(delta) {
  page+=delta;
  renderPage();
  if($('items').getBoundingClientRect().top<0) $('filters').scrollIntoView({block:'start'});
}
async function start() {
  const response=await fetch('./catalog.json',{cache:'no-cache'});
  if(!response.ok) throw Error('Catalog unavailable');
  const data=await response.json();
  items=data.map(([id,kind,title,asset,cover,slot])=>({id,kind,title,asset,cover,slot:slot||kind,
    search:[id,title,kind,types[kind],slot,kind==='shoulder'?'pet':''].join(' ').toLowerCase()}));
  $('total').textContent=number(items.length)+' items';
  // A cross-section of the collection comes first. The remaining items keep their display order.
  const picks=[329,207,17,47,97,6017,38,90,325,326,327,328,34,19,2994,3026];
  const rank=new Map(picks.map((id,i)=>[id,i]));
  items.sort((a,b)=>(rank.get(a.id)??100)-(rank.get(b.id)??100)||a.title.localeCompare(b.title));
  for(const [key,name] of Object.entries(types)) {
    const b=button(name,()=>category(key));
    b.dataset.category=key;
    $('filters').append(b);
  }
  $('prev').onclick=()=>advance(-1);
  $('next').onclick=$('more').onclick=()=>advance(1);
  $('search').oninput=filter;
  $('empty').querySelector('button').onclick=()=>{$('search').value='';category('all')};
  category('all');
  if(items.length) await toggle(items[0]);
}
start().catch(e=>{
  console.error(e);
  $('count').textContent='Catalog unavailable. Refresh to retry.';
});

