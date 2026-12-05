/**
 * api-explorer.js
 * Powers Module 9 (REST API Management) on /admin/api-management.
 *
 * DOM Contracts:
 * Auth Panel:
 * - #api-login-form (submit) or #api-login-btn (click)
 * - #api-login-username (input)
 * - #api-login-password (input)
 * - #api-token-input (input/textarea showing/editing current Bearer JWT)
 * - #api-token-status (badge showing auth status)
 * - #api-clear-token-btn (button clearing sessionStorage token)
 * - #api-auth-feedback (status alert container)
 *
 * Presets:
 * - #api-preset-list (if empty, auto-populated with module presets)
 * - .api-preset-btn[data-method][data-url][data-body]
 *
 * Request Builder:
 * - #api-request-form
 * - #api-method-select
 * - #api-url-input
 * - #api-body-input
 * - #api-format-body-btn (optional)
 * - #api-send-btn
 *
 * Response Viewer:
 * - #api-response-status
 * - #api-response-time (optional)
 * - #api-response-body
 * - #api-copy-response-btn (optional)
 */
(function () {
    'use strict';

    const TOKEN_KEY = 'ecommerce_jwt_token';
    const LEGACY_TOKEN_KEY = 'jwt_token';

    const DEFAULT_PRESETS = [
        {
            group: 'Auth',
            method: 'POST',
            url: '/api/auth/login',
            label: 'Login (Get JWT)',
            body: { username: 'admin', password: 'admin123' }
        },
        {
            group: 'Dashboard',
            method: 'GET',
            url: '/api/dashboard/summary',
            label: 'Dashboard Summary',
            body: null
        },
        {
            group: 'Categories',
            method: 'GET',
            url: '/api/categories',
            label: 'List Categories',
            body: null
        },
        {
            group: 'Categories',
            method: 'POST',
            url: '/api/categories',
            label: 'Create Category',
            body: {
                name: 'Gaming Gear',
                description: 'Pro gaming keyboards, mice, and streaming accessories',
                image: '/images/keyboard.svg',
                status: true
            }
        },
        {
            group: 'Products',
            method: 'GET',
            url: '/api/products',
            label: 'List Products',
            body: null
        },
        {
            group: 'Products',
            method: 'GET',
            url: '/api/products/search?keyword=phone',
            label: 'Search Products',
            body: null
        },
        {
            group: 'Products',
            method: 'POST',
            url: '/api/products',
            label: 'Create Product',
            body: {
                name: 'Studio Wireless Headphones',
                description: 'Active noise cancelling over-ear headphones',
                price: 299.99,
                quantity: 25,
                image: '/images/headphones.svg',
                categoryId: 1,
                status: true
            }
        },
        {
            group: 'Customers',
            method: 'GET',
            url: '/api/customers',
            label: 'List Customers',
            body: null
        },
        {
            group: 'Cart',
            method: 'GET',
            url: '/api/cart',
            label: 'Get My Cart',
            body: null
        },
        {
            group: 'Cart',
            method: 'POST',
            url: '/api/cart/items',
            label: 'Add Cart Item',
            body: { productId: 1, quantity: 1 }
        },
        {
            group: 'Orders',
            method: 'GET',
            url: '/api/orders',
            label: 'List Orders',
            body: null
        },
        {
            group: 'Orders',
            method: 'POST',
            url: '/api/orders',
            label: 'Create Order',
            body: {
                shippingAddress: '123 Tech Boulevard, District 1, Ho Chi Minh City',
                note: 'Deliver during office hours',
                paymentMethod: 'COD',
                fromCart: true
            }
        },
        {
            group: 'Payments',
            method: 'GET',
            url: '/api/payments',
            label: 'List Payments',
            body: null
        },
        {
            group: 'Auctions',
            method: 'GET',
            url: '/api/auctions',
            label: 'List Auctions',
            body: null
        },
        {
            group: 'Auctions',
            method: 'GET',
            url: '/api/auctions/1',
            label: 'Get Auction #1',
            body: null
        },
        {
            group: 'Auctions',
            method: 'POST',
            url: '/api/auctions/1/bids',
            label: 'Place Bid on #1',
            body: { amount: 1800.0 }
        },
        {
            group: 'Auctions',
            method: 'GET',
            url: '/api/auction-winners',
            label: 'List Auction Winners',
            body: null
        },
        {
            group: 'Auctions',
            method: 'GET',
            url: '/api/auction-winners/my',
            label: 'My Auction Wins',
            body: null
        }
    ];

    function getStoredToken() {
        return sessionStorage.getItem(TOKEN_KEY) || sessionStorage.getItem(LEGACY_TOKEN_KEY) || '';
    }

    function setStoredToken(token) {
        const clean = (token || '').replace(/^Bearer\s+/i, '').trim();
        if (clean) {
            sessionStorage.setItem(TOKEN_KEY, clean);
            sessionStorage.setItem(LEGACY_TOKEN_KEY, clean);
        } else {
            sessionStorage.removeItem(TOKEN_KEY);
            sessionStorage.removeItem(LEGACY_TOKEN_KEY);
        }
        syncTokenUI(clean);
    }

    function syncTokenUI(token) {
        const tokenInput = document.getElementById('api-token-input');
        const tokenStatus = document.getElementById('api-token-status');
        if (tokenInput && tokenInput.value !== token) {
            tokenInput.value = token;
        }
        if (tokenStatus) {
            if (token) {
                tokenStatus.textContent = 'Bearer Token Active';
                tokenStatus.className = 'badge bg-success-subtle text-success border border-success-subtle';
            } else {
                tokenStatus.textContent = 'No Token';
                tokenStatus.className = 'badge bg-secondary-subtle text-secondary border border-secondary-subtle';
            }
        }
    }

    function showAuthFeedback(message, isError) {
        const el = document.getElementById('api-auth-feedback');
        if (!el) return;
        el.className = isError
            ? 'alert alert-danger py-2 px-3 small mt-2 mb-0'
            : 'alert alert-success py-2 px-3 small mt-2 mb-0';
        el.textContent = message;
        el.classList.remove('d-none');
    }

    function extractTokenFromPayload(payload) {
        if (!payload || typeof payload !== 'object') return null;
        if (payload.token) return payload.token;
        if (payload.accessToken) return payload.accessToken;
        if (payload.jwt) return payload.jwt;
        if (payload.data && typeof payload.data === 'object') {
            return payload.data.token || payload.data.accessToken || payload.data.jwt || null;
        }
        return null;
    }

    async function handleQuickLogin(e) {
        if (e) e.preventDefault();

        const usernameEl = document.getElementById('api-login-username') || document.getElementById('api-username');
        const passwordEl = document.getElementById('api-login-password') || document.getElementById('api-password');
        const loginBtn = document.getElementById('api-login-btn');

        const username = usernameEl ? usernameEl.value.trim() : '';
        const password = passwordEl ? passwordEl.value : '';

        if (!username || !password) {
            showAuthFeedback('Please enter both username and password.', true);
            return;
        }

        const originalText = loginBtn ? loginBtn.textContent : '';
        if (loginBtn) {
            loginBtn.disabled = true;
            loginBtn.textContent = 'Signing in...';
        }

        try {
            const response = await fetch('/api/auth/login', {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    Accept: 'application/json'
                },
                body: JSON.stringify({ username, password })
            });

            const text = await response.text();
            let parsed = null;
            try {
                parsed = text ? JSON.parse(text) : null;
            } catch (err) {
                parsed = null;
            }

            if (!response.ok) {
                const msg = (parsed && parsed.message) || `Login failed (HTTP ${response.status})`;
                showAuthFeedback(msg, true);
                return;
            }

            const token = extractTokenFromPayload(parsed);
            if (!token) {
                showAuthFeedback('Login succeeded, but no JWT token field was found in response.', true);
                return;
            }

            setStoredToken(token);
            showAuthFeedback(`JWT acquired for "${username}" and stored in sessionStorage.`, false);
        } catch (err) {
            console.error('Quick JWT login failed:', err);
            showAuthFeedback('Network error during login request.', true);
        } finally {
            if (loginBtn) {
                loginBtn.disabled = false;
                loginBtn.textContent = originalText || 'Get JWT Token';
            }
        }
    }

    function applyPreset(btn) {
        const method = (btn.getAttribute('data-method') || 'GET').toUpperCase();
        const url = btn.getAttribute('data-url') || '/api/products';
        const rawBody = btn.getAttribute('data-body');

        const methodSelect = document.getElementById('api-method-select');
        const urlInput = document.getElementById('api-url-input');
        const bodyInput = document.getElementById('api-body-input');

        if (methodSelect) methodSelect.value = method;
        if (urlInput) urlInput.value = url;

        if (bodyInput) {
            if (rawBody && rawBody !== 'null') {
                try {
                    const obj = JSON.parse(rawBody);
                    bodyInput.value = JSON.stringify(obj, null, 2);
                } catch (e) {
                    bodyInput.value = rawBody;
                }
            } else {
                bodyInput.value = '';
            }
        }

        document.querySelectorAll('.api-preset-btn').forEach((b) => b.classList.remove('active'));
        btn.classList.add('active');
        updateBodyInputState();
    }

    function updateBodyInputState() {
        const methodSelect = document.getElementById('api-method-select');
        const bodyInput = document.getElementById('api-body-input');
        if (!methodSelect || !bodyInput) return;

        const method = methodSelect.value.toUpperCase();
        const noBody = method === 'GET' || method === 'DELETE';
        bodyInput.classList.toggle('opacity-75', noBody);
    }

    function renderPresetsIfEmpty() {
        const container = document.getElementById('api-preset-list');
        if (!container) return;

        const existingBtns = container.querySelectorAll('.api-preset-btn');
        if (existingBtns.length > 0) {
            existingBtns.forEach((btn) => {
                btn.addEventListener('click', () => applyPreset(btn));
            });
            return;
        }

        const fragment = document.createDocumentFragment();
        DEFAULT_PRESETS.forEach((preset) => {
            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = 'api-preset-btn mb-2';
            btn.setAttribute('data-method', preset.method);
            btn.setAttribute('data-url', preset.url);
            if (preset.body) {
                btn.setAttribute('data-body', JSON.stringify(preset.body));
            }

            const badge = document.createElement('span');
            badge.className = `http-method-badge method-${preset.method}`;
            badge.textContent = preset.method;

            const info = document.createElement('div');
            info.className = 'text-truncate';
            const title = document.createElement('div');
            title.className = 'fw-semibold text-dark text-truncate';
            title.textContent = preset.label;
            const path = document.createElement('div');
            path.className = 'text-muted small font-monospace text-truncate';
            path.textContent = preset.url;

            info.appendChild(title);
            info.appendChild(path);
            btn.appendChild(badge);
            btn.appendChild(info);

            btn.addEventListener('click', () => applyPreset(btn));
            fragment.appendChild(btn);
        });

        container.appendChild(fragment);
    }

    function renderResponseStatus(status, statusText, durationMs) {
        const statusEl = document.getElementById('api-response-status');
        const timeEl = document.getElementById('api-response-time');

        if (statusEl) {
            statusEl.textContent = `${status} ${statusText || ''}`.trim();
            statusEl.className = 'badge ';
            if (status >= 200 && status < 300) {
                statusEl.className += 'bg-success';
            } else if (status >= 300 && status < 400) {
                statusEl.className += 'bg-info text-dark';
            } else if (status >= 400 && status < 500) {
                statusEl.className += 'bg-warning text-dark';
            } else {
                statusEl.className += 'bg-danger';
            }
        }

        if (timeEl) {
            timeEl.textContent = `${durationMs} ms`;
            timeEl.classList.remove('d-none');
        }
    }

    function renderResponseBody(rawText) {
        const bodyEl = document.getElementById('api-response-body');
        if (!bodyEl) return;

        if (!rawText) {
            bodyEl.textContent = '// Empty response body';
            return;
        }
        try {
            const parsed = JSON.parse(rawText);
            bodyEl.textContent = JSON.stringify(parsed, null, 2);
        } catch (e) {
            bodyEl.textContent = rawText;
        }
    }

    async function executeRequest(e) {
        if (e) e.preventDefault();

        const methodSelect = document.getElementById('api-method-select');
        const urlInput = document.getElementById('api-url-input');
        const bodyInput = document.getElementById('api-body-input');
        const sendBtn = document.getElementById('api-send-btn');

        const method = methodSelect ? methodSelect.value.toUpperCase() : 'GET';
        let url = urlInput ? urlInput.value.trim() : '/api/products';
        if (!url) {
            renderResponseStatus(400, 'Missing URL', 0);
            renderResponseBody('Please enter a target endpoint URL, e.g. /api/products');
            return;
        }
        if (!url.startsWith('http://') && !url.startsWith('https://') && !url.startsWith('/')) {
            url = '/' + url;
        }

        const headers = {
            Accept: 'application/json, text/plain, */*'
        };

        const token = getStoredToken();
        if (token) {
            headers['Authorization'] = `Bearer ${token}`;
        }

        const options = {
            method: method,
            headers: headers,
            credentials: 'same-origin'
        };

        if (method !== 'GET' && method !== 'HEAD' && bodyInput && bodyInput.value.trim()) {
            const rawBody = bodyInput.value.trim();
            try {
                const validated = JSON.parse(rawBody);
                options.body = JSON.stringify(validated);
                headers['Content-Type'] = 'application/json';
            } catch (jsonErr) {
                renderResponseStatus(400, 'Invalid JSON Body', 0);
                renderResponseBody(`JSON Syntax Error in Request Body:\n${jsonErr.message}`);
                return;
            }
        }

        const originalHtml = sendBtn ? sendBtn.innerHTML : '';
        if (sendBtn) {
            sendBtn.disabled = true;
            sendBtn.innerHTML = '<span class="spinner-border spinner-border-sm me-1" role="status" aria-hidden="true"></span>Sending...';
        }

        const start = performance.now();
        try {
            const response = await fetch(url, options);
            const durationMs = Math.round(performance.now() - start);
            const text = await response.text();

            renderResponseStatus(response.status, response.statusText, durationMs);
            renderResponseBody(text);

            // Auto-capture JWT if user executed /api/auth/login through the explorer directly
            if (response.ok && url.includes('/api/auth/login') && text) {
                try {
                    const parsed = JSON.parse(text);
                    const newToken = extractTokenFromPayload(parsed);
                    if (newToken) {
                        setStoredToken(newToken);
                        showAuthFeedback('JWT captured from login response and saved.', false);
                    }
                } catch (ignore) {}
            }
        } catch (err) {
            const durationMs = Math.round(performance.now() - start);
            renderResponseStatus(0, 'Network Error', durationMs);
            renderResponseBody(String(err));
        } finally {
            if (sendBtn) {
                sendBtn.disabled = false;
                sendBtn.innerHTML = originalHtml || 'Send Request';
            }
        }
    }

    function initApiExplorer() {
        const tokenInput = document.getElementById('api-token-input');
        const loginForm = document.getElementById('api-login-form');
        const loginBtn = document.getElementById('api-login-btn');
        const clearTokenBtn = document.getElementById('api-clear-token-btn');
        const requestForm = document.getElementById('api-request-form');
        const methodSelect = document.getElementById('api-method-select');
        const formatBodyBtn = document.getElementById('api-format-body-btn');
        const copyResponseBtn = document.getElementById('api-copy-response-btn');

        // Restore stored token
        syncTokenUI(getStoredToken());

        if (tokenInput) {
            tokenInput.addEventListener('change', () => {
                setStoredToken(tokenInput.value);
            });
        }

        if (loginForm) {
            loginForm.addEventListener('submit', handleQuickLogin);
        } else if (loginBtn) {
            loginBtn.addEventListener('click', handleQuickLogin);
        }

        if (clearTokenBtn) {
            clearTokenBtn.addEventListener('click', () => {
                setStoredToken('');
                showAuthFeedback('JWT token cleared from sessionStorage.', false);
            });
        }

        if (methodSelect) {
            methodSelect.addEventListener('change', updateBodyInputState);
            updateBodyInputState();
        }

        if (requestForm) {
            requestForm.addEventListener('submit', executeRequest);
        }

        if (formatBodyBtn) {
            formatBodyBtn.addEventListener('click', () => {
                const bodyInput = document.getElementById('api-body-input');
                if (!bodyInput || !bodyInput.value.trim()) return;
                try {
                    const obj = JSON.parse(bodyInput.value);
                    bodyInput.value = JSON.stringify(obj, null, 2);
                } catch (err) {
                    renderResponseStatus(400, 'Invalid JSON', 0);
                    renderResponseBody(`Cannot format invalid JSON:\n${err.message}`);
                }
            });
        }

        if (copyResponseBtn) {
            copyResponseBtn.addEventListener('click', async () => {
                const bodyEl = document.getElementById('api-response-body');
                if (!bodyEl || !navigator.clipboard) return;
                try {
                    await navigator.clipboard.writeText(bodyEl.textContent || '');
                    const prev = copyResponseBtn.textContent;
                    copyResponseBtn.textContent = 'Copied!';
                    setTimeout(() => {
                        copyResponseBtn.textContent = prev;
                    }, 1500);
                } catch (err) {
                    console.warn('Clipboard copy failed:', err);
                }
            });
        }

        renderPresetsIfEmpty();
    }

    document.addEventListener('DOMContentLoaded', initApiExplorer);

    window.ApiExplorer = {
        getToken: getStoredToken,
        setToken: setStoredToken,
        executeRequest
    };
})();
