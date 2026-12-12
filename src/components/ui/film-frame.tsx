import type { PropsWithChildren } from 'react';
import { Platform, StyleSheet, View, type ViewStyle } from 'react-native';
import { clipGrade, type FilmPreset } from '../../features/camera-presets';

export function FilmFrame({ filterId, children }: PropsWithChildren<{ filterId?: FilmPreset }>) {
  const { tint, webFilter } = clipGrade(filterId);
  const transform = Platform.OS === 'web' && webFilter ? { filter: webFilter } as ViewStyle : undefined;
  return <View pointerEvents="none" style={StyleSheet.absoluteFill}>
    <View style={[StyleSheet.absoluteFill, transform]}>{children}</View>
    {!!tint && tint !== 'transparent' && <View style={[StyleSheet.absoluteFill, {backgroundColor:tint}]} />}
  </View>;
}
