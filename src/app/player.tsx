import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { VideoView, useVideoPlayer } from 'expo-video';
import { useCallback, useEffect, useRef, useState, useSyncExternalStore } from 'react';
import { Image, Platform, StyleSheet, Text, View } from 'react-native';
import { ChevronLeft, ChevronRight, Heart, Pause, Play } from 'lucide-react-native';
import { FilmFrame } from '../components/ui/film-frame';
import { MediaButton } from '../components/ui/media-button';
import { Choice } from '../components/ui/choice';
import { Section } from '../components/ui/section';
import { clipTimestamp } from '../features/clip-export';
import { beginExport, canExport, exportSnapshot, subscribeToExport } from '../features/export-job';
import { listCapsules, listMoments } from '../features/store';
import type { Moment } from '../features/types';

function Clip({ moment, active, play, onEnd, setProgress }: {
  moment: Moment;
  active: boolean;
  play: boolean;
  onEnd: () => void;
  setProgress: (progress: number) => void;
}) {
  const player = useVideoPlayer(moment.uri, instance => {
    instance.timeUpdateEventInterval = 0.1;
  });
  useEffect(() => {
    if (!active) return;
    const end = player.addListener('playToEnd', onEnd);
    const time = player.addListener('timeUpdate', event => setProgress(event.currentTime / moment.duration));
    return () => { end.remove(); time.remove(); };
  }, [active, player, moment.duration, setProgress, onEnd]);
  useEffect(() => {
    if (active && play) {
      if (player.currentTime >= moment.duration - 0.1) player.currentTime = 0;
      player.play();
    } else player.pause();
  }, [active, play, player, moment.duration]);
  return <View style={[StyleSheet.absoluteFill, {opacity:active ? 1 : 0}]} pointerEvents="none">
    <FilmFrame filterId={moment.filterId}>
      <VideoView player={player} nativeControls={false} contentFit="contain" surfaceType="textureView"
        playsInline style={[StyleSheet.absoluteFill, {width:'100%',height:'100%'}]} />
    </FilmFrame>
  </View>;
}

