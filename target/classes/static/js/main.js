// Gestor de Temas Analógicos y Modos Claro / Oscuro — RetroTunes (Unslop Edition)

const VALID_THEMES = [
    'cobalt-dark', 'cobalt-light',
    'warm-dark', 'warm-light',
    'hifi-dark', 'hifi-light'
];

function normalizeTheme(theme) {
    if (!theme) return 'cobalt-dark';
    if (theme === 'cobalt-retro') return 'cobalt-dark';
    if (theme === 'warm-vinyl') return 'warm-dark';
    return VALID_THEMES.includes(theme) ? theme : 'cobalt-dark';
}

function setRetroTheme(theme) {
    const canonicalTheme = normalizeTheme(theme);
    document.documentElement.setAttribute('data-theme', canonicalTheme);
    localStorage.setItem('retrotunes-theme', canonicalTheme);
    updateThemeUI(canonicalTheme);
}

function updateThemeUI(theme) {
    const labels = {
        'cobalt-dark': 'Cobalt (Oscuro)',
        'cobalt-light': 'Cobalt (Claro)',
        'warm-dark': 'Warm Vinyl (Oscuro)',
        'warm-light': 'Warm Vinyl (Claro)',
        'hifi-dark': 'Hi-Fi (Oscuro)',
        'hifi-light': 'Hi-Fi (Claro)'
    };

    const lbl = document.getElementById('currentThemeLabel');
    if (lbl && labels[theme]) {
        lbl.textContent = labels[theme];
    }

    VALID_THEMES.forEach(t => {
        const check = document.getElementById('check-' + t);
        if (check) {
            check.style.display = (t === theme) ? 'inline-block' : 'none';
        }
    });
}

document.addEventListener('DOMContentLoaded', () => {
    // Sincronizar tema activo desde localStorage (Default: Cobalt Dark)
    const savedTheme = normalizeTheme(localStorage.getItem('retrotunes-theme'));
    setRetroTheme(savedTheme);

    // Inicializar tooltips de Bootstrap 5
    const tooltipTriggerList = document.querySelectorAll('[data-bs-toggle="tooltip"]');
    [...tooltipTriggerList].map(tooltipTriggerEl => new bootstrap.Tooltip(tooltipTriggerEl));

    // Desvanecer alertas automáticamente después de 5 segundos
    const alerts = document.querySelectorAll('.alert-dismissible');
    alerts.forEach(alert => {
        setTimeout(() => {
            const bsAlert = bootstrap.Alert.getOrCreateInstance(alert);
            if (bsAlert) {
                bsAlert.close();
            }
        }, 5000);
    });

    // Delegación de eventos para adición rápida al carrito por AJAX
    document.addEventListener('click', (e) => {
        const btn = e.target.closest('.btn-add-cart-ajax');
        if (btn) {
            e.preventDefault();
            const idProducto = btn.getAttribute('data-id');
            const cantidad = btn.getAttribute('data-cantidad') || 1;
            if (idProducto) {
                agregarAlCarritoAjax(idProducto, cantidad, btn);
            }
        }
    });

    // Inicializar reproducción diferida de carátulas animadas (A3) y facade de Spotify (A2)
    initAnimatedCovers();
    initSpotifyFacade();
});

// Adición asíncrona al carrito con Fetch API
function agregarAlCarritoAjax(idProducto, cantidad, btnTrigger) {
    let originalHtml = null;
    if (btnTrigger) {
        originalHtml = btnTrigger.innerHTML;
        btnTrigger.disabled = true;
        btnTrigger.innerHTML = '<span class="spinner-border spinner-border-sm me-1"></span>...';
    }

    const params = new URLSearchParams();
    params.append('idProducto', idProducto);
    params.append('cantidad', cantidad);

    fetch('/compras/carrito/agregar-ajax', {
        method: 'POST',
        headers: {
            'Content-Type': 'application/x-www-form-urlencoded'
        },
        body: params.toString()
    })
    .then(response => {
        if (!response.ok) {
            throw new Error('Error en la comunicación con el servidor.');
        }
        return response.json();
    })
    .then(data => {
        if (data.success) {
            // Actualizar badge del carrito en el navbar
            actualizarBadgeCarrito(data.totalItems);
            mostrarToastCarrito('Agregado al Carrito', data.mensaje, false);
        } else {
            mostrarToastCarrito('No se pudo añadir', data.mensaje, true);
        }
    })
    .catch(err => {
        mostrarToastCarrito('Error de Conexión', 'No se pudo comunicar con el servidor.', true);
    })
    .finally(() => {
        if (btnTrigger) {
            btnTrigger.disabled = false;
            btnTrigger.innerHTML = originalHtml;
        }
    });
}

