import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';

const source=fs.readFileSync(new URL('../src/main/java/com/saymuc/spotifymod/client/YouTubeRoomPlayer.java',import.meta.url),'utf8');
const js=source.match(/<script>\s*([\s\S]*?)<\/script>/)[1];
let focused=true, visibility='visible', snapshot=null, networkError=false, clock=10000;
const actions=[], events={}, button={}, status={};
let at=0, playing=2;
const fake={
    pauseVideo(){actions.push('pause');playing=2;},
    playVideo(){actions.push('play');playing=1;},
    setVolume(v){actions.push(['volume',v]);},
    loadVideoById(v){actions.push(['load',v.videoId,v.startSeconds]);at=v.startSeconds;playing=1;},
    cueVideoById(v){actions.push(['cue',v.videoId,v.startSeconds]);at=v.startSeconds;playing=5;},
    seekTo(v){actions.push(['seek',v]);at=v;},
    getCurrentTime(){return at;},
    getPlayerState(){return playing;}
};
const context=vm.createContext({
    document:{getElementById:id=>id==='enable'?button:status,get visibilityState(){return visibility;},hasFocus:()=>focused,addEventListener:(n,cb)=>{events[n]=cb;}},
    window:{addEventListener:(n,cb)=>{events[n]=cb;}},
    location:{origin:'http://127.0.0.1:8080',pathname:'/fixture'},
    performance:{now:()=>clock},AbortSignal, setInterval:()=>{},fetch:async()=>{if(networkError)throw Error('offline');return {ok:true,json:async()=>snapshot};},
    YT:{Player:class{constructor(id,opts){events.ready=opts.events.onReady;events.error=opts.events.onError;events.blocked=opts.events.onAutoplayBlocked;return fake;}},PlayerState:{PAUSED:2,CUED:5}}
});
vm.runInContext(js,context);
vm.runInContext('onYouTubeIframeAPIReady()',context);events.ready();
const poll=()=>vm.runInContext('poll()',context);
const tick=()=>new Promise(r=>setImmediate(r));
snapshot={videoId:'RightTrack1',positionMs:42000,playing:true,volume:35,sequence:1};
await poll();assert(!actions.some(a=>Array.isArray(a)&&a[0]==='load'),'No playback before explicit activation');
button.onclick();await tick();assert.deepEqual(actions.at(-1),['load','RightTrack1',42]);
snapshot={...snapshot,positionMs:60000,playing:false,sequence:2};clock+=3000;
await poll();assert(actions.some(a=>Array.isArray(a)&&a[0]==='seek'&&a[1]===60));assert.equal(actions.at(-1),'pause');
snapshot={...snapshot,playing:true,sequence:3};clock+=3000;await poll();assert.equal(actions.at(-1),'play');
focused=false;events.blur();assert.equal(actions.at(-1),'pause');
await poll();assert.equal(actions.at(-1),'pause');focused=true;
visibility='hidden';events.visibilitychange();await poll();assert.equal(actions.at(-1),'pause');
visibility='visible';snapshot={...snapshot,videoId:'SecondTrack',positionMs:0,sequence:4};await poll();assert.deepEqual(actions.at(-1),['load','SecondTrack',0]);
events.error();assert.equal(actions.at(-1),'pause');await poll();assert.equal(actions.at(-1),'pause');
snapshot=null;await poll();assert.equal(actions.at(-1),'pause');
networkError=true;await poll();assert.equal(actions.at(-1),'pause');
console.log('PASS: official-player fixture: explicit start, pause, seek, volume, track change, error, hidden, disconnect');
