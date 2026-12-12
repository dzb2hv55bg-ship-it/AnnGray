import colors from './colors.json';
import { recapAudioBlob } from './recap-audio-assets.web';
import { clipEnvelope, duckMusic, recapGains, recapTracks } from './recap-audio';
import { clipTimestamp, type ClipExportAdapter, type ExportSource } from './clip-export';

function availableFormat() {
  const formats = [
    ['video/mp4;codecs=avc1.42001f,mp4a.40.2', 'mp4'],
    ['video/mp4', 'mp4'],
    ['video/webm;codecs=vp8,opus', 'webm'],
    ['video/webm', 'webm'],
  ] as const;
  return formats.find(([mime]) => MediaRecorder.isTypeSupported(mime));
}

function waitForMedia(load: (ready: () => void, fail: () => void) => void) {
  return new Promise<void>((resolve, reject) => {
    const fail = () => { clearTimeout(timeout); reject(new Error('Не удалось прочитать момент.')); };
    const timeout = setTimeout(fail, 15000);
    load(() => { clearTimeout(timeout); resolve(); }, fail);
  });
}

function draw(context: CanvasRenderingContext2D, media: HTMLVideoElement | HTMLImageElement, clip: ExportSource, watermark: boolean) {
  const { width, height } = context.canvas;
  const w = media instanceof HTMLVideoElement ? media.videoWidth : media.naturalWidth;
  const h = media instanceof HTMLVideoElement ? media.videoHeight : media.naturalHeight;
  context.fillStyle = colors.graphite;
  context.fillRect(0, 0, width, height);
  if (!w || !h) return;
  const scale = media instanceof HTMLVideoElement ? Math.min(width/w,height/h) : Math.max(width/w,height/h);
  const x = (width-w*scale)/2;
  const y = (height-h*scale)/2;
  context.filter = clip.grade.webFilter ?? 'none';
  context.drawImage(media, x, y, w*scale, h*scale);
  context.filter = 'none';
  if (clip.grade.tint && clip.grade.tint !== 'transparent') {
    context.fillStyle = clip.grade.tint;
    context.fillRect(0, 0, width, height);
  }
  if (watermark) {
    const text = (clip.author ? clip.author+' · ' : '') + clipTimestamp(clip.capturedAt);
    context.font = '22px monospace';
    context.fillStyle = colors.graphite + 'CC';
    context.fillRect(20, 20, context.measureText(text).width + 24, 42);
    context.fillStyle = '#FFFFFF';
    context.fillText(text, 32, 48);
  }
}

