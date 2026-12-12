export async function openRecapAudio(asset:number):Promise<{source:number|string;release?:()=>void}> {
  return {source:asset};
}

export function preloadRecapAudio() {
  // Native audio is bundled in the installed app.
}
