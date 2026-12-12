import { useFocusEffect } from 'expo-router';
import { CameraView, useCameraPermissions, useMicrophonePermissions } from 'expo-camera';
import { Directory, File, Paths } from 'expo-file-system';
import { createVideoPlayer } from 'expo-video';
import { useCallback, useEffect, useRef, useState } from 'react';
import { AppState, Modal, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { FilmFrame } from '../components/ui/film-frame';
import { CameraViewfinder } from '../components/ui/camera-viewfinder';
import { type CapturePhase, type ClipDuration, type FilmPreset } from './camera-presets';
import { Choice } from '../components/ui/choice';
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
  const [torch, setTorch] = useState(false);
  const [duration, setDuration] = useState<ClipDuration>(3);
  const [preset, setPreset] = useState<FilmPreset>('natural');
  const [picker, setPicker] = useState(false);
  const [lenses, setLenses] = useState<string[]>([]);
  const [lens, setLens] = useState<string>();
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
    return () => { active = false; setFocused(false); setReady(false); setTorch(false); };
  }, []));
  const [ready, setReady] = useState(false);
  const [appActive,setAppActive]=useState(AppState.currentState===null || AppState.currentState==='active');
  useEffect(()=>{
    const listener=AppState.addEventListener('change',state=>{
      const active=state==='active';
      setAppActive(active);
      if (!active) {setTorch(false);setReady(false);}
    });
    return ()=>listener.remove();
  },[]);
  const [phase, setPhase] = useState<CapturePhase>('idle');
  const [startedAt, setStartedAt] = useState(0);
  const [message, setMessage] = useState('');
  async function record() {
    if (!camera.current || !permission?.granted || !appActive || !focused || !ready || recordingLock.current) return;
    recordingLock.current = true;
    const capturedAt = Date.now();
    setStartedAt(capturedAt);
    setPhase('recording');
    setMessage('');
    try {
      const result = await camera.current.recordAsync({ maxDuration: duration });
      setPhase('saving');
      if (!result?.uri) throw new Error('Missing recording');
      const measuredDuration = await readDuration(result.uri);
      if (measuredDuration < 2 || measuredDuration > 5) { setMessage('Сохраняются только записи от 2 до 5 секунд.'); return; }
      const directory = new Directory(Paths.document, 'moments');
      directory.create({ idempotent: true, intermediates: true });
      const file = new File(directory, 'moment-' + capturedAt + '.mp4');
      const metadata = new File(directory, 'moment-' + capturedAt + '.json');
      new File(result.uri).copy(file);
      metadata.write(JSON.stringify({ duration: measuredDuration, roomId, filterId: preset }));
      try {
        await saveMoment(file.uri, capturedAt, measuredDuration, roomId, preset);
        if (metadata.exists) metadata.delete();
        setMessage('Момент сохранён');
      } catch {
        setMessage('Файл на устройстве. После перезапуска попробуем добавить его в дневник.');
      }
    } catch { setMessage('Не удалось сохранить момент.'); }
    finally { recordingLock.current = false; setPhase('idle'); }
  }
  const ultraWide = facing === 'back' ? lenses.find(value => /ultra[\s-]*wide/i.test(value)) : undefined;
  const zoomLabel = lens ? '0,5×' : zoom === 0 ? '1×' : 'Зум +';
  const soundEnabled = sound && !!microphone?.granted;
  const roomName = rooms.find(room => room.id === roomId)?.name ?? 'Личный дневник';
  return <>
    <CameraViewfinder
      ready={ready && !!permission?.granted && focused && appActive}
      phase={phase} startedAt={startedAt} duration={duration} onDuration={setDuration}
      preset={preset} onPreset={setPreset} onRecord={() => void record()} message={message}
      torch={torch && ready && appActive && focused} onTorch={permission?.granted && facing === 'back' ? () => setTorch(value => !value) : undefined}
      onFlip={permission?.granted ? () => {
        setReady(false);
        setTorch(false);
        setFacing(value => value === 'back' ? 'front' : 'back');
        setZoom(0);
        setLens(undefined);
        setLenses([]);
      } : undefined}
      zoomLabel={zoomLabel} onZoom={permission?.granted ? () => {
        if (lens) { setLens(undefined); setZoom(0); }
        else if (zoom === 0) setZoom(0.10);
        else { setZoom(0); setLens(ultraWide); }
      } : undefined}
      sound={soundEnabled} onSound={permission?.granted ? () => {
        if (soundEnabled) { setSound(false); return; }
        void requestMicrophone().then(result => {
          setSound(result.granted);
          if (!result.granted) setMessage('Микрофон недоступен. Запись будет без звука.');
        }).catch(() => setMessage('Микрофон недоступен. Запись будет без звука.'));
      } : undefined}
      destination={permission?.granted && phase === 'idle' ? <Pressable onPress={() => setPicker(true)}
        accessibilityRole="button" accessibilityLabel={'Куда сохранить: ' + roomName}
        className="min-h-12 self-start justify-center rounded-full bg-graphite/80 px-3">
        <Text numberOfLines={1} className="font-semibold text-white">{roomName}</Text>
      </Pressable> : undefined}>
      {permission?.granted && focused && appActive ? <FilmFrame filterId={preset}>
        <CameraView key={facing} ref={camera} mode="video" facing={facing} zoom={zoom}
          selectedLens={lens && lenses.includes(lens) ? lens : undefined}
          enableTorch={ready && facing==='back' && torch}
          mute={!soundEnabled} onAvailableLensesChanged={event => setLenses(Array.isArray(event.lenses)?event.lenses:[])}
          onCameraReady={() => {
            const device=camera.current;
            if (!device) return;
            setReady(true);
            void device.getAvailableLensesAsync().then(values=>{
              if(camera.current===device) setLenses(Array.isArray(values)?values:[]);
            }).catch(()=>undefined);
          }}
          onMountError={() => { setReady(false); setTorch(false); setMessage('Камера недоступна'); }} style={StyleSheet.absoluteFill} />
      </FilmFrame> : permission && !permission.granted ? <View className="absolute inset-x-4 top-1/3 items-center">
        {permission.canAskAgain ? <Choice label="Разрешить камеру" selected onPress={() => {void request().catch(()=>setMessage('Не удалось запросить доступ к камере.'));}} /> :
          <Text className="text-center text-white">Разреши камеру в настройках устройства.</Text>}
      </View> : null}
    </CameraViewfinder>
    <Modal visible={picker} transparent animationType="fade" onRequestClose={() => setPicker(false)}>
      <View className="flex-1 justify-end bg-graphite/70 p-4 pb-10">
        <View className="max-h-[70%] rounded-3xl bg-paper p-4 dark:bg-night-surface">
          <Text accessibilityRole="header" className="mb-3 text-xl font-semibold text-ink dark:text-night-ink">Куда сохранить</Text>
          <ScrollView>
            <View className="gap-2">
              {[{ id: null, name: 'Личный дневник' }, ...rooms].map(room => <Choice key={room.id ?? 'diary'}
                label={room.name} selected={roomId === room.id} onPress={() => { setRoomId(room.id); setPicker(false); }} />)}
            </View>
          </ScrollView>
          <Choice label="Закрыть" selected={false} onPress={() => setPicker(false)} />
        </View>
      </View>
    </Modal>
  </>;
}
