import { File } from 'expo-file-system';
import { createVideoPlayer, type VideoThumbnail } from 'expo-video';

export type MomentThumbnail = { source:string|VideoThumbnail; release?:()=>void };

export async function makeMomentThumbnail(uri:string):Promise<MomentThumbnail|undefined> {
  try {
    const {getThumbnailAsync}=await import('expo-video-thumbnails');
    const frame=await getThumbnailAsync(uri,{time:250,quality:0.65});
    return {
      source:frame.uri,
      release:()=>{
        try { const file=new File(frame.uri); if(file.exists) file.delete(); }
        catch { /* The thumbnail lives in the system cache. */ }
      },
    };
  } catch {
    // Older runtimes and unsupported seeks can still expose the initial frame.
    let player:ReturnType<typeof createVideoPlayer>|undefined;
    try {
      player=createVideoPlayer(null);
      await player.replaceAsync(uri);
      const [frame]=await player.generateThumbnailsAsync(0,{maxWidth:320,maxHeight:400});
      return frame ? {source:frame} : undefined;
    } catch { return undefined; }
    finally { player?.release(); }
  }
}
