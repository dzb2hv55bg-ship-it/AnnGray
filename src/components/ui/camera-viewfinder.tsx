import { useColorScheme } from 'nativewind';
import { Aperture, Grid2X2, RotateCcw, Zap, ZapOff, Mic, MicOff } from 'lucide-react-native';
import { useEffect, useState, type ReactNode } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import Animated, { ReduceMotion, useAnimatedProps, useAnimatedStyle, useSharedValue, withTiming } from 'react-native-reanimated';
import Svg, { Circle } from 'react-native-svg';
import colors from '../../features/colors.json';
import { clipDurations, filmPresets, type CapturePhase, type ClipDuration, type FilmPreset } from '../../features/camera-presets';
import { MediaButton } from './media-button';

const AnimatedCircle = Animated.createAnimatedComponent(Circle);
const ringLength = 2 * Math.PI * 32;
const white = '#FFFFFF';

type Props = {
  children?: ReactNode;
  destination?: ReactNode;
  phase: CapturePhase;
  startedAt: number;
  duration: ClipDuration;
  onDuration: (duration: ClipDuration) => void;
  preset: FilmPreset;
  onPreset: (preset: FilmPreset) => void;
  onRecord: () => void;
  ready: boolean;
  onFlip?: () => void;
  onTorch?: () => void;
  torch?: boolean;
  onZoom?: () => void;
  zoomLabel?: string;
  onSound?: () => void;
  sound?: boolean;
  message?: string;
  mock?: boolean;
};

