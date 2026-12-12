import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { VideoView, useVideoPlayer } from 'expo-video';
import { useCallback, useEffect, useRef, useState, useSyncExternalStore, type ElementRef } from 'react';
import { Image, Platform, StyleSheet, Text, View } from 'react-native';
import { ChevronLeft, ChevronRight, Pause, Play } from 'lucide-react-native';
import { FilmFrame } from '../components/ui/film-frame';
import { MediaButton } from '../components/ui/media-button';
import { RoomFeedback } from '../components/ui/room-feedback';
import { ShareToRoom } from '../components/ui/share-to-room';
import { roomRepository, watchRoom } from '../features/room-repository';
import { RecapMusic, RecapSoundtrackControl, useVolumeRamp } from '../components/ui/recap-soundtrack';
import { clipEnvelope, duckMusic, originalAudio, recapGains, recapTracks, type RecapAudioMix } from '../features/recap-audio';
import { observeClipLevel } from '../features/recap-level';
import { preloadRecapAudio } from '../features/recap-audio-assets';
import { readRecapAudio, writeRecapAudio } from '../features/recap-audio-storage';
import { useAppPreferences } from '../features/app-preferences';
import { Choice } from '../components/ui/choice';
import { Section } from '../components/ui/section';
import { clipTimestamp } from '../features/clip-export';
import { beginExport, canExport, exportSnapshot, subscribeToExport } from '../features/export-job';
import { listCapsules, listMoments } from '../features/store';
import type { Moment } from '../features/types';

