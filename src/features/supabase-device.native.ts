import * as SecureStore from 'expo-secure-store';
import { Directory, File, Paths } from 'expo-file-system';
import { fetch } from 'expo/fetch';

const key=(scope:string)=>'momento.supabase.'+scope;
export const readDevice=(scope:string)=>SecureStore.getItemAsync(key(scope));
export const writeDevice=(scope:string,value:string)=>SecureStore.setItemAsync(key(scope),value);

export async function offlineClip(key:string):Promise<string|undefined> {
  const file=new File(Paths.cache,'room-media',key.replace(/[^a-zA-Z0-9._-]/g,'_'));
  return file.exists && file.size>0 ? file.uri : undefined;
}

export async function cachedClip(key:string,signedUrl:()=>Promise<string>) {
  const dir=new Directory(Paths.cache,'room-media');
  try {
    dir.create({idempotent:true,intermediates:true});
    const file=new File(dir,key.replace(/[^a-zA-Z0-9._-]/g,'_'));
    if (file.exists && file.size>0) return file.uri;
    if (file.exists) file.delete();
    const temp=new File(dir,file.name+'.part');
    try {
      if (temp.exists) temp.delete();
      await File.downloadFileAsync(await signedUrl(),temp);
      temp.move(file);
      return file.uri;
    } catch (error) {
      if (temp.exists) temp.delete();
      throw error;
    }
  } catch { return signedUrl(); }
}

export async function uploadClip(sourceUri:string,url:string,headers:Record<string,string>) {
  const file=new File(sourceUri);
  if (!file.exists || !file.size) throw new Error('Исходное видео недоступно.');
  if (file.size>52428800) throw new Error('Видео больше 50 МБ.');
  return fetch(url,{method:'POST',headers,body:file});
}
