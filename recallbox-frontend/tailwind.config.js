const c = (v) => `rgb(var(--${v}) / <alpha-value>)`;
/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        bg: c('bg'), surface: c('surface'), sunken: c('sunken'), ink: c('ink'), muted: c('muted'),
        line: c('line'), accent: c('accent'), 'accent-ink': c('accent-ink'), 'accent-soft': c('accent-soft'),
        ok: c('ok'), warn: c('warn'), danger: c('danger'), info: c('info'), amber: c('amber'), peach: c('peach'),
      },
      fontFamily: {
        display: ['"Plus Jakarta Sans"', 'Inter', 'system-ui', 'sans-serif'],
        sans: ['Inter', 'system-ui', '-apple-system', 'Segoe UI', 'sans-serif'],
        mono: ['ui-monospace', 'SFMono-Regular', 'Menlo', 'monospace'],
      },
      borderRadius: { xl: '14px', '2xl': '20px', '3xl': '24px' },
      boxShadow: {
        card: '0 10px 30px -14px rgb(var(--shadow) / 0.16)',
        pop: '0 24px 60px -20px rgb(var(--shadow) / 0.35)',
      },
      keyframes: {
        rise: { '0%': { opacity: '0', transform: 'translateY(8px)' }, '100%': { opacity: '1', transform: 'none' } },
        swap: { '0%': { opacity: '0', transform: 'translateY(40%)' }, '15%,85%': { opacity: '1', transform: 'none' }, '100%': { opacity: '0', transform: 'translateY(-40%)' } },
        shimmer: { '100%': { transform: 'translateX(100%)' } },
      },
      animation: { rise: 'rise .45s ease both', swap: 'swap 2.6s ease both', },
    },
  },
  plugins: [],
};
