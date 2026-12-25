import test from 'node:test';
import assert from 'node:assert/strict';
import {validateRoomFilmInput} from '../src/room-films.js';

const MOMENT='aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const TRACK='bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const base={title:'Фильм комнаты',style:'CINEMATIC',musicMode:'AUTO',expectedRevision:0,clips:[
 {momentId:MOMENT,position:0,trimStartMs:0,trimEndMs:2000,transitionAfter:'CUT'}
]};

test('accepts a valid film project with bounded clip edits',()=>{
 const result=validateRoomFilmInput(base);
 assert.equal(result.error,undefined);
 assert.deepEqual(result.value.clips[0],{momentId:MOMENT,position:0,trackIndex:0,trimStartMs:0,trimEndMs:2000,transitionAfter:'CUT'});
});

test('rejects invalid styles, revisions, music references and clip trims',()=>{
 for(const body of [
  {...base,style:'UNLICENSED'},
  {...base,expectedRevision:-1},
  {...base,musicMode:'TRACK',musicTrackId:null},
  {...base,musicMode:'NONE',musicTrackId:TRACK},
  {...base,clips:[{...base.clips[0],trimEndMs:0}]},
  {...base,clips:[{...base.clips[0],trackIndex:4}]},
  {...base,clips:[{...base.clips[0],transitionAfter:'FADE_TO_BLACK'}]},
  {...base,clips:[...base.clips,{...base.clips[0],position:1}]},
  {...base,clips:[{...base.clips[0],position:300}]},
  {...base,clips:Array.from({length:301},(_,i)=>({momentId:'aaaaaaaa-aaaa-4aaa-8aaa-'+String(i).padStart(12,'0'),position:i,trimStartMs:0,trimEndMs:2000}))}
 ]) assert.ok(validateRoomFilmInput(body).error,JSON.stringify(body));
});

test('supports explicit licensed track selection only with a valid UUID',()=>{
 const result=validateRoomFilmInput({...base,musicMode:'TRACK',musicTrackId:TRACK});
 assert.equal(result.error,undefined);
 assert.equal(result.value.musicTrackId,TRACK);
});
