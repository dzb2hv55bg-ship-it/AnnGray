import { parseRecapAudio, recapAudioKey, type RecapAudioMix } from './recap-audio';

export async function readRecapAudio() {
  return parseRecapAudio(typeof localStorage==='undefined' ? null : localStorage.getItem(recapAudioKey));
}
export async function writeRecapAudio(mix:RecapAudioMix) {
  localStorage.setItem(recapAudioKey,JSON.stringify(mix));
}
