// ==========================================
// NOTIFIED — CLIENT RUNTIME CONFIGURATION
// ==========================================
// Automatically detects environment:
// - On localhost: routes requests to local microservices (ports 8081-8084).
// - On cloud (Render/Vercel): routes requests directly to live Render cloud microservices.
(function () {
    const isLocalhost = window.location.hostname === 'localhost' || window.location.hostname === '127.0.0.1';

    window.NOTIFIED_CONFIG = {
        contentApiUrl: isLocalhost ? 'http://localhost:8081' : 'https://notified-content-service.onrender.com',
        videoApiUrl: isLocalhost ? 'http://localhost:8082' : 'https://notified-video-service.onrender.com',
        encodingApiUrl: isLocalhost ? 'http://localhost:8083' : 'https://notified-encoding-service.onrender.com',
        streamingApiUrl: isLocalhost ? 'http://localhost:8084' : 'https://notified-streaming-service.onrender.com'
    };
})();
