const key = (scope:string) => 'momento.supabase.' + scope;
export async function readDevice(scope:string) { return localStorage.getItem(key(scope)); }
export async function writeDevice(scope:string,value:string) { localStorage.setItem(key(scope),value); }

const playable = new Map<string,string>();
export async function offlineClip(key:string):Promise<string|undefined> {
  const prior=playable.get(key);
  if (prior) return prior;
  if (!globalThis.caches) return undefined;
  try {
    const cache=await caches.open('momento-private-room-media-v1');
    const request=new Request(new URL('/__momento_media/'+encodeURIComponent(key),location.origin));
    const hit=await cache.match(request);
    if (!hit) return undefined;
    const uri=URL.createObjectURL(await hit.blob());
    playable.set(key,uri);
    return uri;
  } catch { return undefined; }
}
export async function cachedClip(key:string, signedUrl:()=>Promise<string>) {
  const prior=playable.get(key);
  if (prior) return prior;
  if (!globalThis.caches) return signedUrl();
  try {
    const cache=await caches.open('momento-private-room-media-v1');
    const request=new Request(new URL('/__momento_media/'+encodeURIComponent(key),location.origin));
    let response=await cache.match(request);
    if (!response) {
      response=await fetch(await signedUrl());
      if (!response.ok) throw new Error('Video unavailable');
      await cache.put(request,response.clone());
    }
    const uri=URL.createObjectURL(await response.blob());
    playable.set(key,uri);
    return uri;
  } catch { return signedUrl(); }
}
export async function uploadClip(sourceUri:string, url:string, headers:Record<string,string>) {
  const source=await fetch(sourceUri);
  if (!source.ok) throw new Error('Исходное видео недоступно.');
  const body=await source.blob();
  if (body.size>52428800) throw new Error('Видео больше 50 МБ.');
  return fetch(url,{method:'POST',headers,body});
}
