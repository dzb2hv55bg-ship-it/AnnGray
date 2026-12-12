import type { PropsWithChildren } from 'react';
import { Text, View } from 'react-native';
import Animated, { FadeIn, ReduceMotion } from 'react-native-reanimated';
import { Screen } from './screen';

export function Section({ title, children }: PropsWithChildren<{ title: string }>) {
  return (
    <Screen>
      <Animated.View entering={FadeIn.duration(180).reduceMotion(ReduceMotion.System)}>
        <View className="mx-auto w-full max-w-xl gap-4 px-5 pb-8 pt-4">
          <Text accessibilityRole="header" className="text-4xl font-bold text-ink dark:text-night-ink">{title}</Text>
          {children}
        </View>
      </Animated.View>
    </Screen>
  );
}
