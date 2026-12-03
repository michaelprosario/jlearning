// Dev-server proxy: forwards /api to the backend on :8080.
// The Origin header is removed so the backend treats proxied calls as same-origin. Without this,
// opening the portal from any URL other than http://localhost:4200 (e.g. a Codespaces
// *.app.github.dev address) makes Spring's CORS filter answer 403 "Invalid CORS request".
export default {
  '/api': {
    target: 'http://localhost:8080',
    secure: false,
    changeOrigin: true,
    configure: (proxy) => {
      proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'));
    },
  },
};
