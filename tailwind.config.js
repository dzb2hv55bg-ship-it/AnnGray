module.exports = {
  content: ['./src/**/*.{ts,tsx}'],
  presets: [require('nativewind/preset')],
  theme: {
    extend: {
      colors: {
        canvas: '#F5F7FA',
        ink: '#172B4D',
        muted: '#53647C',
        brand: '#1764C0',
        'brand-soft': '#EAF3FF',
        'night-ink': '#E8EFFB',
        'night-muted': '#B8C5D9',
        'night-surface': '#131A24',
        'night-brand': '#9FC6FF',
      },
    },
  },
};
