import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { VideoView, useVideoPlayer } from 'expo-video';
import { useCallback, useEffect, useState } from 'react';
import { Text, View } from 'react-native';
import { Choice } from '../components/ui/choice';
import { Section } from '../components/ui/section';
import { listMoments } from '../features/store';
import type { Moment } from '../features/types';

function Clip({ moment, onEnd }: { moment: Moment; onEnd: () => void }) {
  const player = useVideoPlayer(moment.uri, instance => { instance.play(); });
  useEffect(() => {
    const listener = player.addListener('playToEnd', onEnd);
    return () => listener.remove();
  }, [player, onEnd]);
  return <VideoView player={player} nativeControls style={{ width: '100%', height: 350 }} />;
}

export default function Player() {
  const router = useRouter();
  const { day } = useLocalSearchParams<{day: string}>();
  const [moments, setMoments] = useState<Moment[]>([]);
  const [index, setIndex] = useState(0);
  const [failed, setFailed] = useState(false);
  useFocusEffect(useCallback(() => {
    let active = true;
    listMoments().then(items => {
      if (!active) return;
      setIndex(0);
      setMoments(items.filter(item => new Date(item.capturedAt).toDateString() === day).reverse());
    }).catch(() => { if (active) setFailed(true); });
    return () => { active = false; setMoments([]); };
  }, [day]));
  const moment = moments[index];
  const advance = useCallback(() => setIndex(current => Math.min(current + 1, moments.length - 1)), [moments.length]);
  return <Section title="Моменты дня">
    <Choice label="К дневнику" selected={false} onPress={() => {
      if (router.canGoBack()) router.back();
      else router.replace('/');
    }} />
    {moment ? <>
      <Clip key={moment.id} moment={moment} onEnd={advance} />
      <Text className="text-ink dark:text-night-ink">Момент {index + 1} из {moments.length}</Text>
      <View className="flex-row flex-wrap gap-2">
        {index > 0 && <Choice label="Предыдущий" selected={false} onPress={() => setIndex(index - 1)} />}
        {index + 1 < moments.length && <Choice label="Следующий" selected onPress={() => setIndex(index + 1)} />}
      </View>
    </> : <Text className="text-muted dark:text-night-muted">{failed ? 'Не удалось открыть моменты' : 'Нет доступных моментов'}</Text>}
  </Section>;
}
