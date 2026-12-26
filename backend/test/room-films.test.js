import test from 'node:test';
import assert from 'node:assert/strict';
import {validateRoomFilmInput,saveRoomFilm} from '../src/room-films.js';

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

test('stale shared-film revision is rejected before any clips are replaced', async () => {
 const queries=[];
 const client={query:async(sql)=>{
  queries.push(sql);
  if(sql==='BEGIN'||sql==='ROLLBACK') return {rows:[],rowCount:0};
  if(sql.includes('SELECT id FROM spaces WHERE')) return {rows:[{id:'cccccccc-cccc-4ccc-8ccc-cccccccccccc'}],rowCount:1};
  if(sql.includes('JOIN space_members')) return {rows:[{ok:1}],rowCount:1};
  if(sql.includes('SELECT id,revision FROM room_film_projects')) return {rows:[{id:'dddddddd-dddd-4ddd-8ddd-dddddddddddd',revision:7}],rowCount:1};
  throw new Error('Unexpected query after stale revision was detected: '+sql);
 },release(){}};
 const result=await saveRoomFilm({connect:async()=>client},'eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee',
  'cccccccc-cccc-4ccc-8ccc-cccccccccccc',{...base,expectedRevision:6});
 assert.deepEqual(result,{error:'FILM_REVISION_CONFLICT',currentRevision:7});
 assert.equal(queries.at(-1),'ROLLBACK');
 assert.equal(queries.some(sql=>sql.includes('DELETE FROM room_film_clips')),false);
});
