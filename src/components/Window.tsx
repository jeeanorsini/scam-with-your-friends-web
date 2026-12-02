import {t} from '../i18n';
import {useLayoutEffect,useRef,useState,type CSSProperties,type PointerEvent as ReactPointerEvent,type ReactNode} from 'react';
import {Icon} from './Icon';
import {TOUCH_QUERY} from './TouchControls';

type Rect={x:number;y:number;w:number;h:number};
type Area={left:number;top:number;right:number;bottom:number};
type Props={id:string;title:string;icon:string;color:string;children:ReactNode;onClose:()=>void;onMinimize:()=>void;onFocus:()=>void;z:number;initial:{x:number;y:number;w:number;h?:number};className?:string;minimized?:boolean};
const clamp=(n:number,lo:number,hi:number)=>Math.max(lo,Math.min(hi,n));
function fit(rect:Rect,area:Area,id:string):Rect{
 const aw=Math.max(1,area.right-area.left),ah=Math.max(1,area.bottom-area.top);
 const w=clamp(rect.w,Math.min(aw,id==='phone'?360:280),aw),h=clamp(rect.h,Math.min(ah,id==='phone'?216:160),ah);
 return {x:clamp(rect.x,area.left,area.right-w),y:clamp(rect.y,area.top,area.bottom-h),w,h};
}
function normalMobile(area:Area,id:string,initial:Props['initial']):Rect{
 const aw=area.right-area.left,ah=area.bottom-area.top;
 const w=id==='phone'?aw*.69:Math.max(aw*.51,Math.min(initial.w,aw*.76));
 const h=ah*.85;
 return fit({x:area.left+(aw-w)*.23,y:area.top+(ah-h)*.40,w,h},area,id);
}
export function Window({id,title,icon,color,children,onClose,onMinimize,onFocus,z,initial,className='',minimized=false}:Props){
 const host=useRef<HTMLElement>(null);
 const initialRef=useRef(initial);
 const [mobile,setMobile]=useState(()=>window.matchMedia(TOUCH_QUERY).matches);
 const [area,setArea]=useState<Area>({left:5,top:42,right:Math.max(6,window.innerWidth-5),bottom:Math.max(43,window.innerHeight-55)});
 const [rect,setRect]=useState<Rect|null>(null);
 const [desktopRect,setDesktopRect]=useState<{x:number;y:number;w:number;h?:number}>(initial);
 const [max,setMax]=useState(false);
 const drag=useRef<{id:number;mode:'move'|'resize';x:number;y:number;rect:Rect}|null>(null);
 useLayoutEffect(()=>{
  const node=host.current,parent=node?.parentElement;if(!node||!parent)return;
  const query=window.matchMedia(TOUCH_QUERY);
  const measure=()=>{
   setMobile(query.matches);
   if(!parent.clientWidth||!parent.clientHeight)return;
   const top=parent.querySelector<HTMLElement>(':scope > .desktop-top')?.offsetHeight||38;
   const bar=parent.querySelector<HTMLElement>(':scope > .taskbar')?.offsetHeight||51;
   setArea({left:5,top:top+4,right:Math.max(6,parent.clientWidth-5),bottom:Math.max(top+5,parent.clientHeight-bar-4)});
  };
  const observer=new ResizeObserver(measure);observer.observe(parent);
  const top=parent.querySelector(':scope > .desktop-top'),bar=parent.querySelector(':scope > .taskbar');if(top)observer.observe(top);if(bar)observer.observe(bar);
  query.addEventListener('change',measure);measure();
  return()=>{observer.disconnect();query.removeEventListener('change',measure);};
 },[]);
 const normal=fit(rect||normalMobile(area,id,initialRef.current),area,id);
 const shown=max?{x:area.left,y:area.top,w:area.right-area.left,h:area.bottom-area.top}:normal;
 const toggleMax=()=>{drag.current=null;setMax(v=>!v);};
 const begin=(e:ReactPointerEvent<HTMLElement>,mode:'move'|'resize')=>{
  if(max||e.button!==0||drag.current||(mode==='move'&&(e.target as HTMLElement).closest('button')))return;
  const node=host.current,parent=node?.parentElement;if(!node||!parent)return;
  e.preventDefault();e.currentTarget.setPointerCapture(e.pointerId);
  const r=mobile?normal:{x:node.offsetLeft,y:node.offsetTop,w:node.offsetWidth,h:node.offsetHeight};
  drag.current={id:e.pointerId,mode,x:e.clientX,y:e.clientY,rect:r};
 };
 const move=(e:ReactPointerEvent<HTMLElement>)=>{
  const d=drag.current;if(!d||d.id!==e.pointerId)return;
  const dx=e.clientX-d.x,dy=e.clientY-d.y;
  if(mobile){
   if(d.mode==='move')setRect(fit({...d.rect,x:d.rect.x+dx,y:d.rect.y+dy},area,id));
   else {
    const right=Math.max(1,area.right-d.rect.x),bottom=Math.max(1,area.bottom-d.rect.y);
    setRect({...d.rect,w:clamp(d.rect.w+dx,Math.min(right,id==='phone'?360:280),right),h:clamp(d.rect.h+dy,Math.min(bottom,id==='phone'?216:160),bottom)});
   }
  }else{
   const parent=host.current?.parentElement;if(!parent)return;
   if(d.mode==='move')setDesktopRect(v=>({...v,x:clamp(d.rect.x+dx,0,Math.max(0,parent.clientWidth-d.rect.w)),y:clamp(d.rect.y+dy,0,Math.max(0,parent.clientHeight-d.rect.h-77))}));
   else setDesktopRect({...d.rect,w:clamp(d.rect.w+dx,275,Math.max(275,parent.clientWidth-d.rect.x)),h:clamp(d.rect.h+dy,140,Math.max(140,parent.clientHeight-d.rect.y-77))});
  }
 };
 const end=(e:ReactPointerEvent<HTMLElement>)=>{if(drag.current?.id===e.pointerId)drag.current=null;};
 const pos=mobile?shown:desktopRect;
 const style={left:pos.x,top:pos.y,width:pos.w,height:pos.h,zIndex:z,'--win-x':shown.x+'px','--win-y':shown.y+'px','--win-w':shown.w+'px','--win-h':shown.h+'px'} as CSSProperties;
 return <section ref={host} className={`os-window ${className} ${max?'maximized':''}`} style={style} hidden={minimized} aria-label={t(title)} data-window={id} onPointerDown={onFocus}>
  <header className="window-title" onPointerDown={e=>begin(e,'move')} onPointerMove={move} onPointerUp={end} onPointerCancel={end} onLostPointerCapture={end} onDoubleClick={e=>{if(!(e.target as HTMLElement).closest('button'))toggleMax();}}>
   <span className="tiny-icon" style={{background:color}}><Icon name={icon} size={14}/></span><span className="window-title-text">{t(title)}</span><div className="window-controls"><button onClick={onMinimize} aria-label={t(`最小化 ${title}`)}><Icon name="minus" size={15}/></button><button onClick={toggleMax} aria-label={max?'Restaurar tamanho':t(`最大化 ${title}`)} title={max?'Restaurar tamanho':'Maximizar'}><Icon name="square" size={12}/></button><button onClick={onClose} aria-label={t(`关闭 ${title}`)} className="window-close"><Icon name="close" size={18}/></button></div>
  </header><div className="window-body">{children}</div>
  {!max&&<div className="window-resize-handle" role="separator" aria-label="Redimensionar janela" onPointerDown={e=>begin(e,'resize')} onPointerMove={move} onPointerUp={end} onPointerCancel={end} onLostPointerCapture={end}/>}
 </section>;
}
