import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { VideoView, useVideoPlayer } from 'expo-video';
import { useCallback, useEffect, useState } from 'react';
import { Image, Text, View } from 'react-native';
import { Choice } from '../components/ui/choice';
import { Section } from '../components/ui/section';
import { listCapsules, listMoments } from '../features/store';
import type { Moment } from '../features/types';

function Clip({ moment, onEnd, setProgress }: { moment: Moment; onEnd: () => void; setProgress: (value: number) => void }) {
  const player = useVideoPlayer(moment.uri, instance => {
    instance.timeUpdateEventInterval = 0.15;
    instance.play();
  });
  const [playing, setPlaying] = useState(true);
  useEffect(() => {
    const end = player.addListener('playToEnd', onEnd);
    const time = player.addListener('timeUpdate', event => setProgress(event.currentTime / moment.duration));
    const state = player.addListener('playingChange', event => setPlaying(event.isPlaying));
    return () => { end.remove(); time.remove(); state.remove(); };
  }, [player, moment.duration, setProgress, onEnd]);
  return <>
    <VideoView player={player} nativeControls={false} style={{width:'100%',height:350}} />
    <Choice label={playing ? 'Пауза' : 'Воспроизвести'} selected onPress={() => {
      if (playing) player.pause();
      else {
        if (player.currentTime >= moment.duration - 0.1) player.currentTime = 0;
        player.play();
      }
    }} />
  </>;
}

export default function Player() {
  const router = useRouter();
  const { day, room, clip, capsule } = useLocalSearchParams<{day?: string; room?: string; clip?: string; capsule?: string}>();
  const [moments, setMoments] = useState<Moment[]>([]);
  const [index, setIndex] = useState(0);
  const [progress, setProgress] = useState(0);
  const [failed, setFailed] = useState(false);
  const select = useCallback((value: number) => { setIndex(value); setProgress(0); }, []);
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
    <Choice label="Назад" selected={false} onPress={() => {
      if (router.canGoBack()) router.back();
      else router.replace('/');
    }} />
    {moment ? <>
      <View className="flex-row gap-1" accessibilityLabel={`Момент ${index + 1} из ${moments.length}`}>
        {moments.map((item, position) => <View key={item.id} className="h-1 flex-1 overflow-hidden rounded bg-brand-soft dark:bg-night-surface">
          <View className="h-full bg-brand dark:bg-night-brand" style={{width:`${(position < index ? 1 : position === index ? Math.min(1, Math.max(moment.poster ? .42 : progress, 0)) : 0) * 100}%`}} />
        </View>)}
      </View>
      <View className="relative overflow-hidden rounded-3xl bg-night-surface">
        {moment.poster ? <Image accessibilityLabel="Кадр из момента" source={{uri:moment.poster}}
          resizeMode="cover" style={{width:'100%',height:350}} /> :
          <Clip key={moment.id} moment={moment} onEnd={advance} setProgress={setProgress} />}
        <View pointerEvents="none" className="absolute left-3 top-3 gap-1 rounded-xl bg-graphite px-3 py-2">
          <Text className="text-white">{new Date(moment.capturedAt).toLocaleTimeString('ru-RU', {hour:'2-digit',minute:'2-digit'})}</Text>
          {moment.location && <Text className="text-white">{moment.location}</Text>}
        </View>
      </View>
      <View className="flex-row flex-wrap gap-2">
        {index > 0 && <Choice label="Предыдущий" selected={false} onPress={() => select(index - 1)} />}
        {moment.poster && <Choice label={progress === 0 ? 'Пауза' : 'Воспроизвести'} selected onPress={() => setProgress(progress === 0 ? 1 : 0)} />}
        {index + 1 < moments.length && <Choice label="Следующий" selected onPress={() => select(index + 1)} />}
      </View>
      <Text className="text-muted dark:text-night-muted">Момент {index + 1} из {moments.length}</Text>
    </> : <Text className="text-muted dark:text-night-muted">{failed ? 'Не удалось открыть моменты' : 'Нет доступных моментов'}</Text>}
  </Section>;
}
