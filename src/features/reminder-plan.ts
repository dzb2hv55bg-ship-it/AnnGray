export function plannedMinutes(random: () => number = Math.random): number[] {
  const count = 5;
  const minGap = 45;
  const available = 21 * 60 - 1 - 9 * 60 - minGap * (count - 1);
  return Array.from({ length: count }, () => Math.floor(random() * (available + 1)))
    .sort((a, b) => a - b)
    .map((offset, index) => 9 * 60 + offset + index * minGap);
}
