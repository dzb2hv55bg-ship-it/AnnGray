import { Asset } from 'expo-asset';
import { randomUUID } from 'expo-crypto';
import { Directory, File, Paths } from 'expo-file-system';
import { AppState, Platform, TurboModuleRegistry } from 'react-native';
import type { ClipExportAdapter } from './clip-export';
import { clipTimestamp } from './clip-export';
import { clipCommand, montageCommand } from './native-export-plan';
import { recapTracks } from './recap-audio';

type Kit = typeof import('@wekor/ffmpeg-kit-react-native');
const available=!!TurboModuleRegistry.get('ReactNativeFFmpeg');
const fontAsset=require('../../assets/fonts/DejaVuSansMono.ttf') as number;

function localPath(uri:string) {
  if (!uri.startsWith('file://')) throw new Error('Видеофайл пока недоступен на устройстве.');
  return decodeURIComponent(uri.slice('file://'.length));
}
async function bundleFile(assetId:number, target:File) {
  const asset=await Asset.fromModule(assetId).downloadAsync();
  if (!asset.localUri) throw new Error('Ресурс экспорта недоступен.');
  new File(asset.localUri).copy(target);
  return localPath(target.uri);
}
async function inputPath(uri:string, target:File) {
  if (uri.startsWith('file://')) {
    if (!new File(uri).exists) throw new Error('Исходное видео недоступно.');
    return localPath(uri);
  }
  if (!uri.startsWith('https://')) throw new Error('Сначала загрузи видео на устройство.');
  await File.downloadFileAsync(uri,target);
  return localPath(target.uri);
}
function command(kit:Kit,args:string[],onTime:(seconds:number)=>void) {
  return new Promise<void>((resolve,reject)=>{
    void kit.FFmpegKit.executeWithArgumentsAsync(args,session=>{
      void session.getReturnCode().then(code=>{
        if (kit.ReturnCode.isSuccess(code)) resolve();
        else reject(new Error('Не удалось обработать видео. Проверь доступность клипов и свободное место.'));
      }).catch(reject);
    },undefined,stats=>onTime(stats.getTime()/1000)).catch(reject);
  });
}
async function saveToGallery(uri:string) {
  if (Platform.OS==='android' && Number(Platform.Version)>=29) {
    // SDK 54's legacy MediaLibrary refuses writes on Android 10–12 without
    // WRITE_EXTERNAL_STORAGE. Scoped MediaStore insertion needs no read grant.
    const {requireOptionalNativeModule}=await import('expo');
    const gallery=requireOptionalNativeModule<{saveVideo(uri:string):Promise<void>}>('MomentoGallery');
    if (gallery) {await gallery.saveVideo(uri);return;}
    if (Number(Platform.Version)<33) throw new Error('Для сохранения нужна актуальная нативная сборка MOMENTO.');
  }
  const library=await import('expo-media-library');
  if (Platform.OS==='ios' || (Platform.OS==='android' && Number(Platform.Version)<29)) {
    const current=await library.getPermissionsAsync(true);
    const permission=current.granted || (current.canAskAgain && (await library.requestPermissionsAsync(true)).granted);
    if (!permission) throw new Error('Разреши добавление видео в медиатеку в настройках устройства.');
  }
  await library.saveToLibraryAsync(uri);
}
function clear(directory:Directory) {
  try { if (directory.exists) directory.delete(); }
  catch { /* OS cache cleanup can remove a leftover temporary directory. */ }
}

export const exportAdapter: ClipExportAdapter | undefined = available ? async ({sources,watermark,audio,onProgress})=>{
  if (sources.some(clip=>!clip.uri)) throw new Error('В подборке есть недоступные видео.');
  const kit=require('@wekor/ffmpeg-kit-react-native') as Kit;
  const root=new Directory(Paths.cache,'momento-exports',randomUUID());
  root.create({intermediates:true});
  const filename=`momento-${sources.length===1?'moment':'vlog'}-${new Date(sources[0].capturedAt).toISOString().slice(0,10)}.mp4`;
  const result=new File(root,filename);
  const work=new Directory(root,'work');
  const total=sources.reduce((sum,clip)=>sum+clip.duration,0);
  try {
    work.create();
    const font=watermark ? await bundleFile(fontAsset,new File(work,'font.ttf')) : undefined;
    const asset=recapTracks[audio.track].asset;
    const track=asset===null ? undefined : await bundleFile(asset,new File(work,'soundtrack.mp3'));
    const encoder=Platform.OS==='ios' ? ['-c:v','h264_videotoolbox','-allow_sw','1'] : ['-c:v','h264_mediacodec'];
    encoder.push('-b:v','2500k','-g','60');
    const videos:string[]=[];
    const sounds:string[]=[];
    let elapsed=0;
    for (const [index,clip] of sources.entries()) {
      const input=await inputPath(clip.uri,new File(work,`source-${index}.mp4`));
      const probe=await kit.FFprobeKit.getMediaInformation(input);
      const streams=probe.getMediaInformation()?.getStreams();
      if (!streams?.some(stream=>stream.getType()==='video')) throw new Error('Не удалось открыть один из клипов.');
      const video=`clip-${index}.mp4`, pcm=`clip-${index}.wav`;
      const caption=font ? new File(work,`caption-${index}.txt`) : undefined;
      if (caption) caption.write((clip.author ? clip.author.replace(/[\r\n]/g,' ')+' · ' : '')+clipTimestamp(clip.capturedAt));
      await command(kit,clipCommand({
        clip,input,videoPath:localPath(new File(work,video).uri),audioPath:localPath(new File(work,pcm).uri),
        hasAudio:streams.some(stream=>stream.getType()==='audio'),encoder,
        watermark:font && caption ? {font,text:localPath(caption.uri)} : undefined,
        smooth:sources.length>1 || !!track,
      }),seconds=>onProgress(.85*(elapsed+Math.min(seconds,clip.duration))/total));
      elapsed+=clip.duration;
      const duration=clip.duration.toFixed(3);
      videos.push(`file '${video}'\nduration ${duration}`);
      sounds.push(`file '${pcm}'\nduration ${duration}`);
      onProgress(.85*elapsed/total);
    }
    const videoList=new File(work,'video.txt'),audioList=new File(work,'audio.txt');
    videoList.write(videos.join('\n')+'\n');
    audioList.write(sounds.join('\n')+'\n');
    await command(kit,montageCommand(localPath(videoList.uri),localPath(audioList.uri),localPath(result.uri),total,audio,track),
      seconds=>onProgress(.85+.14*Math.min(1,seconds/total)));
    if (!result.exists || !result.size) throw new Error('Рендер вернул пустой файл.');
  } catch (error) {
    clear(root);
    throw error;
  }
  clear(work);
  let saved=false;
  let saving:Promise<void>|undefined;
  const save=()=>{
    if (saved) return Promise.resolve();
    saving ??= saveToGallery(result.uri).then(()=>{saved=true;}).finally(()=>{saving=undefined;});
    return saving;
  };
  if (AppState.currentState==='active') await save().catch(()=>undefined);
  const sharing=await import('expo-sharing').catch(()=>undefined);
  const share=sharing && await sharing.isAvailableAsync().catch(()=>false) ?
    ()=>sharing.shareAsync(result.uri,{mimeType:'video/mp4',UTI:'public.mpeg-4'}) : undefined;
  onProgress(1);
  return {filename,save,share,saveLabel:'Сохранить в медиатеку',savedMessage:'Сохранено в медиатеку',
    get alreadySaved() { return saved; },release:()=>clear(root)};
} : undefined;
