export const filmPresets = {
  natural: { label: 'Без фильтра', tint: 'transparent', webFilter: undefined },
  warm: { label: 'Тёплый', tint: 'rgba(255,144,65,0.19)', webFilter: 'sepia(0.25) saturate(1.15)' },
  film: { label: '35 мм', tint: 'rgba(132,92,55,0.22)', webFilter: 'sepia(0.35) contrast(1.1)' },
  cool: { label: 'Холодный', tint: 'rgba(71,142,255,0.20)', webFilter: 'hue-rotate(12deg) saturate(0.85)' },
  mono: { label: 'Ч/Б', tint: undefined, webFilter: 'grayscale(1)' },
  fade: { label: 'Дымка', tint: 'rgba(245,225,222,0.25)', webFilter: 'contrast(0.8) saturate(0.75)' },
} as const;

export type FilmPreset = keyof typeof filmPresets;
export const clipDurations = [3, 5] as const;
export type ClipDuration = typeof clipDurations[number];
export type CapturePhase = 'idle' | 'recording' | 'saving';

export function resolveFilmPreset(value: unknown): FilmPreset {
  return typeof value === 'string' && Object.hasOwn(filmPresets, value) ? value as FilmPreset : 'natural';
}

export function clipGrade(filterId: unknown) {
  const id = resolveFilmPreset(filterId);
  const { tint, webFilter } = filmPresets[id];
  return { filterId: id, tint, webFilter };
}
