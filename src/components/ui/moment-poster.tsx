import { Image as NativeImage } from 'expo-image';
import { createVideoPlayer, type VideoThumbnail } from 'expo-video';
import { Play } from 'lucide-react-native';
import { useEffect, useState } from 'react';
import { Image, Platform, StyleSheet, View } from 'react-native';
import type { Moment } from '../../features/types';

// Diary rows can mount together. Keep only one thumbnail decoder active.
let thumbnailQueue = Promise.resolve();

export function MomentPoster({ poster, uri }: Pick<Moment, 'poster' | 'uri'>) {
  const [thumbnail, setThumbnail] = useState<VideoThumbnail>();

  useEffect(() => {
    if (poster || !uri || Platform.OS === 'web') return;
    let active = true;
    thumbnailQueue = thumbnailQueue.catch(() => undefined).then(async () => {
      if (!active) return;
      let player: ReturnType<typeof createVideoPlayer> | undefined;
      try {
        player = createVideoPlayer(null);
        await player.replaceAsync(uri);
        if (!active) return;
        const [frame] = await player.generateThumbnailsAsync(0.25, { maxWidth:320, maxHeight:400 });
        if (active) setThumbnail(frame);
      } catch {
        // Missing or unreadable clips retain the play placeholder.
      } finally {
        player?.release();
      }
    });
    return () => { active = false; };
  }, [poster, uri]);

  if (poster) return <Image source={{uri:poster}} resizeMode="cover" style={StyleSheet.absoluteFill} />;
  if (thumbnail) return <NativeImage source={thumbnail} contentFit="cover" style={StyleSheet.absoluteFill} />;
  return <View style={[StyleSheet.absoluteFill, {alignItems:'center',justifyContent:'center'}]}>
    <Play color="white" size={20} />
  </View>;
}
