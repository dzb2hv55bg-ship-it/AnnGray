import { useState } from 'react';
import { Modal, ScrollView, Text, View } from 'react-native';
import { roomRepository } from '../../features/room-repository';
import type { Room } from '../../features/types';
import { Choice } from './choice';

export function ShareToRoom({momentId,onOpen}:{momentId:number;onOpen:()=>void}) {
  const [rooms,setRooms]=useState<Room[]|null>(null);
  const [notice,setNotice]=useState('');
  const [busy,setBusy]=useState(false);
  return <>
    <Choice label="Добавить в комнату" selected={false} onPress={()=>{
      onOpen();
      setNotice('');
      void roomRepository.listRooms().then(setRooms).catch(()=>setNotice('Не удалось открыть список комнат.'));
    }} />
    {!!notice && !rooms && <Text accessibilityLiveRegion="polite" className="text-muted dark:text-night-muted">{notice}</Text>}
    <Modal visible={rooms!==null} transparent animationType="fade" onRequestClose={()=>{if(!busy)setRooms(null);}}>
      <View className="flex-1 justify-end bg-graphite/70 p-4 pb-10">
        <View className="max-h-[70%] gap-3 rounded-3xl bg-paper p-4 dark:bg-night-surface" accessibilityViewIsModal>
          <Text accessibilityRole="header" className="text-xl font-semibold text-ink dark:text-night-ink">Добавить в комнату</Text>
          {!rooms?.length && <Text className="text-muted dark:text-night-muted">Сначала создай комнату.</Text>}
          <ScrollView>
            <View className="gap-2">
              {rooms?.map(room=><Choice key={room.id} label={room.name} selected={false} onPress={()=>{
                if (busy) return;
                setBusy(true);
                void roomRepository.shareMoment(room.id,momentId).then(()=>{
                  setRooms(null);setNotice('Момент добавлен в «'+room.name+'».');
                }).catch(()=>setNotice('Не удалось добавить момент.')).finally(()=>setBusy(false));
              }} />)}
            </View>
          </ScrollView>
          {!!notice && rooms && <Text accessibilityLiveRegion="polite" className="text-muted dark:text-night-muted">{notice}</Text>}
          <Choice label="Закрыть" selected={false} onPress={()=>{if(!busy)setRooms(null);}} />
        </View>
      </View>
    </Modal>
  </>;
}
