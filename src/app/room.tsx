import { avatarAccent, avatarAccents } from '../features/author-identity';
import * as Clipboard from 'expo-clipboard';
import * as Linking from 'expo-linking';
import { useFocusEffect, useLocalSearchParams, useRouter } from 'expo-router';
import { useCallback, useState } from 'react';
import { Modal, ScrollView, Text, View } from 'react-native';
import { MomentStrip } from '../components/ui/moment-strip';
import { RoomFeedback } from '../components/ui/room-feedback';
import { Choice } from '../components/ui/choice';
import { Section } from '../components/ui/section';
import { roomRepository, roomSyncStatus, watchRoom } from '../features/room-repository';
import type { RoomMoment } from '../features/room-social';
import type { Room } from '../features/types';

export default function RoomScreen() {
  const router = useRouter();
  const {id,invite} = useLocalSearchParams<{id?:string;invite?:string}>();
  const [room,setRoom] = useState<Room>();
  const [clips,setClips] = useState<RoomMoment[]>([]);
  const [loaded,setLoaded] = useState(false);
  const [failed,setFailed] = useState(false);
  const [code,setCode] = useState('');
  const [status,setStatus]=useState<ReturnType<typeof roomSyncStatus>>('local');
  const [notice,setNotice] = useState('');
  useFocusEffect(useCallback(() => {
    let active=true;
    let unwatch:()=>void=()=>{};
    setLoaded(false);
    setFailed(false);
    async function load() {
      const match=invite ? await roomRepository.findRoomByInvite(invite) :
        (await roomRepository.listRooms()).find(item=>String(item.id)===id);
      const moments=match ? await roomRepository.listRoomMoments(match.id) : [];
      if (!active) return;
      setRoom(match);setClips(moments);setLoaded(true);
      if (match) {
        setStatus(roomSyncStatus(match.id));
        unwatch=watchRoom(match.id,()=>{
          if (!active) return;
          setStatus(roomSyncStatus(match.id));
          void Promise.all([roomRepository.listRooms(),roomRepository.listRoomMoments(match.id)]).then(([rooms,items])=>{
            if (active) {setRoom(rooms.find(item=>item.id===match.id));setClips(items);}
          }).catch(()=>undefined);
        });
      }
    }
    void load().catch(()=>{if(active){setFailed(true);setLoaded(true);}});
    return ()=>{active=false;unwatch();};
  },[id,invite]));
  const today=new Date();
  today.setHours(0,0,0,0);
  const tomorrow=new Date(today);
  tomorrow.setDate(today.getDate()+1);
  const week=new Date(today);
  week.setDate(today.getDate()-6);
  const authors=[...new Map(clips.filter(item=>item.postedAt>=+today && item.postedAt<+tomorrow).map(item=>[item.authorKey??item.author,item])).values()];
  function recap(period:'day'|'week', from:Date) {
    if (room) router.push({pathname:'/player',params:{room:String(room.id),recap:period,from:String(+from)}});
  }
  function copy(value:string) {
    void Clipboard.setStringAsync(value).then(success=>setNotice(success?'Скопировано.':'Не удалось скопировать.')).catch(()=>setNotice('Не удалось скопировать.'));
  }
  return <Section title={room?.name ?? 'Комната'}>
    <View className="flex-row flex-wrap gap-2">
      <Choice label="Назад" selected={false} onPress={()=>router.canGoBack()?router.back():router.replace('/rooms')} />
      {room && <Choice label="Приглашение" selected={false} onPress={()=>{
        setNotice('');
        void roomRepository.roomInvite(room.id).then(setCode).catch(()=>setNotice('Не удалось открыть приглашение.'));
      }} />}
    </View>
    {room && <Text accessibilityLiveRegion="polite" className="text-sm text-muted dark:text-night-muted">
      {{local:'На этом устройстве',offline:'Локально · ждём синхронизацию',syncing:'Синхронизация…',synced:'Синхронизировано',unavailable:'Доступ к общей комнате недоступен'}[status]}
    </Text>}
    {!!notice && !code && <Text accessibilityLiveRegion="polite" className="text-muted dark:text-night-muted">{notice}</Text>}
    {authors.length>0 && <ScrollView horizontal showsHorizontalScrollIndicator={false} accessibilityLabel="Авторы моментов сегодня">
      <View className="flex-row gap-3">
        {authors.map(item=>{
          const swatch=avatarAccents[avatarAccent(item.avatarColor)];
          return <View key={item.authorKey??item.author} className="w-16 items-center gap-1">
            <View className="h-11 w-11 items-center justify-center rounded-full" style={{backgroundColor:swatch.background}}>
              <Text className="font-semibold" style={{color:swatch.foreground}}>{item.author.replace(/^@/,'').slice(0,2).toUpperCase()}</Text>
            </View>
            <Text numberOfLines={1} className="max-w-full text-xs text-muted dark:text-night-muted">{item.author}</Text>
          </View>;
        })}
      </View>
    </ScrollView>}
    {clips.some(item=>item.capturedAt>=+week && item.capturedAt<+tomorrow) && <View className="gap-2">
      {clips.some(item=>item.capturedAt>=+today && item.capturedAt<+tomorrow) && <Choice label="Смотреть подборку комнаты" selected onPress={()=>recap('day',today)} />}
      <View className="self-start"><Choice label="Смотреть неделю" selected={false} onPress={()=>recap('week',week)} /></View>
    </View>}
    {failed ? <Text accessibilityRole="alert" className="text-ink dark:text-night-ink">Не удалось открыть комнату.</Text> :
      !loaded ? <Text className="text-muted dark:text-night-muted">Загрузка…</Text> :
      !room ? <Text accessibilityRole="alert" className="text-ink dark:text-night-ink">Комната недоступна на этом устройстве.</Text> :
      clips.length ? <MomentStrip moments={clips} large footer={clip=><RoomFeedback roomId={room.id} momentId={clip.id} />}
        onOpen={clip=>router.push({pathname:'/player',params:{room:String(room.id),clip:String(clip)}})} /> :
      <Text className="text-ink dark:text-night-ink">В комнате пока нет клипов.</Text>}
    <Modal visible={!!code} transparent animationType="fade" onRequestClose={()=>{setCode('');setNotice('');}}>
      <View className="flex-1 justify-end bg-graphite/70 p-4 pb-10">
        <View className="gap-3 rounded-3xl bg-paper p-4 dark:bg-night-surface" accessibilityViewIsModal>
          <Text accessibilityRole="header" className="text-xl font-semibold text-ink dark:text-night-ink">Приглашение</Text>
          <Text className="text-muted dark:text-night-muted">{status==='local' ? 'Код и ссылка открывают комнату в этом хранилище.' : status==='synced' ? 'Отправь ссылку или код другу.' : 'Приглашение заработает после синхронизации комнаты.'}</Text>
          <Text selectable className="text-ink dark:text-night-ink">{code}</Text>
          <Choice label="Копировать код" selected onPress={()=>copy(code)} />
          <Choice label="Копировать ссылку" selected={false} onPress={()=>copy(Linking.createURL('/room',{queryParams:{invite:code}}))} />
          {!!notice && <Text accessibilityLiveRegion="polite" className="text-muted dark:text-night-muted">{notice}</Text>}
          <Choice label="Закрыть" selected={false} onPress={()=>{setCode('');setNotice('');}} />
        </View>
      </View>
    </Modal>
  </Section>;
}
