import { useEffect, useRef, useState } from 'react';
import { Image, StyleSheet } from 'react-native';
import { FilmFrame } from '../components/ui/film-frame';
import { CameraViewfinder } from '../components/ui/camera-viewfinder';
import { saveDemoMoment } from './store';
import { type CapturePhase, type ClipDuration, type FilmPreset } from './camera-presets';

export default function Capture() {
  const [duration, setDuration] = useState<ClipDuration>(3);
  const [preset, setPreset] = useState<FilmPreset>('natural');
  const [notice,setNotice] = useState('');
  const [phase, setPhase] = useState<CapturePhase>('idle');
  const [startedAt, setStartedAt] = useState(0);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const poster = process.env.EXPO_PUBLIC_MOMENTO_PREVIEWS === '1'
    ? (globalThis as typeof globalThis & { __momentoCameraPoster?:string }).__momentoCameraPoster : undefined;
  useEffect(() => () => { if (timer.current !== null) clearTimeout(timer.current); }, []);

  return <CameraViewfinder mock ready phase={phase} startedAt={startedAt} duration={duration}
    onDuration={setDuration} message={notice} preset={preset} onPreset={setPreset} onRecord={() => {
      if (timer.current !== null) return;
      setNotice('');
      const capturedAt = Date.now();
      setStartedAt(capturedAt);
      setPhase('recording');
      timer.current = setTimeout(() => {
        try { if (poster) saveDemoMoment({poster, capturedAt, duration, filterId:preset}); }
        catch {setNotice('Не удалось сохранить демомомент.');}
        finally {timer.current=null;setPhase('idle');}
      }, duration * 1000);
    }}>
    <FilmFrame filterId={preset}>
      {poster && <Image source={{uri:poster}} resizeMode="cover" style={StyleSheet.absoluteFill} />}
    </FilmFrame>
  </CameraViewfinder>;
}
