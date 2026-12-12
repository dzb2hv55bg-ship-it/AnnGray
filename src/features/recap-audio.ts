export const recapTracks = {
  original: { label:'Только оригинал', asset:null },
  warm: { label:'Тёплая плёнка', asset:require('../../assets/audio/warm-tape.mp3') as number },
  morning: { label:'Утреннее солнце', asset:require('../../assets/audio/morning-sun.mp3') as number },
  drive: { label:'Поздняя поездка', asset:require('../../assets/audio/late-drive.mp3') as number },
  rain: { label:'Тихий дождь', asset:require('../../assets/audio/soft-rain.mp3') as number },
} as const;

export const recapBalances = {
  balanced: { label:'Оригинал + музыка 30%', original:0.85, music:0.3 },
  music: { label:'Фокус на музыке 80%', original:0.2, music:0.8 },
  muted: { label:'Без звука клипов', original:0, music:0.8 },
} as const;

export type RecapAudioMix = { track:keyof typeof recapTracks; balance:keyof typeof recapBalances };
export const originalAudio:RecapAudioMix = {track:'original',balance:'balanced'};
export const recapAudioKey = 'momento.recap-audio.v1';
export const clipFadeSeconds=0.16;

export function parseRecapAudio(raw:string|null):RecapAudioMix {
  if (!raw) return originalAudio;
  try {
    const value=JSON.parse(raw) as Partial<RecapAudioMix> | null;
    if (value && typeof value.track==='string' && typeof value.balance==='string'
      && Object.hasOwn(recapTracks,value.track) && Object.hasOwn(recapBalances,value.balance)) {
      return {track:value.track,balance:value.balance};
    }
  } catch { /* Older or corrupt preferences use the original soundtrack. */ }
  return originalAudio;
}

export function recapGains(mix:RecapAudioMix) {
  return mix.track==='original' ? {original:1,music:0} : recapBalances[mix.balance];
}

export function clipEnvelope(time:number,duration:number) {
  return Math.max(0,Math.min(1,time/clipFadeSeconds,(duration-time)/clipFadeSeconds));
}

export function duckMusic(gain:number,activity:number) {
  return gain*(1-0.42*Math.max(0,Math.min(1,activity)));
}
