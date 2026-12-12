import colors from './colors.json';
import type { ExportSource } from './clip-export';
import { clipFadeSeconds, recapGains, type RecapAudioMix } from './recap-audio';

const backdrop='0x'+colors.graphite.slice(1);
type Matrix=readonly number[];
const identity=[1,0,0,0,1,0,0,0,1];
const sepia=[.393,.769,.189,.349,.686,.168,.272,.534,.131];
const gray=[.2126,.7152,.0722,.2126,.7152,.0722,.2126,.7152,.0722];
const names=['rr','rg','rb','gr','gg','gb','br','bg','bb'];
function interpolate(matrix:Matrix, amount:number) {
  return matrix.map((value,index)=>identity[index]+(value-identity[index])*amount);
}
function rgb(matrix:Matrix) {
  return 'colorchannelmixer='+matrix.map((value,index)=>names[index]+'='+value.toFixed(5)).join(':');
}
function hue(degrees:number) {
  const c=Math.cos(degrees*Math.PI/180),s=Math.sin(degrees*Math.PI/180);
  const a=[.213,.715,.072,.213,.715,.072,.213,.715,.072];
  const b=[.787,-.715,-.072,-.213,.285,-.072,-.213,-.715,.928];
  const d=[-.213,-.715,.928,.143,.140,-.283,-.787,.715,.072];
  return a.map((value,index)=>value+b[index]*c+d[index]*s);
}
function contrast(value:number) {
  const channel=(key:string)=>key+"='clip((val-maxval/2)*"+value+"+maxval/2,0,maxval)'";
  return 'lutrgb='+['r','g','b'].map(channel).join(':');
}
function gradeFilters(grade:ExportSource['grade']) {
  const gradings:Record<ExportSource['grade']['filterId'],string[]>={
    natural:[],
    warm:[rgb(interpolate(sepia,.25)),rgb(interpolate(gray,-.15))],
    film:[rgb(interpolate(sepia,.35)),contrast(1.1)],
    cool:[rgb(hue(12)),rgb(interpolate(gray,.15))],
    mono:[rgb(gray)],
    fade:[contrast(.8),rgb(interpolate(gray,.25))],
  };
  const filters=gradings[grade.filterId];
  const tint=grade.tint?.match(/^rgba\((\d+),(\d+),(\d+),([.\d]+)\)$/);
  if (tint) {
    const color=tint.slice(1,4).map(value=>Number(value).toString(16).padStart(2,'0')).join('');
    filters.push('drawbox=x=0:y=0:w=iw:h=ih:color=0x'+color+'@'+tint[4]+':t=fill');
  }
  return filters;
}

function filterPath(path:string) {
  // All inputs here are generated app-cache paths, never user-supplied filenames.
  if (/[':\\,;\[\]]/.test(path)) throw new Error('Недопустимый путь к ресурсам видео.');
  return "'"+path+"'";
}

export function clipCommand({clip,input,hasAudio,videoPath,audioPath,encoder,watermark,smooth}: {
  clip:ExportSource;input:string;hasAudio:boolean;videoPath:string;audioPath:string;
  encoder:string[]; watermark?:{font:string;text:string};smooth:boolean;
}) {
  const duration=clip.duration.toFixed(3);
  const video=[
    'scale=720:1280:force_original_aspect_ratio=decrease:force_divisible_by=2',
    'pad=720:1280:(ow-iw)/2:(oh-ih)/2:color='+backdrop,'setsar=1','fps=30',
    'tpad=stop_mode=clone:stop_duration=0.15',
    ...gradeFilters(clip.grade),
  ];
  if (watermark) video.push([
    'drawtext=fontfile='+filterPath(watermark.font),
    'textfile='+filterPath(watermark.text),'expansion=none','x=26','y=26','fontsize=29',
    'fontcolor=white','box=1','boxborderw=12','boxcolor='+backdrop+'@0.8',
  ].join(':'));
  video.push('format=yuv420p');
  const audio=['aresample=48000:async=1:first_pts=0','aformat=sample_fmts=s16:channel_layouts=stereo','apad','atrim=duration='+duration];
  if (smooth) audio.push('afade=t=in:d='+clipFadeSeconds,
    'afade=t=out:st='+Math.max(0,clip.duration-clipFadeSeconds).toFixed(3)+':d='+clipFadeSeconds);
  return [
    '-y','-hide_banner','-loglevel','error','-i',input,
    ...(!hasAudio?['-f','lavfi','-i','anullsrc=r=48000:cl=stereo']:[]),
    '-map','0:v:0','-vf',video.join(','),'-an',...encoder,'-t',duration,videoPath,
    '-map',hasAudio?'0:a:0':'1:a:0','-af',audio.join(','),'-vn','-t',duration,'-c:a','pcm_s16le',audioPath,
  ];
}

export function montageCommand(videoList:string,audioList:string,output:string,seconds:number,mix:RecapAudioMix,trackPath?:string) {
  const levels=recapGains(mix);
  const args=['-y','-hide_banner','-loglevel','error','-f','concat','-safe','1','-i',videoList,
    '-f','concat','-safe','1','-i',audioList];
  if (trackPath) {
    args.push('-stream_loop','-1','-i',trackPath);
    const original='[1:a]volume='+levels.original+'[original]';
    const bed='[2:a]aresample=48000,aformat=channel_layouts=stereo,volume='+levels.music+'[bed]';
    const mixFilters=levels.original>0 ? [
      original,bed,'[original]asplit[sidechain][dry]',
      '[bed][sidechain]sidechaincompress=threshold=0.06:ratio=4:attack=25:release=160[ducked]',
      '[dry][ducked]amix=inputs=2:duration=first:normalize=0,alimiter=limit=0.95:level=0[mix]',
    ] : [bed,'[bed]alimiter=limit=0.95:level=0[mix]'];
    args.push('-filter_complex',mixFilters.join(';'),'-map','0:v:0','-map','[mix]');
  } else args.push('-map','0:v:0','-map','1:a:0');
  return [...args,'-c:v','copy','-c:a','aac','-b:a','160k','-t',seconds.toFixed(3),'-movflags','+faststart',output];
}