function Clip({ moment, active, play, onEnd, setProgress, mixVolume, onAudio, monitor, onLevel }: {
  moment: Moment;
  active: boolean;
  play: boolean;
  onEnd: () => void;
  setProgress: (progress: number) => void;
  mixVolume?:number;
  onAudio:(hasAudio:boolean)=>void;
  monitor:boolean;
  onLevel:(level:number|null)=>void;
}) {
  const player = useVideoPlayer(moment.uri, instance => {
    instance.timeUpdateEventInterval = 0.05;
    if (mixVolume!==undefined) {
      instance.volume=0;
      instance.audioMixingMode='mixWithOthers';
    }
  });
  const view=useRef<ElementRef<typeof View>>(null);
  useVolumeRamp(player,mixVolume ?? 1,70);
  useEffect(()=>{
    if (!active) return;
    onLevel(null);
    if (monitor) return observeClipLevel(view.current,onLevel);
  },[active,monitor,onLevel,player]);
  useEffect(()=>{
    if (!active) return;
    if (Platform.OS==='web') {onAudio(true);return;}
    onAudio(player.availableAudioTracks.length>0);
    const tracks=player.addListener('availableAudioTracksChange',event=>onAudio(event.availableAudioTracks.length>0));
    return ()=>tracks.remove();
  },[active,onAudio,player]);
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
  return <View ref={view} style={[StyleSheet.absoluteFill, {opacity:active ? 1 : 0}]} pointerEvents="none">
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
  const [moments, setMoments] = useState<(Moment & {author?:string})[]>([]);
  const [index, setIndex] = useState(0);
  const [progress, setProgress] = useState(0);
  const [playing, setPlaying] = useState(Platform.OS !== 'web');
  const [demoPlaying, setDemoPlaying] = useState(true);
  const [audioMix,setAudioMix]=useState<RecapAudioMix>(originalAudio);
  const [audioReady,setAudioReady]=useState(false);
  const [audioError,setAudioError]=useState(false);
  const [hasOriginal,setHasOriginal]=useState(false);
  const [audioActivity,setAudioActivity]=useState<number|null>(null);
  const [fadingSkip,setFadingSkip]=useState(false);
  const pendingSkip=useRef<ReturnType<typeof setTimeout>|null>(null);
  const [failed, setFailed] = useState(false);
  const preferences=useAppPreferences();
  const [watermarkOverride,setWatermark]=useState<boolean>();
  const watermark=watermarkOverride ?? preferences.watermark;
  const [saveError, setSaveError] = useState<string>();
  const [savedResult,setSavedResult]=useState<Extract<ReturnType<typeof exportSnapshot>,{status:'done'}>['result']>();
  const job = useSyncExternalStore(subscribeToExport, exportSnapshot, exportSnapshot);
  const demoTime = useRef(0);
  const activeClipId=useRef<number|undefined>(undefined);
  useEffect(()=>{
    if (!isRecap) return;
    preloadRecapAudio();
    let active=true;
    void readRecapAudio().then(value=>{if(active)setAudioMix(value);})
      .catch(()=>undefined).finally(()=>{if(active)setAudioReady(true);});
    return ()=>{active=false;};
  },[isRecap]);
  const select = useCallback((value: number) => {
    if (pendingSkip.current!==null) {
      clearTimeout(pendingSkip.current);
      pendingSkip.current=null;
    }
    setFadingSkip(false);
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
      const items = room ? await roomRepository.listRoomMoments(Number(room)) : await listMoments();
      if (recap === 'week' || (room && recap==='day')) {
        const start = Number(from);
        if (!from || !Number.isFinite(start)) return [];
        const end = new Date(start);
        end.setDate(end.getDate() + (recap==='week'?7:1));
        return items.filter(item => item.capturedAt >= start && item.capturedAt < +end).sort((a,b)=>a.capturedAt-b.capturedAt||a.id-b.id);
      }
      return room ? items : items.filter(item => new Date(item.capturedAt).toDateString() === day).reverse();
    };
    const initial=load().then(items => {
      if (!active) return;
      setFailed(false);
      select(Math.max(0, items.findIndex(item => String(item.id) === clip)));
      setMoments(items);
    }).catch(() => { if (active) setFailed(true); });
    const unwatch=room ? watchRoom(Number(room),()=>{
      void initial.then(load).then(items=>{
        if (!active) return;
        const found=items.findIndex(item=>item.id===activeClipId.current);
        if (found>=0) setIndex(found);
        else select(Math.max(0,items.findIndex(item=>String(item.id)===clip)));
        setMoments(items);
      }).catch(()=>undefined);
    }) : ()=>{};
    return () => {
      active=false;unwatch();setMoments([]);
      if(pendingSkip.current!==null) {clearTimeout(pendingSkip.current);pendingSkip.current=null;}
    };
  }, [day, room, clip, capsule, recap, from, select]));

  const moment = moments[index];
  activeClipId.current=moment?.id;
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
  const gains=recapGains(audioMix);
  const originalLevel=moment && playing && !fadingSkip
    ? gains.original*clipEnvelope(Math.max(0,progress)*moment.duration,moment.duration) : 0;
  const soundtrack=recapTracks[audioMix.track].asset;
  const musicVolume=duckMusic(gains.music,moment?.uri ? originalLevel*(audioActivity ?? (hasOriginal?1:0)) : 0);
  function skipTo(value:number) {
    if (!isRecap || !playing || !moment?.uri) {select(value);return;}
    if (pendingSkip.current!==null) clearTimeout(pendingSkip.current);
    setFadingSkip(true);
    pendingSkip.current=setTimeout(()=>select(value),100);
  }
  function changeAudio(value:RecapAudioMix) {
    setAudioMix(value);
    setAudioError(false);
    void writeRecapAudio(value).catch(()=>setAudioError(true));
  }
  function exportClips(clips: Moment[], audio:RecapAudioMix=originalAudio) {
    setSaveError(undefined);
    void beginExport(clips, watermark || !!(room && isRecap),audio);
  }

  return <Section title={recap === 'week' ? 'Моменты недели' : room ? 'Моменты комнаты' : 'Моменты дня'}>
    <View className="flex-row flex-wrap items-center justify-between gap-2">
      <Choice label="Назад" selected={false} onPress={() => {
        if (router.canGoBack()) router.back();
        else router.replace('/');
      }} />
      {isRecap && !!moment && audioReady && <RecapSoundtrackControl mix={audioMix} onChange={changeAudio} />}
    </View>
    {audioError && <Text accessibilityRole="alert" className="text-muted dark:text-night-muted">Не удалось сохранить настройку звука.</Text>}
    {isRecap && !!moment && soundtrack!==null && <RecapMusic key={audioMix.track}
      asset={soundtrack} play={playing} volume={musicVolume} />}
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
          <Clip key={item.id} moment={item} active={item.id===moment.id} play={playing} onEnd={advance} setProgress={setProgress}
            onAudio={setHasOriginal} onLevel={setAudioActivity} monitor={isRecap && soundtrack!==null && gains.original>0}
            mixVolume={isRecap ? item.id===moment.id ? originalLevel : 0 : undefined} />)}
        {watermark || (room && isRecap) ? <View pointerEvents="none" className="absolute left-3 top-3 rounded bg-graphite/80 px-2 py-1">
          <Text className="font-mono text-xs text-white">{moment.author && room ? moment.author+' · ' : ''}{clipTimestamp(moment.capturedAt)}</Text>
        </View> : !isRecap && <View pointerEvents="none" className="absolute left-3 top-3 gap-1 rounded-xl bg-graphite/80 px-3 py-2">
          <Text className="text-white">{new Date(moment.capturedAt).toLocaleTimeString('ru-RU', {hour:'2-digit',minute:'2-digit'})}</Text>
          {moment.location && <Text className="text-white">{moment.location}</Text>}
        </View>}
        <View className="absolute bottom-3 left-3">
          <MediaButton label="Предыдущий момент" disabled={index === 0} onPress={() => skipTo(index - 1)}><ChevronLeft color="white" size={22} /></MediaButton>
        </View>
        <View className="absolute bottom-3 self-center">
          <MediaButton label={showPause ? 'Пауза' : 'Воспроизвести'} onPress={togglePlayback}>
            {showPause ? <Pause color="white" size={20} /> : <Play color="white" size={20} />}
          </MediaButton>
        </View>
        <View className="absolute bottom-3 right-3">
          <MediaButton label="Следующий момент" disabled={!next} onPress={() => skipTo(index + 1)}><ChevronRight color="white" size={22} /></MediaButton>
        </View>
        {room && <View className="absolute inset-x-3 bottom-16">
          <RoomFeedback key={room+':'+moment.id} roomId={Number(room)} momentId={moment.id}
            atMs={Math.max(0,Math.min(progress,1))*moment.duration*1000} onOpenNotes={()=>setPlaying(false)} overlay />
        </View>}
      </View>
      <View className="flex-row flex-wrap gap-2">
        {!room && !capsule && <ShareToRoom key={moment.id} momentId={moment.id} onOpen={()=>setPlaying(false)} />}
        {!(room && isRecap) && <Choice label={watermark ? 'Скрыть дату и время' : 'Показать дату и время'} selected={watermark} onPress={() => setWatermark(!watermark)} />}
        {canExport && job.status !== 'running' && <>
          <Choice label="Экспорт клипа" selected={false} onPress={() => exportClips([moment])} />
          {isRecap && <Choice label="Экспорт подборки" selected onPress={() => exportClips(moments,audioMix)} />}
        </>}
      </View>
    </> : <Text className="text-muted dark:text-night-muted">{failed ? 'Не удалось открыть моменты' : 'Нет доступных моментов'}</Text>}
    {job.status === 'running' && <Text accessibilityRole="progressbar" accessibilityLabel="Экспорт видео"
      aria-valuemin={0} aria-valuemax={100} aria-valuenow={job.progress} className="text-muted dark:text-night-muted">Экспорт · {job.progress}%</Text>}
    {job.status === 'error' && <Text accessibilityRole="alert" className="text-muted dark:text-night-muted">{job.message}</Text>}
    {saveError && <Text accessibilityRole="alert" className="text-muted dark:text-night-muted">{saveError}</Text>}
    {!canExport && Platform.OS!=='web' && moment && <Text className="text-sm text-muted dark:text-night-muted">Экспорт доступен в нативной сборке MOMENTO.</Text>}
    {job.status === 'done' && <View className="flex-row flex-wrap gap-2">
      {job.result.alreadySaved || savedResult===job.result ?
        <Text accessibilityLiveRegion="polite" className="self-center text-ink dark:text-night-ink">{job.result.savedMessage}</Text> :
        <Choice label={job.result.saveLabel ?? `Скачать ${job.result.filename.endsWith('.mp4') ? 'MP4' : 'WebM'}`} selected onPress={() => {
          setSaveError(undefined);
          void Promise.resolve().then(job.result.save).then(()=>{if(job.result.savedMessage)setSavedResult(job.result);})
            .catch(error=>setSaveError(error instanceof Error ? error.message : 'Не удалось сохранить файл.'));
        }} />}
      {job.result.share && <Choice label="Поделиться" selected={false} onPress={() => {
        void job.result.share?.().catch(error => {
          if (!(error instanceof Error && error.name === 'AbortError')) setSaveError('Не удалось поделиться файлом.');
        });
      }} />}
    </View>}
  </Section>;
}
