import { useFocusEffect } from 'expo-router';
import { useCallback, useRef, useState } from 'react';
import { Pressable, Text, View } from 'react-native';
import { reactions, type Reaction, type RoomFeedback as Feedback } from '../../features/room-social';
import { roomRepository, watchRoom } from '../../features/room-repository';
import { Choice } from './choice';
import { Field } from './field';

const empty: Feedback = { reaction:null, notes:[] };
export function RoomFeedback({ roomId, momentId, atMs, overlay=false, onOpenNotes }: {
  roomId:number; momentId:number; atMs?:number; overlay?:boolean; onOpenNotes?:()=>void;
}) {
  const [feedback,setFeedback]=useState(empty);
  const [ready,setReady]=useState(false);
  const [notesOpen,setNotesOpen]=useState(false);
  const [noteTime,setNoteTime]=useState(0);
  const [note,setNote]=useState('');
  const [error,setError]=useState('');
  const busy=useRef(false);
  useFocusEffect(useCallback(() => {
    let active=true;
    const load=()=>void roomRepository.readRoomFeedback(roomId,momentId).then(value => {
      if (active) { setFeedback(value); setError(''); setReady(true); }
    }).catch(() => { if (active) setError('Не удалось открыть реакции.'); });
    load();
    const unwatch=watchRoom(roomId,load);
    return () => {active=false;unwatch();};
  },[roomId,momentId]));
  async function save(change:()=>Promise<void>) {
    if (!ready || busy.current) return;
    busy.current=true;
    setError('');
    try {
      await change();
      setFeedback(await roomRepository.readRoomFeedback(roomId,momentId));
    } catch {setError('Не удалось сохранить изменение.');}
    finally {busy.current=false;}
  }
  function react(reaction:Reaction) {
    void save(()=>roomRepository.writeReaction(roomId,momentId,feedback.reaction===reaction?null:reaction));
  }
  return <View className={overlay?'gap-1 self-start rounded-2xl bg-graphite/85 px-1':'gap-1'}>
    <View className="flex-row flex-wrap">
      {reactions.map(item=><Pressable key={item.id} accessibilityRole="button"
        accessibilityLabel={item.label} aria-pressed={feedback.reaction===item.id}
        disabled={!ready} onPress={()=>react(item.id)}
        className={'min-h-11 min-w-11 items-center justify-center rounded-full '+(feedback.reaction===item.id?'bg-chip-active dark:bg-night-chip-active':'')}>
        <Text className={feedback.reaction===item.id?'text-lg text-on-brand dark:text-night-ink':
          overlay?'text-lg text-white':'text-lg text-ink dark:text-night-ink'}>{item.glyph}{feedback.counts?.[item.id] ? ' ' + feedback.counts[item.id] : ''}</Text>
      </Pressable>)}
      {atMs!==undefined && <Pressable accessibilityRole="button" accessibilityLabel="Заметки к моменту"
        aria-expanded={notesOpen} onPress={()=>{if(!notesOpen) { setNoteTime(atMs); onOpenNotes?.(); } setNotesOpen(!notesOpen);}}
        className="min-h-11 justify-center px-2"><Text className="font-semibold text-white">Заметки{feedback.notes.length>0 ? ' '+feedback.notes.length : ''}</Text></Pressable>}
    </View>
    {notesOpen && atMs!==undefined && <View className="gap-2 rounded-xl bg-paper p-2 dark:bg-night-surface">
      {feedback.notes.slice(-3).map(item=><Text key={item.id} className="text-sm text-ink dark:text-night-ink">
        {item.author ? item.author+' · ' : ''}{(item.atMs/1000).toFixed(1)} с · {item.text}
      </Text>)}
      <Field accessibilityLabel="Текст заметки" placeholder="Заметка" maxLength={120} value={note} onChangeText={setNote} />
      <Choice label="Сохранить заметку" selected={false} onPress={()=>{
        const text=note.trim();
        if (!text) return;
        void save(async()=>{ await roomRepository.addRoomNote(roomId,momentId,text,noteTime); setNote(''); });
      }} />
    </View>}
    {!!error && <Text accessibilityRole="alert" className={overlay?'text-white':'text-ink dark:text-night-ink'}>{error}</Text>}
  </View>;
}
