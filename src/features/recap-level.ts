export function observeClipLevel(_view:unknown,_onLevel:(level:number)=>void):(()=>void)|undefined {
  // Native Expo Video exposes audio track presence, but does not expose its PCM.
  return undefined;
}
