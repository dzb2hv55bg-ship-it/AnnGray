import { useColorScheme } from 'nativewind';
import { useAudioPlayer } from 'expo-audio';
import { Music2 } from 'lucide-react-native';
import { useEffect, useState } from 'react';
import { Modal, Platform, Pressable, ScrollView, Text, View } from 'react-native';
import { openRecapAudio } from '../../features/recap-audio-assets';
import { recapBalances, recapTracks, type RecapAudioMix } from '../../features/recap-audio';
import colors from '../../features/colors.json';
import { Choice } from './choice';

export function useVolumeRamp(player:{volume:number}, target:number, milliseconds=100) {
  useEffect(()=>{
    const initial=player.volume;
    if (Math.abs(initial-target)<0.002) return;
    const start=performance.now();
    let frame=0;
    function tick(now:number) {
      const t=Math.max(0,Math.min(1,(now-start)/milliseconds));
      player.volume=initial+(target-initial)*t;
      if (t<1) frame=requestAnimationFrame(tick);
    }
    frame=requestAnimationFrame(tick);
    return ()=>cancelAnimationFrame(frame);
  },[player,target,milliseconds]);
}

export function RecapMusic({ asset, play, volume }: {asset:number;play:boolean;volume:number}) {
  const player=useAudioPlayer(null);
  const [ready,setReady]=useState(false);
  const [failed,setFailed]=useState(false);
  useEffect(()=>{
    let active=true;
    let release:(()=>void)|undefined;
    void openRecapAudio(asset).then(result=>{
      if (!active) {result.release?.();return;}
      release=result.release;
      player.replace(result.source);
      player.loop=true;
      player.volume=0;
      setReady(true);
    }).catch(()=>{if(active)setFailed(true);});
    return ()=>{
      active=false;
      // The Expo Audio web hook only auto-disposes its download-first path.
      if (Platform.OS==='web') player.remove();
      release?.();
    };
  },[asset,player]);
  useVolumeRamp(player,ready&&play?volume:0,160);
  useEffect(()=>{
    if (!ready) return;
    if (play) player.play();
    else player.pause();
  },[play,player,ready]);
  return failed ? <Text accessibilityRole="alert" className="text-muted dark:text-night-muted">Не удалось загрузить дорожку.</Text> : null;
}

export function RecapSoundtrackControl({ mix, onChange }: {mix:RecapAudioMix;onChange:(mix:RecapAudioMix)=>void}) {
  const [open,setOpen]=useState(false);
  const dark=useColorScheme().colorScheme==='dark';
  return <>
    <Pressable accessibilityRole="button" accessibilityLabel="Звук подборки" aria-expanded={open}
      onPress={()=>setOpen(true)} className="min-h-12 flex-row items-center gap-2 rounded-full bg-paper px-4 dark:bg-night-surface">
      <Music2 size={16} color={dark ? colors['night-brand'] : colors.brand} />
      <Text className="font-semibold text-ink dark:text-night-ink">{recapTracks[mix.track].label}</Text>
    </Pressable>
    <Modal visible={open} transparent animationType="fade" onRequestClose={()=>setOpen(false)}>
      <View className="flex-1 justify-end bg-graphite/70 p-4 pb-10">
        <View className="max-h-[78%] gap-3 rounded-3xl bg-paper p-4 dark:bg-night-surface" accessibilityViewIsModal>
          <Text accessibilityRole="header" className="text-xl font-semibold text-ink dark:text-night-ink">Звук подборки</Text>
          <ScrollView>
            <View className="gap-2">
              {(Object.keys(recapTracks) as RecapAudioMix['track'][]).map(track=>
                <Choice key={track} label={recapTracks[track].label} selected={track===mix.track}
                  onPress={()=>onChange({...mix,track})} />)}
              {mix.track!=='original' && <>
                <Text accessibilityRole="header" className="mt-2 text-base font-semibold text-ink dark:text-night-ink">Баланс</Text>
                {(Object.keys(recapBalances) as RecapAudioMix['balance'][]).map(balance=>
                  <Choice key={balance} label={recapBalances[balance].label} selected={balance===mix.balance}
                    onPress={()=>onChange({...mix,balance})} />)}
              </>}
            </View>
          </ScrollView>
          <View className="self-start"><Choice label="Готово" selected={false} onPress={()=>setOpen(false)} /></View>
        </View>
      </View>
    </Modal>
  </>;
}
