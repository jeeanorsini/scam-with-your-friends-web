import {useEffect,useRef,useState,type PointerEvent as ReactPointerEvent} from 'react';
import {t,getLocale} from '../i18n';

export const TOUCH_QUERY='(pointer: coarse), (any-pointer: coarse), (max-height: 600px) and (max-width: 1200px)';
type Props={enabled:boolean;onMove:(forward:number,side:number)=>void;onSprint:(on:boolean)=>void;onJump:()=>void;onCamera:()=>void;onAction:(type:'interact'|'throw'|'drop'|'wave')=>void;onPhoto?:()=>void};

export function TouchControls({enabled,onMove,onSprint,onJump,onCamera,onAction,onPhoto}:Props){
 const [knob,setKnob]=useState({x:0,y:0});
 const [running,setRunning]=useState(false);
 const pointer=useRef<number|null>(null);
 const sprint=useRef<number|null>(null);
 const latest=useRef({onMove,onSprint}); latest.current={onMove,onSprint};
 const portuguese=getLocale()==='pt';
 const reset=()=>{pointer.current=null;sprint.current=null;setKnob({x:0,y:0});setRunning(false);latest.current.onMove(0,0);latest.current.onSprint(false);};
 useEffect(()=>{if(!enabled)reset();},[enabled]);
 useEffect(()=>{const cancel=()=>reset();window.addEventListener('blur',cancel);document.addEventListener('visibilitychange',cancel);return()=>{window.removeEventListener('blur',cancel);document.removeEventListener('visibilitychange',cancel);latest.current.onMove(0,0);latest.current.onSprint(false);};},[]);
 const move=(e:ReactPointerEvent<HTMLDivElement>)=>{
   if(pointer.current!==e.pointerId||!enabled)return;
   const rect=e.currentTarget.getBoundingClientRect(),radius=rect.width*.34;
   let x=(e.clientX-rect.left-rect.width/2)/radius,y=(e.clientY-rect.top-rect.height/2)/radius;
   const len=Math.hypot(x,y);if(len>1){x/=len;y/=len;}if(len<.12){x=0;y=0;}
   setKnob({x:x*radius,y:y*radius});onMove(-y,x);
 };
 const release=(e:ReactPointerEvent<HTMLDivElement>)=>{if(pointer.current!==e.pointerId)return;pointer.current=null;setKnob({x:0,y:0});onMove(0,0);};
 const endSprint=(e:ReactPointerEvent<HTMLButtonElement>)=>{if(sprint.current!==e.pointerId)return;sprint.current=null;setRunning(false);onSprint(false);};
 return <div className="mobile-controls" aria-hidden={!enabled}>
   <div className="mobile-stick-wrap"><div className="mobile-stick" role="group" aria-label={portuguese?'Joystick de movimento':'Movement joystick'} onPointerDown={e=>{if(!enabled||pointer.current!==null)return;e.preventDefault();pointer.current=e.pointerId;e.currentTarget.setPointerCapture(e.pointerId);move(e);}} onPointerMove={move} onPointerUp={release} onPointerCancel={release} onLostPointerCapture={release}><span className="stick-up">▲</span><span className="stick-left">◀</span><span className="stick-right">▶</span><span className="stick-down">▼</span><span className="stick-knob" style={{transform:'translate(-50%,-50%) translate('+knob.x+'px,'+knob.y+'px)'}}/></div><span>{portuguese?'MOVER':'MOVE'}</span></div>
   <div className="mobile-actions">
    <button disabled={!enabled} className={running?'is-running':''} onPointerDown={e=>{if(sprint.current!==null)return;e.preventDefault();sprint.current=e.pointerId;e.currentTarget.setPointerCapture(e.pointerId);setRunning(true);onSprint(true);}} onPointerUp={endSprint} onPointerCancel={endSprint} onLostPointerCapture={endSprint}><b>»</b>{portuguese?'Correr':'Sprint'}</button>
    <button disabled={!enabled} onClick={onJump}><b>↑</b>{portuguese?'Pular':'Jump'}</button>
    <button disabled={!enabled} onClick={onCamera}><b>◎</b>{portuguese?'Visão':'View'}</button>
    <button disabled={!enabled} onClick={()=>onAction('throw')}><b>↗</b>{t('投掷')}</button>
    <button disabled={!enabled} onClick={()=>onAction('drop')}><b>↓</b>{t('放下')}</button>
    <button disabled={!enabled} className="mobile-interact" onClick={()=>onAction('interact')}><b>✋</b>{portuguese?'Interagir':'Interact'}</button>
    {onPhoto&&<button disabled={!enabled} className="mobile-photo" onClick={onPhoto}>{portuguese?'Foto':'Photo'}</button>}
   </div>
 </div>;
}
