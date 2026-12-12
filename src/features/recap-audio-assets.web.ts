import { Asset } from 'expo-asset';
import { recapTracks } from './recap-audio';

const loops=new Map<number,Promise<Blob>>();

export function recapAudioBlob(id:number):Promise<Blob> {
  const prior=loops.get(id);
  if (prior) return prior;
  const task=(async()=>{
    const asset=Asset.fromModule(id);
    const response=await fetch(asset.uri);
    if (!response.ok) throw new Error('Не удалось загрузить дорожку.');
    return response.blob();
  })().catch(error=>{loops.delete(id);throw error;});
  loops.set(id,task);
  return task;
}

export async function openRecapAudio(asset:number) {
  const source=URL.createObjectURL(await recapAudioBlob(asset));
  return {source,release:()=>URL.revokeObjectURL(source)};
}

export function preloadRecapAudio() {
  for (const track of Object.values(recapTracks)) {
    if (track.asset!==null) void recapAudioBlob(track.asset).catch(()=>undefined);
  }
}
