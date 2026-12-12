import { Pressable, Text } from 'react-native';

export function Choice({ label, selected, onPress, chip = false }: {
  label: string;
  selected: boolean;
  chip?: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ selected }}
      onPress={onPress}
      className={'min-h-12 justify-center rounded-full px-4 ' + (selected
        ? (chip ? 'bg-chip-active dark:bg-night-chip-active' : 'bg-brand dark:bg-night-brand')
        : (chip ? 'bg-brand-soft dark:bg-night-chip' : 'bg-paper dark:bg-night-surface'))}
    >
      <Text className={selected ? 'font-semibold text-on-brand' + (chip ? ' dark:text-night-ink' : '') : 'font-semibold text-ink dark:text-night-ink'}>
        {label}
      </Text>
    </Pressable>
  );
}