// Actualizar indicador visual del carrito
function actualizarBadgeCarrito(totalItems) {
    let badge = document.getElementById('cartBadgeCount');
    if (badge) {
        badge.textContent = totalItems;
        badge.style.display = totalItems > 0 ? 'inline-block' : 'none';
        badge.classList.remove('bg-danger');
        badge.classList.add('bg-warning');
        setTimeout(() => {
            badge.classList.remove('bg-warning');
            badge.classList.add('bg-danger');
        }, 600);
    }
}

// Notificación Flotante Toast Bootstrap 5
function mostrarToastCarrito(titulo, mensaje, esError) {
    const toastEl = document.getElementById('cartToast');
    if (!toastEl) return;

    const toastTitle = document.getElementById('cartToastTitle');
    const toastBody = document.getElementById('cartToastBody');
    const toastIcon = document.getElementById('cartToastIcon');

    if (toastTitle) toastTitle.textContent = titulo;
    if (toastBody) toastBody.textContent = mensaje;

    if (toastIcon) {
        if (esError) {
            toastIcon.className = 'bi bi-exclamation-triangle-fill text-danger fs-5';
        } else {
            toastIcon.className = 'bi bi-check-circle-fill text-success fs-5';
        }
    }

    const toastInstance = bootstrap.Toast.getOrCreateInstance(toastEl, { delay: 3500 });
    toastInstance.show();
}

