/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      colors: {
        primary: {
          50: '#f0fdf4',
          100: '#dcfce7',
          200: '#bbf7d0',
          300: '#86efac',
          400: '#4ade80',
          500: '#22c55e',
          600: '#16a34a',
          700: '#15803d',
          800: '#166534',
          900: '#14532d',
          950: '#052e16',
        },
        forest: {
          800: '#0d3826',
          850: '#092a1c',
          900: '#062015',
          950: '#03140d',
        },
        mint: {
          50: '#f4fbf7',
          100: '#e3f7ed',
          200: '#c5eed9',
          400: '#5fd49f',
          500: '#10b981',
          600: '#059669',
        },
        eco: {
          leaf: '#10B981',
          moss: '#047857',
          deep: '#064E3B',
          earth: '#854D0E',
          sky: '#0284C7',
          sun: '#EAB308',
        }
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'BlinkMacSystemFont', 'Segoe UI', 'Roboto', 'sans-serif'],
      },
      boxShadow: {
        'soft': '0 2px 15px -3px rgba(0, 0, 0, 0.07), 0 4px 6px -2px rgba(0, 0, 0, 0.04)',
        'card': '0 4px 20px -2px rgba(6, 78, 59, 0.08)',
        'glow': '0 0 25px -5px rgba(16, 185, 129, 0.3)',
      }
    },
  },
  plugins: [],
}
