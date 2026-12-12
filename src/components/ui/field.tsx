import { useColorScheme } from 'nativewind';
import { TextInput, type TextInputProps } from 'react-native';
import colors from '../../features/colors.json';

export function Field(props: TextInputProps) {
  const dark=useColorScheme().colorScheme==='dark';
  return <TextInput className="min-h-12 rounded-xl border border-outline px-3 text-ink dark:border-night-outline dark:text-night-ink"
    placeholderTextColor={dark ? colors['night-muted'] : colors.muted} {...props} />;
}
