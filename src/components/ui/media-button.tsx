import type { ReactNode } from 'react';
import { Pressable } from 'react-native';

export function MediaButton({ label, onPress, children, disabled }: {
  label: string;
  onPress: () => void;
  children: ReactNode;
  disabled?: boolean;
}) {
  return <Pressable accessibilityRole="button" accessibilityLabel={label} disabled={disabled}
    accessibilityState={{ disabled }} onPress={onPress}
    className="h-12 w-12 items-center justify-center rounded-full bg-graphite/80 active:opacity-70 disabled:opacity-40">
    {children}
  </Pressable>;
}
