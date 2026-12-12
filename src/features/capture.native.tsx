import { useFocusEffect } from 'expo-router';
import { CameraView, useCameraPermissions, useMicrophonePermissions } from 'expo-camera';
import { Directory, File, Paths } from 'expo-file-system';
import { createVideoPlayer } from 'expo-video';
import { useCallback, useRef, useState } from 'react';
import { RotateCcw, Circle } from 'lucide-react-native';
import { MediaButton } from '../components/ui/media-button';
import { Text, View } from 'react-native';
import { Choice } from '../components/ui/choice';
import { Section } from '../components/ui/section';
import { listRooms, saveMoment } from './store.native';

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
  const [microphone, requestMicrophone] = useMicrophonePermissions();
  const [facing, setFacing] = useState<'front' | 'back'>('back');
  const [zoom, setZoom] = useState(0);
  const [rooms, setRooms] = useState<Awaited<ReturnType<typeof listRooms>>>([]);
  const [roomId, setRoomId] = useState<number | null>(null);
  const [sound, setSound] = useState(false);
  const camera = useRef<CameraView>(null);
  const recordingLock = useRef(false);
  const [focused, setFocused] = useState(false);
  useFocusEffect(useCallback(() => {
    setFocused(true);
    let active = true;
    listRooms().then(items => { if (active) setRooms(items); }).catch(() => { if (active) setMessage("Не удалось открыть список комнат"); });
    return () => { active = false; setFocused(false); setReady(false); };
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
      metadata.write(JSON.stringify({ duration, roomId }));
      try {
        await saveMoment(file.uri, capturedAt, duration, roomId);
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
      <View className="relative aspect-[9/16] max-h-[500px] overflow-hidden rounded-3xl bg-night-surface">
      <CameraView ref={camera} mode="video" facing={facing} zoom={zoom} mute={!sound || !microphone?.granted} onCameraReady={() => setReady(true)}
        onMountError={() => { setReady(false); setMessage('Камера недоступна'); }} style={{ flex: 1 }} />
      <View className="absolute inset-x-3 bottom-3 flex-row items-center justify-between">
        <View className="h-12 w-12" />
        <MediaButton label={recording ? 'Идёт запись' : 'Записать момент'} disabled={!ready || recording} onPress={() => void record()}>
          <Circle color="white" fill={recording ? '#DC2626' : 'white'} size={28} />
        </MediaButton>
        <MediaButton label="Переключить камеру" disabled={recording || !ready} onPress={() => {
          setReady(false);
          setFacing(value => value === 'back' ? 'front' : 'back');
          setZoom(0);
        }}><RotateCcw color="white" size={20} /></MediaButton>
      </View>
      </View>
      {!recording && <>
        <View className="flex-row flex-wrap gap-2">
          <Choice label={sound && microphone?.granted ? "Выключить звук" : "Включить звук"} selected={sound && !!microphone?.granted} onPress={() => {
            if (sound && microphone?.granted) { setSound(false); return; }
            void requestMicrophone().then(result => {
              setSound(result.granted);
              if (!result.granted) setMessage("Можно записать момент без звука.");
            }).catch(() => setMessage("Можно записать момент без звука."));
          }} />
          <Choice label="Зум −" selected={false} onPress={() => setZoom(value => Math.max(0, value - 0.1))} />
          <Choice label="Зум +" selected={false} onPress={() => setZoom(value => Math.min(1, value + 0.1))} />
        </View>
        <View className="flex-row flex-wrap gap-2">
          <Choice label="Личный дневник" selected={roomId === null} onPress={() => setRoomId(null)} />
          {rooms.map(room => <Choice key={room.id} label={room.name} selected={room.id === roomId} onPress={() => setRoomId(room.id)} />)}
        </View>
      </>}
      {recording && <Text accessibilityLiveRegion="polite" className="text-ink dark:text-night-ink">Идёт запись…</Text>}
    </> : permission?.canAskAgain === false ?
      <Text className="text-muted dark:text-night-muted">Разреши камеру в настройках устройства.</Text> :
      <Choice label="Разрешить камеру" selected onPress={() => void request()} />}
    <Text accessibilityLiveRegion="polite" className="text-ink dark:text-night-ink">{message}</Text>
  </Section>;
}
