import type { VideoThumbnail } from 'expo-video';

export type MomentThumbnail = { source:string|VideoThumbnail; release?:()=>void };
export async function makeMomentThumbnail(_uri:string):Promise<MomentThumbnail|undefined> {
  return undefined;
}