export function CameraViewfinder({
  children, destination, phase, startedAt, duration, onDuration, preset, onPreset, onRecord,
  ready, onFlip, onTorch, torch, onZoom, zoomLabel, onSound, sound, message, mock,
}: Props) {
  const dark = useColorScheme().colorScheme === 'dark';
  const accent = dark ? colors['night-brand'] : colors.brand;
  const activeChip = dark ? colors['night-chip-active'] : colors['chip-active'];
  const inactiveChip = dark ? colors['night-chip'] : colors['brand-soft'];
  const [grid, setGrid] = useState(false);
  const [filtersOpen, setFiltersOpen] = useState(false);
  const [elapsed, setElapsed] = useState(0);
  const progress = useSharedValue(0);
  const morph = useSharedValue(0);
  const busy = phase !== 'idle';
  useEffect(() => {
    morph.value = withTiming(busy ? 1 : 0, { duration: 160, reduceMotion: ReduceMotion.System });
    if (phase !== 'recording') {
      progress.value = phase === 'saving' ? 1 : 0;
      return;
    }
    const update = () => setElapsed(Math.min(duration, Math.max(0, (Date.now() - startedAt) / 1000)));
    update();
    const remaining = Math.max(0, duration * 1000 - (Date.now() - startedAt));
    progress.value = 1 - remaining / (duration * 1000);
    progress.value = withTiming(1, { duration: remaining });
    const timer = setInterval(update, 100);
    return () => clearInterval(timer);
  }, [busy, duration, morph, phase, progress, startedAt]);

  const ringProps = useAnimatedProps(() => ({ strokeDashoffset: ringLength * (1 - progress.value) }));
  const shutterStyle = useAnimatedStyle(() => ({
    width: 52 - morph.value * 24,
    height: 52 - morph.value * 24,
    borderRadius: 26 - morph.value * 19,
  }));

  return <SafeAreaView edges={['top', 'left', 'right']} className="flex-1 bg-canvas dark:bg-graphite">
    <View className="mx-auto w-full max-w-xl flex-1 px-2 pb-2 pt-2">
      <View className="relative flex-1 overflow-hidden rounded-3xl bg-night-surface">
        {children}
        {grid && <View pointerEvents="none" style={StyleSheet.absoluteFill}>
          {[33.33, 66.67].map(position => <View key={position} style={{
            position: 'absolute', top: `${position}%`, left: 0, right: 0, height: 1, backgroundColor: 'rgba(255,255,255,0.35)',
          }} />)}
          {[33.33, 66.67].map(position => <View key={position} style={{
            position: 'absolute', left: `${position}%`, top: 0, bottom: 0, width: 1, backgroundColor: 'rgba(255,255,255,0.35)',
          }} />)}
        </View>}
        <View className="absolute inset-x-2 top-2 flex-row items-start justify-between gap-1">
          <View className="flex-1">{destination}</View>
          <View className="flex-row gap-1">
            {onTorch && <MediaButton label={torch ? 'Выключить фонарь' : 'Включить фонарь'} disabled={busy || !ready}
              onPress={onTorch}>{torch ? <Zap size={19} color={accent} /> : <ZapOff size={19} color={white} />}</MediaButton>}
            <MediaButton label={grid ? 'Скрыть сетку' : 'Показать сетку'} onPress={() => setGrid(value => !value)}>
              <Grid2X2 size={19} color={grid ? accent : white} />
            </MediaButton>
            {onFlip && <MediaButton label="Переключить камеру" disabled={busy || !ready} onPress={onFlip}>
              <RotateCcw size={19} color={white} />
            </MediaButton>}
          </View>
        </View>

        {busy && <View pointerEvents="none" className="absolute top-16 self-center rounded-full bg-graphite/80 px-4 py-2">
          <Text className="font-semibold tabular-nums text-white" accessibilityLiveRegion={phase === 'saving' ? 'polite' : 'none'}>
            {phase === 'saving' ? 'Сохраняем…' : `●  0:0${Math.floor(elapsed)} / 0:0${duration}`}
          </Text>
        </View>}
        {mock && !busy && <View className="absolute inset-x-3 top-16 items-center">
          <Text className="rounded-full bg-graphite/80 px-3 py-2 font-semibold text-white">Демо камеры</Text>
        </View>}

        <View className="absolute inset-x-2 bottom-2 gap-2">
          {!!message && <Text accessibilityLiveRegion="polite" className="self-center rounded-2xl bg-graphite/80 px-4 py-2 text-center text-white">{message}</Text>}
          {filtersOpen && !busy && <View className="self-stretch rounded-3xl bg-graphite/95 p-1">
            {!mock && <Text className="px-3 pt-1 text-xs text-white">Фильтр виден в MOMENTO</Text>}
            <ScrollView horizontal showsHorizontalScrollIndicator={false} keyboardShouldPersistTaps="handled">
              {(Object.keys(filmPresets) as FilmPreset[]).filter(key => mock || key !== 'mono').map(key => (
                <Pressable key={key} accessibilityRole="button" accessibilityState={{ selected: preset === key }}
                  onPress={() => onPreset(key)} className="min-h-12 min-w-12 items-center justify-center rounded-full border-2 px-3"
                  style={{ borderColor: preset === key ? accent : 'transparent' }}>
                  <Text className="font-medium text-white">{filmPresets[key].label}</Text>
                </Pressable>
              ))}
            </ScrollView>
          </View>}
          <View className="flex-row items-center justify-between">
            {onZoom ? <MediaButton label={`Увеличение: ${zoomLabel ?? '1×'}`} disabled={busy || !ready} onPress={onZoom}>
              <Text className="font-semibold text-white">{zoomLabel ?? '1×'}</Text>
            </MediaButton> : <View className="w-12" />}
            <View className="flex-row rounded-full p-0.5" style={{backgroundColor:inactiveChip}}>
              {clipDurations.map(value => <Pressable key={value} accessibilityRole="radio"
                accessibilityState={{ checked: duration === value, disabled: busy }} disabled={busy}
                onPress={() => onDuration(value)} className="min-h-11 min-w-12 items-center justify-center rounded-full px-2"
                style={{ backgroundColor: duration === value ? activeChip : 'transparent' }}>
                <Text className={duration === value ? 'font-semibold text-on-brand dark:text-night-ink' : 'font-semibold text-ink dark:text-night-ink'}>{value} с</Text>
              </Pressable>)}
            </View>
            <MediaButton label={filtersOpen ? 'Скрыть фильтры' : 'Показать фильтры'} disabled={busy} onPress={() => setFiltersOpen(value => !value)}>
              <Aperture size={21} color={filtersOpen || preset !== 'natural' ? accent : white} />
            </MediaButton>
          </View>
          <View className="flex-row items-center justify-between">
            <View className="w-12" />
            <Pressable accessibilityRole="button" accessibilityLabel={mock ? 'Запустить демозапись' : 'Записать момент'}
              accessibilityState={{ disabled: !ready || busy, busy }} disabled={!ready || busy}
              onPress={onRecord} className="h-[72px] w-[72px] items-center justify-center rounded-full bg-graphite/95 active:scale-95">
              <Svg pointerEvents="none" width={72} height={72} style={StyleSheet.absoluteFill}>
                <Circle cx={36} cy={36} r={32} stroke="rgba(255,255,255,0.60)" strokeWidth={3} fill="none" />
                <AnimatedCircle cx={36} cy={36} r={32} stroke={accent} strokeWidth={4} fill="none"
                  strokeDasharray={[ringLength, ringLength]} strokeLinecap="round" transform="rotate(-90 36 36)" animatedProps={ringProps} />
              </Svg>
              <Animated.View style={[shutterStyle, { backgroundColor: busy ? accent : white, opacity: ready ? 1 : 0.45 }]} />
            </Pressable>
            {onSound ? <MediaButton label={sound ? 'Выключить звук' : 'Включить звук'} disabled={busy || !ready} onPress={onSound}>
              {sound ? <Mic size={19} color={accent} /> : <MicOff size={19} color={white} />}
            </MediaButton> : <View className="w-12" />}
          </View>
        </View>
      </View>
    </View>
  </SafeAreaView>;
}
