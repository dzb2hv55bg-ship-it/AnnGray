import type { PropsWithChildren } from 'react';
import { Text, View } from 'react-native';
import { Screen } from './screen';
import Animated, { FadeIn, ReduceMotion } from 'react-native-reanimated';

export function Section({ title, children }: PropsWithChildren<{ title: string }>) {
  return (
    <Screen>
      <Animated.View entering={FadeIn.duration(180).reduceMotion(ReduceMotion.System)} className="mx-auto w-full max-w-xl gap-6 px-5 pb-8 pt-4">
        <Text className="text-sm font-bold tracking-widest text-brand dark:text-night-brand">MOMENTO</Text>
        <Text accessibilityRole="header" className="text-4xl font-bold text-ink dark:text-night-ink">{title}</Text>
        {children}
      </Animated.View>
    </Screen>
  );
}
