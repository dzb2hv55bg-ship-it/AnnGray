import { useEffect, useRef, useState } from 'react';
import { Image, StyleSheet, View, type ImageStyle } from 'react-native';
import { CameraViewfinder } from '../components/ui/camera-viewfinder';
import { filmPresets, type CapturePhase, type ClipDuration, type FilmPreset } from './camera-presets';

export default function Capture() {
  const [duration, setDuration] = useState<ClipDuration>(3);
  const [preset, setPreset] = useState<FilmPreset>('natural');
  const [phase, setPhase] = useState<CapturePhase>('idle');
  const [startedAt, setStartedAt] = useState(0);
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const poster = process.env.EXPO_PUBLIC_MOMENTO_PREVIEWS === '1'
    ? (globalThis as typeof globalThis & { __momentoCameraPoster?:string }).__momentoCameraPoster : undefined;
  useEffect(() => () => { if (timer.current !== null) clearTimeout(timer.current); }, []);
  const imageStyle = { ...StyleSheet.absoluteFillObject, width: '100%', height: '100%', filter: filmPresets[preset].webFilter } as ImageStyle;

  return <CameraViewfinder mock ready phase={phase} startedAt={startedAt} duration={duration}
    onDuration={setDuration} preset={preset} onPreset={setPreset} onRecord={() => {
      if (timer.current !== null) return;
      setStartedAt(Date.now());
      setPhase('recording');
      timer.current = setTimeout(() => { timer.current = null; setPhase('idle'); }, duration * 1000);
    }}>
    {poster && <Image source={{uri:poster}} resizeMode="cover" style={imageStyle} />}
    <View pointerEvents="none" style={[StyleSheet.absoluteFill, {backgroundColor: filmPresets[preset].tint}]} />
  </CameraViewfinder>;
}
