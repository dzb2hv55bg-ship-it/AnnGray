type CapturableVideo = HTMLVideoElement & { captureStream?:()=>MediaStream };

export function observeClipLevel(view:unknown,onLevel:(level:number)=>void):(()=>void)|undefined {
  if (!(view instanceof HTMLElement) || typeof AudioContext==='undefined') return undefined;
  const video=view.querySelector<CapturableVideo>('video');
  if (!video?.captureStream) return undefined;
  let stream:MediaStream;
  try { stream=video.captureStream(); }
  catch { return undefined; }
  let context:AudioContext|undefined;
  let interval:ReturnType<typeof setInterval>|undefined;

  function connect() {
    if (context || !stream.getAudioTracks().length || video?.paused) return;
    try {
      context=new AudioContext();
      const source=context.createMediaStreamSource(stream);
      const meter=context.createAnalyser();
      const sink=context.createGain();
      sink.gain.value=0;
      meter.fftSize=512;
      const samples=new Float32Array(meter.fftSize);
      source.connect(meter);
      // Keep the tap running without routing a second audible copy.
      meter.connect(sink).connect(context.destination);
      void context.resume().catch(()=>undefined);
      interval=setInterval(()=>{
        if (context?.state!=='running' || video?.paused) return;
        meter.getFloatTimeDomainData(samples);
        const rms=Math.sqrt(samples.reduce((sum,value)=>sum+value*value,0)/samples.length);
        onLevel(Math.min(1,rms*12));
      },100);
    } catch { /* Cross-origin streams can be unobservable. Keep the track-presence fallback. */ }
  }

  video.addEventListener('playing',connect);
  stream.addEventListener('addtrack',connect);
  connect();
  return ()=>{
    video.removeEventListener('playing',connect);
    stream.removeEventListener('addtrack',connect);
    clearInterval(interval);
    stream.getTracks().forEach(track=>track.stop());
    if (context && context.state!=='closed') void context.close().catch(()=>undefined);
  };
}
