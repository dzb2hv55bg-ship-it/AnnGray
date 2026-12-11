import { Pressable, Text } from 'react-native';

export function Choice({ label, selected, onPress }: {
  label: string;
  selected: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ selected }}
      onPress={onPress}
      className={selected
        ? 'min-h-12 justify-center rounded-full bg-brand px-4 dark:bg-night-brand'
        : 'min-h-12 justify-center rounded-full bg-white px-4 dark:bg-night-surface'}
    >
      <Text className={selected ? 'font-semibold text-white dark:text-ink' : 'font-semibold text-ink dark:text-night-ink'}>
        {label}
      </Text>
    </Pressable>
  );
}
