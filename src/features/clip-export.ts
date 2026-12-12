import { clipGrade } from './camera-presets';
import { originalAudio, type RecapAudioMix } from './recap-audio';
import type { Moment } from './types';

export type ExportClip = Pick<Moment, 'uri' | 'duration' | 'filterId' | 'capturedAt' | 'poster'> & {author?:string};
export type ExportSource = ExportClip & { grade: ReturnType<typeof clipGrade> };
export type ExportResult = {
  filename: string;
  save: () => void | Promise<void>;
  saveLabel?:string;
  savedMessage?:string;
  alreadySaved?:boolean;
  share?: () => Promise<void>;
  release?: () => void;
};

export type ClipExportAdapter = (request: {
  sources: ExportSource[];
  watermark: boolean;
  audio: RecapAudioMix;
  onProgress: (progress: number) => void;
}) => Promise<ExportResult>;

export function exportMoments(clips: readonly ExportClip[], watermark: boolean, adapter: ClipExportAdapter, onProgress: (progress: number) => void, audio:RecapAudioMix=originalAudio) {
  if (!clips.length || clips.some(clip => (!clip.uri && !clip.poster) || !Number.isFinite(clip.duration) || clip.duration <= 0)) {
    throw new Error('В подборке нет доступного видео.');
  }
  return adapter({ sources: clips.map(clip => ({ ...clip, grade: clipGrade(clip.filterId) })), watermark, audio, onProgress });
}

export function clipTimestamp(capturedAt: number) {
  const date = new Date(capturedAt);
  return date.toLocaleDateString('ru-RU', { day:'2-digit', month:'short' }).replace(/\.$/, '').toUpperCase()
    + ' · ' + date.toLocaleTimeString('ru-RU', { hour:'2-digit', minute:'2-digit' });
}