// ============================================================================
// Gestor Diferido de Carátulas Animadas (A3 + V2 Concurrencia + V3 Accesibilidad)
// ============================================================================
function initAnimatedCovers() {
    const animatedVideos = Array.from(document.querySelectorAll('.animated-cover-media, video[autoplay]'));
    if (!animatedVideos.length) return;

    const prefersReducedMotion = Boolean(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
    const saveDataEnabled = Boolean(navigator.connection && navigator.connection.saveData);

    // V3: En ahorro de datos o movimiento reducido, mantener exclusivamente los posters estáticos
    if (prefersReducedMotion || saveDataEnabled) {
        animatedVideos.forEach(video => {
            video.removeAttribute('autoplay');
            video.preload = 'none';
            if (!video.paused) {
                video.pause();
            }
        });
        return;
    }

    const MAX_ACTIVE_VIDEOS = 3;
    const visibleVideos = new Set();
    let reconcileScheduled = false;

    function isInViewport(el, marginPx = 80) {
        const rect = el.getBoundingClientRect();
        const vh = window.innerHeight || document.documentElement.clientHeight;
        return rect.top < vh + marginPx && rect.bottom > -marginPx;
    }

    function distanceFromViewportCenter(el) {
        const rect = el.getBoundingClientRect();
        const vh = window.innerHeight || document.documentElement.clientHeight;
        const center = (rect.top + rect.bottom) / 2;
        return Math.abs(center - vh / 2);
    }

    function safePlayVideo(video) {
        if (!video) return;
        const hasSource = Boolean(video.currentSrc || video.getAttribute('src') || video.querySelector('source[src]'));
        if (!hasSource) return;

        video.muted = true;
        video.defaultMuted = true;
        const playPromise = video.play();
        if (playPromise !== undefined) {
            playPromise
                .then(() => video.classList.add('is-playing-video'))
                .catch(() => video.classList.remove('is-playing-video'));
        } else if (!video.paused) {
            video.classList.add('is-playing-video');
        }
    }

    function pauseVideo(video) {
        if (!video) return;
        if (!video.paused) {
            video.pause();
        }
        video.classList.remove('is-playing-video');
    }

    function releaseVideoDecoder(video) {
        if (!video || !video.dataset.originalSrc || !video.getAttribute('src')) return;
        pauseVideo(video);
        video.removeAttribute('src');
        video.setAttribute('data-src', video.dataset.originalSrc);
        video.preload = 'none';
        video.load();
    }

    function hydrateAndPlayVideo(video) {
        if (!video) return;
        const pendingSrc = video.getAttribute('data-src');
        if (pendingSrc && !video.getAttribute('src')) {
            if (!video.dataset.originalSrc) {
                video.dataset.originalSrc = pendingSrc;
            }
            video.preload = 'metadata';
            video.src = pendingSrc;
            video.removeAttribute('data-src');
            video.addEventListener('canplay', () => {
                if (visibleVideos.has(video) || !video.dataset.originalSrc) {
                    scheduleReconcile();
                }
            }, { once: true });
            video.load();
        }
        safePlayVideo(video);
    }

    function reconcileActiveVideos() {
        reconcileScheduled = false;
        const vh = window.innerHeight || document.documentElement.clientHeight;

        const candidates = Array.from(visibleVideos)
            .filter(v => document.body.contains(v) && isInViewport(v, 80))
            .sort((a, b) => distanceFromViewportCenter(a) - distanceFromViewportCenter(b));

        const allowedToPlay = new Set(candidates.slice(0, MAX_ACTIVE_VIDEOS));

        animatedVideos.forEach(video => {
            if (allowedToPlay.has(video)) {
                hydrateAndPlayVideo(video);
                return;
            }

            pauseVideo(video);

            // V2: Liberar decodificadores cuando el vídeo queda lejos del viewport (> 1.5 pantallas)
            const rect = video.getBoundingClientRect();
            const isFarOffscreen = rect.bottom < -vh * 1.5 || rect.top > vh * 2.5;
            if (isFarOffscreen) {
                releaseVideoDecoder(video);
            }
        });
    }

    function scheduleReconcile() {
        if (reconcileScheduled) return;
        reconcileScheduled = true;
        window.requestAnimationFrame(reconcileActiveVideos);
    }

    animatedVideos.forEach(video => {
        video.muted = true;
        video.defaultMuted = true;
        video.playsInline = true;
        video.setAttribute('playsinline', '');
        video.setAttribute('webkit-playsinline', '');
        video.setAttribute('loop', '');
        video.setAttribute('muted', '');
        if ('disablePictureInPicture' in video) {
            video.disablePictureInPicture = true;
        }
        video.setAttribute('disableremoteplayback', '');

        const deferredSrc = video.getAttribute('data-src');
        if (deferredSrc) {
            video.dataset.originalSrc = deferredSrc;
            const container = video.closest('.card-cover-container') || video.parentElement;
            if (container) {
                container.addEventListener('mouseenter', () => {
                    visibleVideos.add(video);
                    scheduleReconcile();
                }, { passive: true });
                container.addEventListener('focusin', () => {
                    visibleVideos.add(video);
                    scheduleReconcile();
                }, { passive: true });
            }
        } else {
            // Vídeos inmediatos (p. ej. /catalogo/detalle/{id})
            video.addEventListener('canplay', () => {
                if (isInViewport(video, 100)) {
                    visibleVideos.add(video);
                    scheduleReconcile();
                }
            }, { once: true });
        }
    });

    if ('IntersectionObserver' in window) {
        const coverObserver = new IntersectionObserver((entries) => {
            entries.forEach(entry => {
                const video = entry.target;
                if (entry.isIntersecting) {
                    visibleVideos.add(video);
                } else {
                    visibleVideos.delete(video);
                }
            });
            scheduleReconcile();
        }, {
            threshold: 0.15,
            rootMargin: '80px 0px 80px 0px'
        });

        animatedVideos.forEach(video => coverObserver.observe(video));
    } else {
        animatedVideos.slice(0, MAX_ACTIVE_VIDEOS).forEach(video => {
            visibleVideos.add(video);
        });
        scheduleReconcile();
    }

    window.addEventListener('scroll', scheduleReconcile, { passive: true });

    const unlockUserGesture = () => {
        animatedVideos.forEach(video => {
            if (isInViewport(video, 100)) {
                visibleVideos.add(video);
            }
        });
        scheduleReconcile();
    };

    ['touchstart', 'touchend', 'click', 'pointerdown'].forEach(evt => {
        window.addEventListener(evt, unlockUserGesture, { passive: true, once: true });
    });

    document.addEventListener('visibilitychange', () => {
        if (document.visibilityState === 'visible') {
            animatedVideos.forEach(video => {
                if (isInViewport(video, 0)) {
                    visibleVideos.add(video);
                }
            });
            scheduleReconcile();
        } else {
            animatedVideos.forEach(pauseVideo);
        }
    });
}

// ============================================================================
// Patrón Facade para Embeds de Spotify con Mini-Reproductor Flotante Global (A2)
// ============================================================================
function initSpotifyFacade() {
    const playerEl = document.getElementById('spotifyFloatingPlayer');
    const titleEl = document.getElementById('spotifyPlayerTitle');
    const mountEl = document.getElementById('spotifyPlayerEmbedMount');
    const closeBtn = document.getElementById('spotifyPlayerClose');

    if (!playerEl || !mountEl) return;

    let activeButton = null;
    let activeAlbumId = null;

    function resetButtonState(btn) {
        if (!btn) return;
        btn.classList.remove('is-playing');
        btn.setAttribute('aria-pressed', 'false');
        const label = btn.querySelector('.spotify-facade-label');
        if (label) label.textContent = 'Preview en Spotify';
        const icon = btn.querySelector('.spotify-facade-action');
        if (icon) icon.className = 'bi bi-play-circle-fill spotify-facade-action flex-shrink-0';
    }

    function closeSpotifyPlayer() {
        mountEl.replaceChildren();
        playerEl.hidden = true;
        resetButtonState(activeButton);
        activeButton = null;
        activeAlbumId = null;
    }

    function openSpotifyPlayer(albumId, albumTitle, triggerBtn) {
        if (!albumId) return;

        if (activeAlbumId === albumId && !playerEl.hidden) {
            closeSpotifyPlayer();
            return;
        }

        if (activeButton && activeButton !== triggerBtn) {
            resetButtonState(activeButton);
        }

        const activeTheme = document.documentElement.getAttribute('data-theme') || '';
        const embedTheme = activeTheme.endsWith('-light') ? '1' : '0';

        const iframe = document.createElement('iframe');
        iframe.style.borderRadius = '8px';
        iframe.src = `https://open.spotify.com/embed/album/${encodeURIComponent(albumId)}?utm_source=generator&theme=${embedTheme}`;
        iframe.width = '100%';
        iframe.height = '152';
        iframe.frameBorder = '0';
        iframe.allow = 'autoplay; clipboard-write; encrypted-media; fullscreen; picture-in-picture';
        iframe.loading = 'eager';
        iframe.title = albumTitle ? `Spotify preview: ${albumTitle}` : 'Spotify preview';

        mountEl.replaceChildren(iframe);
        if (titleEl) {
            titleEl.textContent = albumTitle || 'Álbum en Spotify';
        }
        playerEl.hidden = false;

        if (triggerBtn) {
            triggerBtn.classList.add('is-playing');
            triggerBtn.setAttribute('aria-pressed', 'true');
            const label = triggerBtn.querySelector('.spotify-facade-label');
            if (label) label.textContent = 'Reproduciendo';
            const icon = triggerBtn.querySelector('.spotify-facade-action');
            if (icon) icon.className = 'bi bi-pause-circle-fill spotify-facade-action flex-shrink-0';
        }

        activeButton = triggerBtn || null;
        activeAlbumId = albumId;
    }

    document.addEventListener('click', (e) => {
        const facadeBtn = e.target.closest('.btn-spotify-facade');
        if (!facadeBtn) return;
        e.preventDefault();
        const albumId = facadeBtn.getAttribute('data-spotify-id');
        const albumTitle = facadeBtn.getAttribute('data-album-title');
        openSpotifyPlayer(albumId, albumTitle, facadeBtn);
    });

    if (closeBtn) {
        closeBtn.addEventListener('click', closeSpotifyPlayer);
    }
}
