import * as T from './vendor/three.js';
import {avatar, dispose, load, mannequin} from './models.js';

function setup(canvas) {
  const renderer=new T.WebGLRenderer({canvas,antialias:false,alpha:true});
  const scene=new T.Scene(), camera=new T.OrthographicCamera(-1,1,1,-1,.1,600);
  const key=new T.DirectionalLight(0xfffaff,1.8);
  key.position.set(-5,9,6);
  const fill=new T.DirectionalLight(0xebe2ff,1.35);
  fill.position.set(6,5,-8);
  scene.add(key,fill,new T.AmbientLight(0xffffff,1.9));
  camera.position.z=220;
  return {renderer,scene,camera};
}
function project(camera,width,height,span) {
  camera.top=span/2;
  camera.bottom=-span/2;
  camera.right=span*width/height/2;
  camera.left=-camera.right;
  camera.updateProjectionMatrix();
}
const rear=kind=>['cape','wings','backpack'].includes(kind);

export function fitting(canvas) {
  const {scene,camera,renderer}=setup(canvas);
  const mount=new T.Group(), stage=new T.Group(), equipped=new Map();
  scene.add(stage);stage.add(mount);
  mount.position.y=-16;
  let skin=mannequin(), slim=false, player, pose, yaw=-.35, pitch=.08, zoom=1, span=43;
  let paused=matchMedia('(prefers-reduced-motion: reduce)').matches;
  let width=1,height=1,time=0,previous=0,dirty=true;
  function fit() {
    stage.rotation.set(0,0,0);
    mount.position.set(0,0,0);
    const box=new T.Box3().setFromObject(mount,true);
    // Long particle tracks can extend several player heights above the model.
    if(box.max.y>78) box.max.y=40;
    const size=box.getSize(new T.Vector3());
    span=Math.max(42,Math.min(220,Math.max(size.y*1.29,size.x*height/width*1.24)));
    mount.position.x-=box.getCenter(new T.Vector3()).x;
    mount.position.y-=box.getCenter(new T.Vector3()).y;
    dirty=true;
  }
  function dress() {
    if(player) {
      for(const entry of equipped.values()) mount.add(entry.model.root);
      dispose(player.root);
    }
    player=avatar(skin,slim);
    mount.add(player.root);
    pose=null;
    for(const entry of equipped.values()) {
      if(entry.item.kind==='emote') {
        pose=entry.model.bind(player);
        continue;
      }
      const part=({hat:'head',glasses:'head',cape:'body',backpack:'body',wings:'body',
        shoulder:'body',left_hand:'leftArm',right_hand:'rightArm'})[entry.item.slot];
      if(part) {
        const node=player.bones.get(part);
        const anchor=new T.Group();
        anchor.position.copy(node.position).negate();
        node.add(anchor);
        anchor.add(entry.model.root);
      }
    }
    fit();
  }
  dress();
  const resize=new ResizeObserver(()=>{
    width=canvas.clientWidth; height=canvas.clientHeight;
    if(!width || !height) return;
    renderer.setPixelRatio(Math.min(2,Math.max(1.6,window.devicePixelRatio || 1)));
    renderer.setSize(width,height,false);
    fit();
  });
  resize.observe(canvas);
  function face(back) {yaw=back?Math.PI-.3:-.3;pitch=.08;dirty=true}
  function scale(amount) {zoom=T.MathUtils.clamp(zoom*amount,.5,2.7);dirty=true}
  function turn(dx,dy) {yaw+=dx;pitch=T.MathUtils.clamp(pitch+dy,-1.15,1.15);dirty=true}
  let drag;
  canvas.onpointerdown=e=>{
    canvas.setPointerCapture(e.pointerId);
    drag=e;
  };
  canvas.onlostpointercapture=()=>{drag=null};
  canvas.onpointermove=e=>{
    if(!drag || drag.pointerId!==e.pointerId) return;
    turn((e.clientX-drag.clientX)*.013,(e.clientY-drag.clientY)*.009);
    drag=e;
  };
  canvas.onkeydown=e=>{
    const action={ArrowLeft:()=>turn(-.2,0),ArrowRight:()=>turn(.2,0),ArrowUp:()=>turn(0,-.16),
      ArrowDown:()=>turn(0,.16),'+':()=>scale(1.15),'-':()=>scale(1/1.15)}[e.key];
    if(action){e.preventDefault();action()}
  };
  function render(now) {
    requestAnimationFrame(render);
    if(!width || !height || (!dirty && (paused || !equipped.size || now-previous<25))) return;
    if(!paused) time+=Math.min(.08,(now-previous)/1000);
    previous=now;
    dirty=false;
    for(const entry of equipped.values()) {
      const elapsed=time-entry.start;
      entry.model.tick(elapsed);
      if(entry.item.kind==='emote') pose?.(elapsed);
    }
    stage.rotation.set(pitch,yaw,0,'XYZ');
    project(camera,width,height,span/zoom);
    renderer.render(scene,camera);
  }
  requestAnimationFrame(render);
  function remove(slot) {
    const old=equipped.get(slot);
    if(old) {dispose(old.model.root);equipped.delete(slot)}
  }
  return {
    equipped,face,scale,
    get paused(){return paused},
    toggle(){paused=!paused;dirty=true},
    setSkin(next){skin=next?.image || mannequin();slim=next?.slim || false;dress()},
    wear(item,model){
      remove(item.slot);
      equipped.set(item.slot,{item,model,start:time});
      mount.add(model.root);
      zoom=1;dress();face(rear(item.kind));
    },
    drop(slot){remove(slot);dress()},
    clear(){for(const key of equipped.keys()) remove(key);zoom=1;dress();face(false)}
  };
}

// A second small WebGL context is shared across all catalog cards. Only stills remain.
let studio;
export async function thumbnail(item,target,signal) {
  if(!studio) {
    studio=setup(document.createElement('canvas'));
    studio.renderer.setSize(230,180,false);
  }
  const {scene,camera,renderer}=studio;
  const model=await load(item,signal);
  let dummy;
  try {
    if(signal.aborted) return;
    const turn=new T.Group();
    scene.add(turn);turn.add(model.root);
    model.tick(.6);
    if(item.kind==='emote') {
      dummy=avatar(mannequin());
      model.bind(dummy)(.6);
      turn.add(dummy.root);
    }
    turn.rotation.set(.16,rear(item.kind)?Math.PI-.35:-.36,0);
    const bounds=new T.Box3().setFromObject(turn,true);
    if(item.kind==='shoulder' && bounds.max.y>78) bounds.max.y=40;
    const size=bounds.getSize(new T.Vector3());
    turn.position.copy(bounds.getCenter(new T.Vector3())).negate();
    project(camera,230,180,Math.max(1,size.x*180/230,size.y)*1.18);
    renderer.render(scene,camera);
    target.width=230;target.height=180;
    target.getContext('2d').drawImage(renderer.domElement,0,0);
    turn.removeFromParent();
  } finally {
    if(dummy) dispose(dummy.root);
    dispose(model.root);
  }
}

