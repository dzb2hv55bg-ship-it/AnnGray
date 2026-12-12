import { exportMoments, type ExportClip, type ExportResult } from './clip-export';
import { originalAudio, type RecapAudioMix } from './recap-audio';
import { exportAdapter } from './export-adapter';

type Job = { status:'idle' } | { status:'running'; progress:number } |
  { status:'done'; result:ExportResult } | { status:'error'; message:string };

let job: Job = {status:'idle'};
const listeners = new Set<() => void>();
export const canExport = !!exportAdapter;
export const exportSnapshot = () => job;
export function subscribeToExport(listener:() => void) {
  listeners.add(listener);
  return () => { listeners.delete(listener); };
}
function update(value:Job) {
  job=value;
  listeners.forEach(listener => listener());
}
export async function beginExport(clips:readonly ExportClip[], watermark:boolean,audio:RecapAudioMix=originalAudio) {
  if (!exportAdapter || job.status==='running') return;
  if (job.status==='done') job.result.release?.();
  update({status:'running',progress:0});
  try {
    const result=await exportMoments(clips,watermark,exportAdapter,progress => {
      const percent=Math.round(progress*100);
      if (job.status==='running' && percent!==job.progress) update({status:'running',progress:percent});
    },audio);
    update({status:'done',result});
  } catch (error) {
    update({status:'error',message:error instanceof Error ? error.message : 'Не удалось экспортировать видео.'});
  }
}
