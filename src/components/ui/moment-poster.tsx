import { Image as NativeImage } from 'expo-image';
import { makeMomentThumbnail, type MomentThumbnail } from '../../features/moment-thumbnail';
import { Play } from 'lucide-react-native';
import { useEffect, useState } from 'react';
import { Image, Platform, StyleSheet, View } from 'react-native';
import type { Moment } from '../../features/types';

// Diary rows can mount together. Keep only one thumbnail decoder active.
let thumbnailQueue = Promise.resolve();

export function MomentPoster({ poster, uri }: Pick<Moment, 'poster' | 'uri'>) {
  const [thumbnail, setThumbnail] = useState<MomentThumbnail['source']>();

  useEffect(() => {
    if (poster || !uri || Platform.OS === 'web') return;
    let active=true;
    let release:(()=>void)|undefined;
    setThumbnail(undefined);
    thumbnailQueue=thumbnailQueue.catch(()=>undefined).then(async()=>{
      if (!active) return;
      const frame=await makeMomentThumbnail(uri);
      if (!active) {frame?.release?.();return;}
      release=frame?.release;
      setThumbnail(frame?.source);
    });
    return ()=>{active=false;release?.();};
  }, [poster, uri]);

  if (poster) return <Image source={{uri:poster}} resizeMode="cover" style={StyleSheet.absoluteFill} />;
  if (thumbnail) return <NativeImage source={thumbnail} contentFit="cover" style={StyleSheet.absoluteFill} />;
  return <View style={[StyleSheet.absoluteFill, {alignItems:'center',justifyContent:'center'}]}>
    <Play color="white" size={20} />
  </View>;
}