export const exportAdapter: ClipExportAdapter | undefined =
  typeof MediaRecorder !== 'undefined' && typeof HTMLCanvasElement !== 'undefined' && typeof AudioContext !== 'undefined'
  && typeof HTMLCanvasElement.prototype.captureStream === 'function' ? async ({sources,watermark,audio:mix,onProgress}) => {
    const format = availableFormat();
    if (!format) throw new Error('Браузер не поддерживает запись видео.');
    const [mimeType, extension] = format;
    const canvas = document.createElement('canvas');
    canvas.width = 540;
    canvas.height = 960;
    const context = canvas.getContext('2d');
    if (!context) throw new Error('Не удалось подготовить видео.');
    const audio = new AudioContext();
    const destination = audio.createMediaStreamDestination();
    const stream = canvas.captureStream(30);
    destination.stream.getAudioTracks().forEach(track => stream.addTrack(track));
    const videos = [document.createElement('video'), document.createElement('video')];
    const levels=recapGains(mix);
    const track=recapTracks[mix.track].asset;
    const smooth=sources.length>1 || track!==null;
    const master=audio.createDynamicsCompressor();
    master.threshold.value=-2;
    master.knee.value=0;
    master.ratio.value=12;
    master.connect(destination);
    const music=audio.createGain();
    music.gain.value=levels.music;
    music.connect(master);
    const channels=videos.map(video=>{
      const source=audio.createMediaElementSource(video);
      const meter=audio.createAnalyser();
      meter.fftSize=512;
      const gain=audio.createGain();
      gain.gain.value=0;
      source.connect(meter);
      meter.connect(gain);
      gain.connect(master);
      return {gain,meter,samples:new Float32Array(meter.fftSize)};
    });
    let bed:AudioBufferSourceNode|undefined;
    const load = async (clip: ExportSource, slot: number) => {
      if (!clip.uri) {
        const image = new Image();
        await waitForMedia((ready,fail) => { image.onload=ready; image.onerror=fail; image.src=clip.poster!; });
        return image;
      }
      const video = videos[slot];
      video.preload = 'auto';
      video.playsInline = true;
      video.crossOrigin = 'anonymous';
      await waitForMedia((ready,fail) => { video.onloadeddata=ready; video.onerror=fail; video.src=clip.uri; video.load(); });
      return video;
    };
    let recorder: MediaRecorder | undefined;
    let cancelled = false;
    try {
      await audio.resume();
      if (track!==null) {
        const blob=await recapAudioBlob(track);
        bed=audio.createBufferSource();
        bed.buffer=await audio.decodeAudioData(await blob.arrayBuffer());
        bed.loop=true;
        bed.connect(music);
      }
      let media = await load(sources[0],0);
      draw(context,media,sources[0],watermark);
      recorder = new MediaRecorder(stream,{mimeType,videoBitsPerSecond:1800000});
      const chunks: Blob[] = [];
      const encoded = new Promise<Blob>((resolve,reject) => {
        recorder!.ondataavailable = event => { if (event.data.size) chunks.push(event.data); };
        recorder!.onerror = () => { cancelled=true; reject(new Error('Не удалось записать подборку.')); };
        recorder!.onstop = () => resolve(new Blob(chunks,{type:mimeType}));
      });
      // The encoding task can reject while a frame is being drawn.
      void encoded.catch(() => undefined);
      const total = sources.reduce((sum,clip)=>sum+clip.duration,0);
      let offset=0;
      for (let index=0; index<sources.length; index++) {
        const clip=sources[index];
        const current=media;
        const next=index+1<sources.length ? load(sources[index+1],(index+1)%2) : undefined;
        void next?.catch(() => undefined);
        if (current instanceof HTMLVideoElement) await current.play();
        if (index === 0) {
          recorder.start(250);
          bed?.start();
        } else recorder.resume();
        const startedAt=performance.now();
        await new Promise<void>((resolve,reject) => {
          const frame = () => {
            if (cancelled) { reject(new Error('Запись подборки прервана.')); return; }
            const elapsed=(performance.now()-startedAt)/1000;
            const played=current instanceof HTMLVideoElement ? current.currentTime : elapsed;
            if (elapsed>clip.duration+10 || (current instanceof HTMLVideoElement && current.error)) {
              reject(new Error('Не удалось воспроизвести момент для экспорта.')); return;
            }
            const channel=channels[index%2];
            const original=current instanceof HTMLVideoElement ? levels.original*(smooth?clipEnvelope(played,clip.duration):1) : 0;
            channel.gain.gain.setTargetAtTime(original,audio.currentTime,0.025);
            if (bed && original>0) {
              channel.meter.getFloatTimeDomainData(channel.samples);
              const power=channel.samples.reduce((sum,value)=>sum+value*value,0)/channel.samples.length;
              music.gain.setTargetAtTime(duckMusic(levels.music,Math.min(1,Math.sqrt(power)*12)*original),audio.currentTime,0.09);
            } else if (bed) music.gain.setTargetAtTime(levels.music,audio.currentTime,0.16);
            draw(context,current,clip,watermark);
            onProgress(Math.min(.99,(offset+Math.min(clip.duration,played))/total));
            if (played>=clip.duration || (current instanceof HTMLVideoElement && current.ended)) resolve();
            else requestAnimationFrame(frame);
          };
          frame();
        });
        if (current instanceof HTMLVideoElement) current.pause();
        const gain=channels[index%2].gain.gain;
        gain.cancelScheduledValues(audio.currentTime);
        gain.setValueAtTime(0,audio.currentTime);
        offset+=clip.duration;
        if (next) {
          recorder.pause();
          media=await next;
          draw(context,media,sources[index+1],watermark);
        }
      }
      recorder.stop();
      const blob=await encoded;
      if (!blob.size) throw new Error('Браузер вернул пустой файл.');
      const uri=URL.createObjectURL(blob);
      const filename=`momento-${sources.length === 1 ? 'moment' : 'vlog'}-${new Date(sources[0].capturedAt).toISOString().slice(0,10)}.${extension}`;
      const shareFile = new File([blob], filename, {type:mimeType.split(';')[0]});
      const shareData = {files:[shareFile]};
      const share = typeof navigator.share === 'function' && navigator.canShare?.(shareData)
        ? () => navigator.share(shareData) : undefined;
      onProgress(1);
      return {
        filename, share,
        save() {
          const link=document.createElement('a');
          link.href=uri;
          link.download=filename;
          document.body.appendChild(link);
          link.click();
          link.remove();
        },
        release: () => URL.revokeObjectURL(uri),
      };
    } finally {
      if (recorder && recorder.state !== 'inactive') recorder.stop();
      videos.forEach(video => { video.pause(); video.removeAttribute('src'); video.load(); });
      stream.getTracks().forEach(track => track.stop());
      bed?.disconnect();
      void audio.close();
    }
  } : undefined;
