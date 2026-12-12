import * as SecureStore from 'expo-secure-store';
import { parseRecapAudio, recapAudioKey, type RecapAudioMix } from './recap-audio';

export async function readRecapAudio() {
  return parseRecapAudio(await SecureStore.getItemAsync(recapAudioKey));
}
let pending:Promise<void>=Promise.resolve();
export function writeRecapAudio(mix:RecapAudioMix) {
  const write=pending.then(()=>SecureStore.setItemAsync(recapAudioKey,JSON.stringify(mix)));
  pending=write.catch(()=>undefined);
  return write;
}
