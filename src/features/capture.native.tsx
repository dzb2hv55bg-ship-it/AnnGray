import { useFocusEffect } from 'expo-router';
import { CameraView, useCameraPermissions } from 'expo-camera';
import { Directory, File, Paths } from 'expo-file-system';
import { createVideoPlayer } from 'expo-video';
import { useCallback, useRef, useState } from 'react';
import { Text } from 'react-native';
import { Choice } from '../components/ui/choice';
import { Section } from '../components/ui/section';
import { saveMoment } from './store.native';

function readDuration(uri: string) {
  const player = createVideoPlayer(null);
  return new Promise<number>((resolve, reject) => {
    let completed = false;
    const finish = (duration?: number) => {
      if (completed) return;
      completed = true;
      clearTimeout(timer);
      subscription.remove();
      player.release();
      if (duration && Number.isFinite(duration)) resolve(duration);
      else reject(new Error('Invalid video duration'));
    };
    const timer = setTimeout(finish, 6000);
    const subscription = player.addListener('sourceLoad', event => finish(event.duration));
    player.replaceAsync(uri).catch(() => finish());
  });
}

export default function Capture() {
  const [permission, request] = useCameraPermissions();
  const camera = useRef<CameraView>(null);
  const recordingLock = useRef(false);
  const [focused, setFocused] = useState(false);
  useFocusEffect(useCallback(() => {
    setFocused(true);
    return () => { setFocused(false); setReady(false); };
  }, []));
  const [ready, setReady] = useState(false);
  const [recording, setRecording] = useState(false);
  const [message, setMessage] = useState('');
  async function record() {
    if (!camera.current || !ready || recordingLock.current) return;
    recordingLock.current = true;
    setRecording(true);
    setMessage('');
    const capturedAt = Date.now();
    try {
      const result = await camera.current.recordAsync({ maxDuration: 5 });
      if (!result?.uri) throw new Error('Missing recording');
      const duration = await readDuration(result.uri);
      if (duration < 2 || duration > 5) { setMessage('Сохраняются только записи от 2 до 5 секунд.'); return; }
      const directory = new Directory(Paths.document, 'moments');
      directory.create({ idempotent: true, intermediates: true });
      const file = new File(directory, 'moment-' + capturedAt + '.mp4');
      const metadata = new File(directory, 'moment-' + capturedAt + '.json');
      new File(result.uri).copy(file);
      metadata.write(JSON.stringify({ duration }));
      try {
        await saveMoment(file.uri, capturedAt, duration);
        if (metadata.exists) metadata.delete();
        setMessage('Момент сохранён');
      } catch {
        setMessage('Файл на устройстве. После перезапуска попробуем добавить его в дневник.');
      }
    } catch { setMessage('Не удалось сохранить момент.'); }
    finally { recordingLock.current = false; setRecording(false); }
  }
  return <Section title="Камера">
    {permission?.granted ? focused && <>
      <CameraView ref={camera} mode="video" mute onCameraReady={() => setReady(true)}
        onMountError={() => { setReady(false); setMessage('Камера недоступна'); }} style={{ height: 360 }} />
      <Choice label={recording ? 'Идёт запись…' : 'Записать момент'} selected onPress={() => void record()} />
    </> : permission?.canAskAgain === false ?
      <Text className="text-muted dark:text-night-muted">Разреши камеру в настройках устройства.</Text> :
      <Choice label="Разрешить камеру" selected onPress={() => void request()} />}
    <Text accessibilityLiveRegion="polite" className="text-ink dark:text-night-ink">{message}</Text>
  </Section>;
}
