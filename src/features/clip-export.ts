import { clipGrade } from './camera-presets';
import type { Moment } from './types';

type ExportInput = Pick<Moment, 'uri' | 'duration' | 'filterId'>;
type GradedMp4Renderer = (input: {
  sourceUri: string;
  durationSeconds: number;
  grade: ReturnType<typeof clipGrade>;
}) => Promise<string>;

// The renderer owns the output file and must preserve audio and orientation.
// Capture and playback never call this function.
export async function exportMomentMp4(moment: ExportInput, renderGradedMp4: GradedMp4Renderer) {
  if (!moment.uri) throw new Error('Missing source video');
  const grade = clipGrade(moment.filterId);
  if (grade.filterId === 'natural') return moment.uri;
  return renderGradedMp4({ sourceUri:moment.uri, durationSeconds:moment.duration, grade });
}