export default function Player() {
  const router = useRouter();
  const { day, room, clip, capsule, recap, from } = useLocalSearchParams<{
    day?: string; room?: string; clip?: string; capsule?: string; recap?: string; from?: string;
  }>();
  const isRecap = recap === 'day' || recap === 'week';
  const [moments, setMoments] = useState<Moment[]>([]);
  const [index, setIndex] = useState(0);
  const [progress, setProgress] = useState(0);
  const [previewHearts, setPreviewHearts] = useState<Record<number, boolean>>({});
  const [playing, setPlaying] = useState(Platform.OS !== 'web');
  const [demoPlaying, setDemoPlaying] = useState(true);
  const [failed, setFailed] = useState(false);
  const [watermark, setWatermark] = useState(false);
  const [saveError, setSaveError] = useState(false);
  const job = useSyncExternalStore(subscribeToExport, exportSnapshot, exportSnapshot);
  const demoTime = useRef(0);
  const select = useCallback((value: number) => {
    demoTime.current=0;
    setIndex(value);
    setProgress(0);
    setDemoPlaying(true);
  }, []);
  useFocusEffect(useCallback(() => {
    let active = true;
    setPlaying(Platform.OS !== 'web');
    const load = async () => {
      if (capsule) {
        const match = (await listCapsules()).find(item => String(item.id) === capsule);
        return !match || match.unlockAt > Date.now() ? [] : (await listMoments()).filter(item => item.id === match.momentId);
      }
      const items = await listMoments();
      if (recap === 'week') {
        const start = Number(from);
        if (!from || !Number.isFinite(start)) return [];
        const end = new Date(start);
        end.setDate(end.getDate() + 7);
        return items.filter(item => item.capturedAt >= start && item.capturedAt < +end).reverse();
      }
      return items.filter(item => room ? String(item.roomId) === room :
        new Date(item.capturedAt).toDateString() === day).reverse();
    };
    load().then(items => {
      if (!active) return;
      setFailed(false);
      select(Math.max(0, items.findIndex(item => String(item.id) === clip)));
      setMoments(items);
    }).catch(() => { if (active) setFailed(true); });
    return () => { active = false; setMoments([]); };
  }, [day, room, clip, capsule, recap, from, select]));

  const moment = moments[index];
  const next = moments[index + 1];
  const advance = useCallback(() => {
    if (index + 1 < moments.length) select(index + 1);
    else { setProgress(1); setPlaying(false); }
  }, [index, moments.length, select]);
  useEffect(() => {
    if (!isRecap || !playing || !moment || moment.uri || !moment.poster) return;
    const initial = demoTime.current;
    const start = performance.now();
    const timer = setInterval(() => {
      demoTime.current = (performance.now() - start) / 1000 + initial;
      if (demoTime.current >= moment.duration) { clearInterval(timer); advance(); }
      else setProgress(demoTime.current / moment.duration);
    }, 100);
    return () => clearInterval(timer);
  }, [advance, isRecap, moment, playing]);
  const total = moments.reduce((sum, item) => sum + item.duration, 0);
  const elapsed = moments.slice(0, index).reduce((sum, item) => sum + item.duration, 0)
    + (moment?.duration ?? 0) * Math.max(0, Math.min(progress, 1));
  const percent = total > 0 ? Math.min(100, elapsed / total * 100) : 0;
  const showPause = isRecap || moment?.uri ? playing : demoPlaying;
  function togglePlayback() {
    if (!isRecap && !moment?.uri) { setDemoPlaying(value => !value); return; }
    if (!playing && progress >= 1) {
      if (isRecap && index + 1 === moments.length) select(0);
      else setProgress(0);
    }
    setPlaying(value => !value);
  }
  function exportClips(clips: Moment[]) {
    setSaveError(false);
    void beginExport(clips, watermark);
  }

  return <Section title={recap === 'week' ? 'Моменты недели' : room ? 'Моменты комнаты' : 'Моменты дня'}>
    <View className="self-start"><Choice label="Назад" selected={false} onPress={() => {
      if (router.canGoBack()) router.back();
      else router.replace('/');
    }} /></View>
    {moment ? <>
      {isRecap ? <View accessibilityRole="progressbar" accessibilityLabel="Прогресс подборки"
        aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(percent)}
        className="h-1 overflow-hidden rounded bg-brand-soft dark:bg-night-surface">
        <View className="h-full bg-brand dark:bg-night-brand" style={{width:`${percent}%`}} />
      </View> : <View className="flex-row gap-1" accessibilityLabel={`Момент ${index + 1} из ${moments.length}`}>
        {moments.map((item, position) => <View key={item.id} className="h-1 flex-1 overflow-hidden rounded bg-brand-soft dark:bg-night-surface">
          <View className="h-full bg-brand dark:bg-night-brand" style={{width:`${(position < index ? 1 : position === index ? Math.min(1, Math.max(!moment.uri && moment.poster ? .42 : progress, 0)) : 0) * 100}%`}} />
        </View>)}
      </View>}
      <View className="relative aspect-[9/16] max-h-[560px] w-full overflow-hidden rounded-3xl bg-night-surface">
        {!moment.uri && moment.poster ? <FilmFrame filterId={moment.filterId}>
          <Image accessibilityLabel="Кадр из момента" source={{uri:moment.poster}} resizeMode="cover" style={StyleSheet.absoluteFill} />
        </FilmFrame> : null}
        {[moment,next].filter((item):item is Moment => !!item?.uri).map(item =>
          <Clip key={item.id} moment={item} active={item.id===moment.id} play={playing} onEnd={advance} setProgress={setProgress} />)}
        {watermark ? <View pointerEvents="none" className="absolute left-3 top-3 rounded bg-graphite/80 px-2 py-1">
          <Text className="font-mono text-xs text-white">{clipTimestamp(moment.capturedAt)}</Text>
        </View> : !isRecap && <View pointerEvents="none" className="absolute left-3 top-3 gap-1 rounded-xl bg-graphite/80 px-3 py-2">
          <Text className="text-white">{new Date(moment.capturedAt).toLocaleTimeString('ru-RU', {hour:'2-digit',minute:'2-digit'})}</Text>
          {moment.location && <Text className="text-white">{moment.location}</Text>}
        </View>}
        {room && !moment.uri && moment.poster && <View className="absolute right-3 top-3">
          <MediaButton label={previewHearts[moment.id] ? 'Убрать реакцию' : 'Поставить реакцию'}
            onPress={() => setPreviewHearts(value => ({...value, [moment.id]: !value[moment.id]}))}>
            <Heart color="white" fill={previewHearts[moment.id] ? 'white' : 'none'} size={22} />
          </MediaButton>
        </View>}
        <View className="absolute bottom-3 left-3">
          <MediaButton label="Предыдущий момент" disabled={index === 0} onPress={() => select(index - 1)}><ChevronLeft color="white" size={22} /></MediaButton>
        </View>
        <View className="absolute bottom-3 self-center">
          <MediaButton label={showPause ? 'Пауза' : 'Воспроизвести'} onPress={togglePlayback}>
            {showPause ? <Pause color="white" size={20} /> : <Play color="white" size={20} />}
          </MediaButton>
        </View>
        <View className="absolute bottom-3 right-3">
          <MediaButton label="Следующий момент" disabled={!next} onPress={() => select(index + 1)}><ChevronRight color="white" size={22} /></MediaButton>
        </View>
      </View>
      <View className="flex-row flex-wrap gap-2">
        <Choice label={watermark ? 'Скрыть дату и время' : 'Показать дату и время'} selected={watermark} onPress={() => setWatermark(value => !value)} />
        {canExport && job.status !== 'running' && <>
          <Choice label="Экспорт клипа" selected={false} onPress={() => exportClips([moment])} />
          {isRecap && moments.length > 1 && <Choice label="Экспорт подборки" selected onPress={() => exportClips(moments)} />}
        </>}
      </View>
    </> : <Text className="text-muted dark:text-night-muted">{failed ? 'Не удалось открыть моменты' : 'Нет доступных моментов'}</Text>}
    {job.status === 'running' && <Text accessibilityRole="progressbar" accessibilityLabel="Экспорт видео"
      aria-valuemin={0} aria-valuemax={100} aria-valuenow={job.progress} className="text-muted dark:text-night-muted">Экспорт · {job.progress}%</Text>}
    {job.status === 'error' && <Text accessibilityRole="alert" className="text-muted dark:text-night-muted">{job.message}</Text>}
    {saveError && <Text accessibilityRole="alert" className="text-muted dark:text-night-muted">Не удалось сохранить файл.</Text>}
    {job.status === 'done' && <View className="flex-row flex-wrap gap-2">
      <Choice label={`Скачать ${job.result.filename.endsWith('.mp4') ? 'MP4' : 'WebM'}`} selected onPress={() => {
        void Promise.resolve().then(job.result.save).catch(() => setSaveError(true));
      }} />
      {job.result.share && <Choice label="Поделиться" selected={false} onPress={() => {
        void job.result.share?.().catch(error => {
          if (!(error instanceof Error && error.name === 'AbortError')) setSaveError(true);
        });
      }} />}
    </View>}
  </Section>;
}
