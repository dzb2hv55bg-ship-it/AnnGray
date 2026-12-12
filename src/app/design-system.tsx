import { useColorScheme } from 'nativewind';
import colors from '../features/colors.json';
import { Text, View } from 'react-native';
import { Section } from '../components/ui/section';
import { icons } from '../features/icons';

const labels: Record<keyof typeof colors, string> = {
  canvas: 'Фон · светлая', paper: 'Поверхность · светлая', ink: 'Текст · светлая',
  muted: 'Вторичный · светлая', brand: 'Акцент · светлая', 'brand-soft': 'Чип · светлая',
  'chip-active': 'Выбранный чип · светлая', 'nav-muted': 'Иконки · светлая', outline: 'Обводка · светлая',
  'night-chip': 'Чип · тёмная', 'night-chip-active': 'Выбранный чип · тёмная', 'night-nav-muted': 'Иконки · тёмная', 'night-outline': 'Обводка · тёмная', 'on-brand': 'Текст на акценте',
  graphite: 'Фон · тёмная', 'night-surface': 'Поверхность · тёмная', 'night-ink': 'Текст · тёмная',
  'night-muted': 'Вторичный · тёмная', 'night-brand': 'Акцент · тёмная',
};
const tokens = (Object.keys(labels) as Array<keyof typeof colors>).map(key => [labels[key], colors[key]] as const);

export default function DesignSystem() {
  const dark = useColorScheme().colorScheme === 'dark';
  return <Section title="Дизайн-система">
    <View className="flex-row flex-wrap gap-2">
      {tokens.map(([name, color]) => <View key={name}
        className="w-[30%] gap-1">
        <View className="h-7 rounded-lg border border-outline dark:border-night-outline" style={{ backgroundColor: color }} />
        <Text className="text-xs text-ink dark:text-night-ink">{name}</Text>
        <Text className="text-xs text-muted dark:text-night-muted">{color}</Text>
      </View>)}
    </View>
    <View className="flex-row flex-wrap gap-3">
      {Object.entries(icons).map(([name, Icon]) => <View key={name} className="w-[21%] items-center gap-2">
        <Icon size={24} color={dark ? colors['night-brand'] : colors.brand} />
        <Text className="text-xs text-ink dark:text-night-ink">{name}</Text>
      </View>)}
    </View>
  </Section>;
}
