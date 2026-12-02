package com.jeanorsini.scamweb;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.speech.*;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.webkit.WebView;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import androidx.webkit.JavaScriptReplyProxy;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

final class GameSpeech {
    static final int MIC_PERMISSION=41;
    private final Activity activity;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean ready, closed, requestingPermission, ttsFailed;
    private Job recognition, speaking, pending;
    private static final class Job {
        final String id,lang,text; final float rate,pitch; final JavaScriptReplyProxy proxy;
        Job(JSONObject j,JavaScriptReplyProxy p) { id=j.optString("id");lang=j.optString("lang","pt-BR");text=j.optString("text");rate=(float)Math.max(.55,Math.min(1.6,j.optDouble("rate",1)));pitch=(float)Math.max(.55,Math.min(1.6,j.optDouble("pitch",1)));proxy=p; }
        void emit(String event,String value) { try { JSONObject r=new JSONObject();r.put("id",id);r.put("event",event);r.put("value",value);proxy.postMessage(r.toString()); } catch(Exception ignored){} }
    }
    GameSpeech(Activity a) { activity=a; warmup(); }
    void attach(WebView web,String home) {
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER))return;
        Uri u=Uri.parse(home);
        String origin=u.getScheme()+"://"+u.getHost();
        WebViewCompat.addWebMessageListener(web,"ScamSpeech",Collections.singleton(origin),(view,message,sourceOrigin,isMainFrame,proxy)->{
            if(!isMainFrame||!origin.equals(sourceOrigin.getScheme()+"://"+sourceOrigin.getHost())||(sourceOrigin.getPort()!=-1&&sourceOrigin.getPort()!=443)||closed||activity.isFinishing())return;
            try {
                String data=message.getData(); if(data==null||data.length()>6000)return;
                JSONObject j=new JSONObject(data); Job job=new Job(j,proxy); if(job.id.length()>100||job.id.isEmpty())return;
                switch(j.optString("op")){
                    case "recognize": if(activity.hasWindowFocus())requestRecognition(job);else job.emit("error","not-allowed");break;
                    case "stopRecognition": if(recognition!=null&&recognition.id.equals(job.id)&&recognizer!=null)recognizer.stopListening();break;
                    case "cancelRecognition": if(recognition!=null&&recognition.id.equals(job.id))cancelRecognition();break;
                    case "speak": speak(job);break;
                    case "stopSpeech": if(speaking!=null&&speaking.id.equals(job.id))stopSpeech();break;
                }
            }catch(Exception ignored){}
        });
    }
    private void requestRecognition(Job job){
        cancelRecognition();stopSpeech();recognition=job;
        if(activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestingPermission=true;activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC_PERMISSION);return;}
        begin(job);
    }
    void permissionResult(int[] g){requestingPermission=false;Job j=recognition;if(j==null)return;if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)begin(j);else fail(j,"not-allowed");}
    private void begin(Job j){
        if(recognition!=j||closed)return;
        if(!SpeechRecognizer.isRecognitionAvailable(activity)){fail(j,"unsupported");return;}
        try {
            recognizer=SpeechRecognizer.createSpeechRecognizer(activity);
            recognizer.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){if(recognition==j)j.emit("start","");}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float rms){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){}
                public void onError(int e){if(recognition==j)fail(j,e==SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS?"not-allowed":e==SpeechRecognizer.ERROR_NO_MATCH||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT?"no-speech":e==SpeechRecognizer.ERROR_NETWORK||e==SpeechRecognizer.ERROR_NETWORK_TIMEOUT?"network":e==SpeechRecognizer.ERROR_AUDIO?"audio-capture":"service-not-allowed");}
                public void onResults(Bundle b){if(recognition!=j)return;String value=first(b);recognition=null;destroyRecognizer();if(value.isEmpty())j.emit("error","no-speech");else j.emit("result",value);j.emit("end","");}
                public void onPartialResults(Bundle b){if(recognition==j)j.emit("partial",first(b));}
                public void onEvent(int a,Bundle b){}
            });
            Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,j.lang);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1);
            recognizer.startListening(i);
        } catch(Exception e){fail(j,"service-not-allowed");}
    }
    private String first(Bundle b){ArrayList<String> a=b==null?null:b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);return a==null||a.isEmpty()?"":a.get(0);}
    private void fail(Job j,String code){recognition=null;destroyRecognizer();j.emit("error",code);j.emit("end","");}
    private void destroyRecognizer(){SpeechRecognizer old=recognizer;recognizer=null;if(old!=null){try{old.cancel();old.destroy();}catch(Exception ignored){}}}
    private void cancelRecognition(){recognition=null;destroyRecognizer();}
    private void speak(Job j){
        if(j.text.trim().isEmpty()||j.text.length()>2000)return;
        if(ttsFailed){j.emit("speechError","Habilite a síntese de voz do Android e reabra o jogo.");return;}
        stopSpeech();speaking=j;
        if(ready)play(j);else {pending=j;warmup();}
    }
    private void warmup(){
        if(tts!=null||closed||ttsFailed)return;
        try{
            tts=new TextToSpeech(activity,status->activity.runOnUiThread(()->{
                if(closed||tts==null)return;
                ready=status==TextToSpeech.SUCCESS;ttsFailed=!ready;
                if(ready){
                    tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
                    tts.setLanguage(Locale.forLanguageTag("pt-BR"));
                    tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                        public void onStart(String id){emitSpeech(id,"speechStart","");}
                        public void onRangeStart(String id,int start,int end,int frame){emitSpeech(id,"speechRange",Integer.toString(start));}
                        public void onDone(String id){emitSpeech(id,"speechEnd","");}
                        public void onError(String id){emitSpeech(id,"speechError","Não foi possível reproduzir a voz.");}
                    });
                }
                Job next=pending;pending=null;if(next!=null&&speaking==next){if(ready)play(next);else{next.emit("speechError","Instale ou habilite a síntese de voz do Android.");speaking=null;}}
            }));
        }catch(Exception e){ttsFailed=true;Job next=pending;pending=null;if(next!=null){next.emit("speechError","Não foi possível iniciar a voz do Android.");speaking=null;}}
    }
    private void play(Job j){
        try{
            int language=tts.setLanguage(Locale.forLanguageTag(j.lang));
            if(language==TextToSpeech.LANG_MISSING_DATA||language==TextToSpeech.LANG_NOT_SUPPORTED){j.emit("speechError","A voz deste idioma não está instalada no Android.");speaking=null;return;}
            tts.setSpeechRate(j.rate);tts.setPitch(j.pitch);
            if(tts.speak(j.text,TextToSpeech.QUEUE_FLUSH,null,j.id)==TextToSpeech.ERROR){j.emit("speechError","Falha na síntese de voz.");speaking=null;}
        }catch(Exception e){j.emit("speechError","Falha na síntese de voz.");speaking=null;}
    }
    private void emitSpeech(String id,String event,String value){activity.runOnUiThread(()->{Job j=speaking;if(j!=null&&j.id.equals(id)){if(event.equals("speechEnd")||event.equals("speechError"))speaking=null;j.emit(event,value);}});}
    private void stopSpeech(){pending=null;speaking=null;if(tts!=null)try{tts.stop();}catch(Exception ignored){}}
    void pause(){if(!requestingPermission)cancelAll();else stopSpeech();}
    void cancelAll(){Job r=recognition;Job s=speaking;cancelRecognition();stopSpeech();if(r!=null)r.emit("end","");if(s!=null)s.emit("speechEnd","");}
    void close(){closed=true;cancelAll();if(tts!=null){tts.shutdown();tts=null;}}
}
