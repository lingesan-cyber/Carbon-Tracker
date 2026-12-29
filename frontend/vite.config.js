import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'
import { VitePWA } from 'vite-plugin-pwa'

const setForwardedHeaders = (proxy) => {
  proxy.on('proxyReq', (proxyReq, req) => {
    const rawProto = req.headers['x-forwarded-proto']
    const proto = Array.isArray(rawProto) ? rawProto[0] : (rawProto || '')
    const firstProto = proto.split(',')[0].trim().toLowerCase()

    const rawHost = req.headers['x-forwarded-host'] || req.headers.host || ''
    const host = (Array.isArray(rawHost) ? rawHost[0] : rawHost).split(',')[0].trim()

    if (firstProto === 'https' && host) {
      proxyReq.setHeader('X-Forwarded-Proto', 'https')
      proxyReq.setHeader('X-Forwarded-Host', host)
      proxyReq.setHeader('X-Forwarded-Port', '443')
      proxyReq.setHeader('Forwarded', `proto=https;host="${host}"`)
    }
  })
}

const extraAllowedHosts = (process.env.VITE_ALLOWED_HOSTS || '')
  .split(',')
  .map((h) => h.trim())
  .filter(Boolean)

const sharedAllowedHosts = [
  '.ngrok-free.dev',
  '.ngrok-free.app',
  '.ngrok.app',
  '.ngrok.io',
  ...extraAllowedHosts,
]

const sharedProxy = {
  '/api': {
    target: 'http://localhost:8080',
    changeOrigin: true,
    xfwd: true,
    configure: setForwardedHeaders,
  },
  '/oauth2/authorization': {
    target: 'http://localhost:8080',
    changeOrigin: true,
    xfwd: true,
    configure: setForwardedHeaders,
  },
  '/login/oauth2': {
    target: 'http://localhost:8080',
    changeOrigin: true,
    xfwd: true,
    configure: setForwardedHeaders,
  },
}

const devSwCleanupPlugin = () => ({
  name: 'dev-sw-cleanup',
  apply: 'serve',
  configureServer(server) {
    // Replace any stale dev/preview Service Worker left in the browser from prior sessions
    // so Workbox never caches index.html without Vite dev modules or traps ngrok behind ERR_NGROK_6024.
    const cleanupScript = [
      "self.addEventListener('install', () => self.skipWaiting());",
      "self.addEventListener('activate', (event) => {",
      '  event.waitUntil(',
      '    caches.keys()',
      '      .then((keys) => Promise.all(keys.map((k) => caches.delete(k))))',
      '      .then(() => self.registration.unregister())',
      "      .then(() => self.clients.matchAll({ type: 'window' }))",
      '      .then((clients) => clients.forEach((c) => c.navigate(c.url)))',
      '  );',
      '});',
    ].join('\n')

    server.middlewares.use((req, res, next) => {
      const urlPath = (req.url || '').split('?')[0]
      if (urlPath === '/dev-sw.js' || urlPath === '/sw.js') {
        res.statusCode = 200
        res.setHeader('Content-Type', 'application/javascript; charset=utf-8')
        res.setHeader('Cache-Control', 'no-store, no-cache, must-revalidate')
        res.end(cleanupScript)
        return
      }
      next()
    })
  },
})

export default defineConfig({
  plugins: [
    devSwCleanupPlugin(),
    react(),
    VitePWA({
      registerType: 'prompt',

      manifest: {
        name: 'Carbon Tracker',
        short_name: 'Carbon',
        description: 'Track, Analyze and Reduce Your Carbon Footprint.',
        theme_color: '#0B3D2E',
        background_color: '#0B3D2E',
        display: 'standalone',
        orientation: 'portrait',
        start_url: '/',
        scope: '/',

        icons: [
          {
            src: '/icons/pwa-192x192.png',
            sizes: '192x192',
            type: 'image/png',
          },
          {
            src: '/icons/pwa-512x512.png',
            sizes: '512x512',
            type: 'image/png',
          },
          {
            src: '/icons/pwa-maskable-512x512.png',
            sizes: '512x512',
            type: 'image/png',
            purpose: 'maskable',
          },
        ],
      },
      workbox: {
        maximumFileSizeToCacheInBytes: 4 * 1024 * 1024,
        globPatterns: ['**/*.{js,css,html,ico,png,svg,woff2}'],
        globIgnores: ['**/assets/{ta,hi,te,ml,kn,bn,mr,gu,pa,ur,or}-*.js'],
        navigateFallbackDenylist: [/^\/api(?:\/|$)/, /^\/oauth2(?:\/|$)/, /^\/login\/oauth2(?:\/|$)/],

        runtimeCaching: [
          {
            urlPattern: /\.(?:png|jpg|jpeg|svg|webp|ico)$/i,
            handler: 'CacheFirst',
            options: {
              cacheName: 'carbon-tracker-images',
              expiration: {
                maxEntries: 100,
                maxAgeSeconds: 30 * 24 * 60 * 60,
              },
            },
          },
          {
            urlPattern: /\/assets\/(?:ta|hi|te|ml|kn|bn|mr|gu|pa|ur|or)-[^/]+\.js$/i,
            handler: 'CacheFirst',
            options: {
              cacheName: 'carbon-tracker-locales',
              expiration: {
                maxEntries: 20,
                maxAgeSeconds: 30 * 24 * 60 * 60,
              },
            },
          },
        ],
      },
      devOptions: {
        enabled: false,
      },
    }),
  ],

  server: {
    host: '0.0.0.0',
    allowedHosts: sharedAllowedHosts,
    proxy: sharedProxy,
  },

  preview: {
    host: '0.0.0.0',
    port: 5173,
    allowedHosts: sharedAllowedHosts,
    proxy: sharedProxy,
  },
})