import type {Recognizer} from './speechInput';
type Message={id:string;event:string;value:string};
type Port={postMessage(data:string):void;onmessage:((event:{data:string})=>void)|null};
let attached:Port|undefined;
let counter=0;
const handlers=new Map<string,(m:Message)=>void>();
function getPort(){const p=(window as unknown as {ScamSpeech?:Port}).ScamSpeech;if(!p)return undefined;if(attached!==p){attached=p;p.onmessage=e=>{try{const m=JSON.parse(e.data) as Message;handlers.get(m.id)?.(m);}catch{/* Invalid native message. */}};}return p;}
export function hasNativeSpeech(){return !!getPort();}
function next(){return 'speech-'+Date.now()+'-'+(++counter);}
function send(op:string,id:string,data:Record<string,unknown>={}){getPort()?.postMessage(JSON.stringify({op,id,...data}));}
export function androidRecognizer():Recognizer{
 const id=next();
 const r:Recognizer={lang:'pt-BR',interimResults:true,continuous:false,onstart:null,onend:null,onerror:null,onresult:null,
 start(){handlers.set(id,m=>{if(m.event==='start')r.onstart?.();else if(m.event==='partial'||m.event==='result')r.onresult?.({resultIndex:0,results:[{isFinal:m.event==='result',0:{transcript:m.value}}]});else if(m.event==='error'){handlers.delete(id);r.onerror?.({error:m.value});}else if(m.event==='end'){handlers.delete(id);r.onend?.();}});send('recognize',id,{lang:r.lang});},
 stop(){send('stopRecognition',id);},abort(){handlers.delete(id);send('cancelRecognition',id);}};
 return r;
}
export function androidSpeak(text:string,lang:string,rate:number,pitch:number,callbacks:{start():void;range?():void;end():void;error(message:string):void}){
 const id=next();let ended=false;
 handlers.set(id,m=>{if(ended)return;if(m.event==='speechStart')callbacks.start();else if(m.event==='speechRange')callbacks.range?.();else if(m.event==='speechEnd'||m.event==='speechError'){ended=true;handlers.delete(id);if(m.event==='speechError')callbacks.error(m.value);else callbacks.end();}});
 send('speak',id,{text,lang,rate,pitch});
 return ()=>{ended=true;handlers.delete(id);send('stopSpeech',id);};
}
