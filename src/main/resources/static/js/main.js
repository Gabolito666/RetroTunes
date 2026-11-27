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

    // Inicializar reproducción automática de carátulas animadas (optimizada para celulares)
    initAnimatedCovers();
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
// Gestor de Reproducción Automática de Carátulas Animadas en Celulares y Desktop
// ============================================================================
function initAnimatedCovers() {
    const animatedVideos = document.querySelectorAll('.animated-cover-media, video[autoplay]');
    if (!animatedVideos.length) return;

    // Configurar atributos y propiedades DOM críticas para autoplay en iOS Safari y Android Chrome
    animatedVideos.forEach(video => {
        // En navegadores móviles (iOS/Android WebKit), las propiedades DOM deben ser explícitamente mutadas
        video.muted = true;
        video.defaultMuted = true;
        video.playsInline = true;
        video.setAttribute('playsinline', '');
        video.setAttribute('webkit-playsinline', '');
        video.setAttribute('preload', 'auto');
        video.setAttribute('loop', '');
        video.setAttribute('muted', '');
        video.setAttribute('autoplay', '');
        if ('disablePictureInPicture' in video) {
            video.disablePictureInPicture = true;
        }
        video.setAttribute('disableremoteplayback', '');

        // Intentar reproducción inmediata cuando los metadatos o el buffer estén listos
        video.addEventListener('loadedmetadata', () => safePlayVideo(video));
        video.addEventListener('canplay', () => safePlayVideo(video));
    });

    // Función segura para reproducir video controlando rechazos de promesas de navegadores móviles
    function safePlayVideo(video) {
        if (!video) return;
        video.muted = true;
        video.defaultMuted = true;
        const playPromise = video.play();
        if (playPromise !== undefined) {
            playPromise.catch(() => {
                // Silenciar advertencias si el navegador móvil (ej. modo ahorro de batería)
                // restringe la reproducción previa al primer gesto del usuario.
            });
        }
    }

    // IntersectionObserver para pausar fuera de pantalla y reproducir al entrar en pantalla
    // (Ahorro crítico de batería y fluidez en teléfonos inteligentes)
    if ('IntersectionObserver' in window) {
        const coverObserver = new IntersectionObserver((entries) => {
            entries.forEach(entry => {
                const video = entry.target;
                if (entry.isIntersecting) {
                    safePlayVideo(video);
                } else {
                    if (!video.paused) {
                        video.pause();
                    }
                }
            });
        }, {
            threshold: 0.15,
            rootMargin: '60px 0px 60px 0px' // Precargar y arrancar con anticipación al scroll
        });

        animatedVideos.forEach(video => coverObserver.observe(video));
    } else {
        // Fallback si no hay soporte de IntersectionObserver
        animatedVideos.forEach(video => safePlayVideo(video));
    }

    // Desbloqueo de autoplay en el primer gesto del usuario (Crucial para iOS Safari y Android)
    const unlockUserGesture = () => {
        animatedVideos.forEach(video => {
            const rect = video.getBoundingClientRect();
            const inView = (rect.top < (window.innerHeight || document.documentElement.clientHeight) + 100 && rect.bottom > -100);
            if (inView && video.paused) {
                safePlayVideo(video);
            }
        });
        ['touchstart', 'touchend', 'click', 'scroll', 'pointerdown'].forEach(evt => {
            window.removeEventListener(evt, unlockUserGesture, { passive: true });
        });
    };

    ['touchstart', 'touchend', 'click', 'scroll', 'pointerdown'].forEach(evt => {
        window.addEventListener(evt, unlockUserGesture, { passive: true, once: true });
    });

    // Controlar visibilidad cuando el usuario minimiza el navegador o cambia de app en el celular
    document.addEventListener('visibilitychange', () => {
        if (document.visibilityState === 'visible') {
            animatedVideos.forEach(video => {
                const rect = video.getBoundingClientRect();
                const inView = (rect.top < window.innerHeight && rect.bottom > 0);
                if (inView) {
                    safePlayVideo(video);
                }
            });
        } else {
            animatedVideos.forEach(video => {
                if (!video.paused) video.pause();
            });
        }
    });
}
