import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { VideoView, useVideoPlayer } from 'expo-video';
import { useCallback, useEffect, useState } from 'react';
import { Image, Platform, StyleSheet, Text, View } from 'react-native';
import { ChevronLeft, ChevronRight, Heart, Pause, Play } from 'lucide-react-native';
import { FilmFrame } from '../components/ui/film-frame';
import { MediaButton } from '../components/ui/media-button';
import { Choice } from '../components/ui/choice';
import { Section } from '../components/ui/section';
import { listCapsules, listMoments } from '../features/store';
import type { Moment } from '../features/types';

function Clip({ moment, onEnd, setProgress }: { moment: Moment; onEnd: () => void; setProgress: (value: number) => void }) {
  const player = useVideoPlayer(moment.uri, instance => {
    instance.timeUpdateEventInterval = 0.15;
    if (Platform.OS !== 'web') instance.play();
  });
  const [playing, setPlaying] = useState(Platform.OS !== 'web');
  useEffect(() => {
    const end = player.addListener('playToEnd', onEnd);
    const time = player.addListener('timeUpdate', event => setProgress(event.currentTime / moment.duration));
    const state = player.addListener('playingChange', event => setPlaying(event.isPlaying));
    return () => { end.remove(); time.remove(); state.remove(); };
  }, [player, moment.duration, setProgress, onEnd]);
  return <>
    <FilmFrame filterId={moment.filterId}>
      <VideoView player={player} nativeControls={false} contentFit="contain" surfaceType="textureView" style={[StyleSheet.absoluteFill,{width:'100%',height:'100%'}]} />
    </FilmFrame>
    <View className="absolute bottom-3 self-center"><MediaButton label={playing ? 'Пауза' : 'Воспроизвести'} onPress={() => {
      if (playing) player.pause();
      else {
        if (player.currentTime >= moment.duration - 0.1) player.currentTime = 0;
        player.play();
      }
    }}>{playing ? <Pause color="white" size={20} /> : <Play color="white" size={20} />}</MediaButton></View>
  </>;
}

export default function Player() {
  const router = useRouter();
  const { day, room, clip, capsule } = useLocalSearchParams<{day?: string; room?: string; clip?: string; capsule?: string}>();
  const [moments, setMoments] = useState<Moment[]>([]);
  const [index, setIndex] = useState(0);
  const [progress, setProgress] = useState(0);
  const [previewHearts, setPreviewHearts] = useState<Record<number, boolean>>({});
  const [demoPlaying, setDemoPlaying] = useState(true);
  const [failed, setFailed] = useState(false);
  const select = useCallback((value: number) => { setIndex(value); setProgress(0); setDemoPlaying(true); }, []);
  useFocusEffect(useCallback(() => {
    let active = true;
    const load = async () => {
      if (capsule) {
        const match = (await listCapsules()).find(item => String(item.id) === capsule);
        return !match || match.unlockAt > Date.now() ? [] : (await listMoments()).filter(item => item.id === match.momentId);
      }
      return (await listMoments()).filter(item => room ? String(item.roomId) === room :
        new Date(item.capturedAt).toDateString() === day).reverse();
    };
    load().then(items => {
      if (!active) return;
      setFailed(false);
      select(Math.max(0, items.findIndex(item => String(item.id) === clip)));
      setMoments(items);
    }).catch(() => { if (active) setFailed(true); });
    return () => { active = false; setMoments([]); };
  }, [day, room, clip, capsule, select]));
  const moment = moments[index];
  const advance = useCallback(() => {
    if (index + 1 < moments.length) select(index + 1);
    else setProgress(1);
  }, [index, moments.length, select]);
  return <Section title={room ? 'Моменты комнаты' : 'Моменты дня'}>
    <View className="self-start"><Choice label="Назад" selected={false} onPress={() => {
      if (router.canGoBack()) router.back();
      else router.replace('/');
    }} /></View>
    {moment ? <>
      <View className="flex-row gap-1" accessibilityLabel={`Момент ${index + 1} из ${moments.length}`}>
        {moments.map((item, position) => <View key={item.id} className="h-1 flex-1 overflow-hidden rounded bg-brand-soft dark:bg-night-surface">
          <View className="h-full bg-brand dark:bg-night-brand" style={{width:`${(position < index ? 1 : position === index ? Math.min(1, Math.max(!moment.uri && moment.poster ? .42 : progress, 0)) : 0) * 100}%`}} />
        </View>)}
      </View>
      <View className="relative aspect-[9/16] max-h-[560px] w-full overflow-hidden rounded-3xl bg-night-surface">
        {!moment.uri && moment.poster ? <FilmFrame filterId={moment.filterId}>
          <Image accessibilityLabel="Кадр из момента" source={{uri:moment.poster}} resizeMode="cover" style={StyleSheet.absoluteFill} />
        </FilmFrame> :
          <Clip key={moment.id} moment={moment} onEnd={advance} setProgress={setProgress} />}
        <View pointerEvents="none" className="absolute left-3 top-3 gap-1 rounded-xl bg-graphite/80 px-3 py-2">
          <Text className="text-white">{new Date(moment.capturedAt).toLocaleTimeString('ru-RU', {hour:'2-digit',minute:'2-digit'})}</Text>
          {moment.location && <Text className="text-white">{moment.location}</Text>}
        </View>
        {room && !moment.uri && moment.poster && <View className="absolute right-3 top-3">
          <MediaButton label={previewHearts[moment.id] ? 'Убрать реакцию' : 'Поставить реакцию'}
            onPress={() => setPreviewHearts(value => ({...value, [moment.id]: !value[moment.id]}))}>
            <Heart color="white" fill={previewHearts[moment.id] ? 'white' : 'none'} size={22} />
          </MediaButton>
        </View>}
        <View className="absolute bottom-3 left-3">
          <MediaButton label="Предыдущий момент" disabled={index === 0} onPress={() => select(index - 1)}><ChevronLeft color="white" size={22} /></MediaButton>
        </View>
        {!moment.uri && moment.poster && <View className="absolute bottom-3 self-center">
          <MediaButton label={demoPlaying ? 'Пауза' : 'Воспроизвести'} onPress={() => setDemoPlaying(value => !value)}>
            {demoPlaying ? <Pause color="white" size={20} /> : <Play color="white" size={20} />}
          </MediaButton>
        </View>}
        <View className="absolute bottom-3 right-3">
          <MediaButton label="Следующий момент" disabled={index + 1 >= moments.length} onPress={() => select(index + 1)}><ChevronRight color="white" size={22} /></MediaButton>
        </View>
      </View>
    </> : <Text className="text-muted dark:text-night-muted">{failed ? 'Не удалось открыть моменты' : 'Нет доступных моментов'}</Text>}
  </Section>;
}
