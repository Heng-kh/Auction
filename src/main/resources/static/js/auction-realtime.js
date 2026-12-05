/**
 * auction-realtime.js
 * Real-time STOMP/SockJS auction updates, live countdown timers, and async bid submission.
 *
 * Expected BidUpdateEvent payload:
 * {
 *   auctionId, eventType, currentPrice, nextMinBid,
 *   bidderName, bidTime, totalBids, status, winnerName
 * }
 *
 * Detail Page DOM Contracts:
 * - [data-auction-detail-id] (or #place-bid-form[data-auction-id] / window.AUCTION_CONFIG.auctionId)
 * - #current-price
 * - #next-min-bid
 * - #bid-amount-input
 * - #total-bids
 * - #bid-history-tbody
 * - #auction-status-badge
 * - #winner-banner (optional inner #winner-name)
 * - #bid-toast-container
 * - #place-bid-form (optional #bid-feedback, #place-bid-btn)
 *
 * List Page DOM Contracts:
 * - [data-auction-card-id="{id}"] containing optional:
 *   .auction-card-price / [data-field="currentPrice"]
 *   .auction-card-next-bid / [data-field="nextMinBid"]
 *   .auction-card-bids / [data-field="totalBids"]
 *   .auction-card-status / [data-field="status"]
 *   .auction-card-winner / [data-field="winnerName"]
 *
 * Countdown Elements:
 * - [data-end-time="ISO-8601"] with optional data-start-time and data-status
 */
(function () {
    'use strict';

    const seenEvents = new Set();
    let stompConnected = false;

    /* ----------------------------------------------------------------------
       Formatting & Escaping Helpers
       ---------------------------------------------------------------------- */
    function escapeHtml(value) {
        if (value === null || value === undefined) return '';
        return String(value)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function formatCurrency(amount) {
        if (amount === null || amount === undefined || amount === '') return '$0.00';
        const num = Number(amount);
        if (!Number.isFinite(num)) return String(amount);
        const currency = (window.AUCTION_CONFIG && window.AUCTION_CONFIG.currency) || 'USD';
        try {
            return new Intl.NumberFormat('en-US', {
                style: 'currency',
                currency: currency,
                minimumFractionDigits: 2,
                maximumFractionDigits: 2
            }).format(num);
        } catch (e) {
            return '$' + num.toFixed(2);
        }
    }

    function parseDateValue(raw) {
        if (!raw) return null;
        if (Array.isArray(raw)) {
            const [y, m, d, hh = 0, mm = 0, ss = 0] = raw;
            return new Date(y, (m || 1) - 1, d || 1, hh, mm, ss);
        }
        if (typeof raw === 'number') {
            return new Date(raw);
        }
        const str = String(raw).trim();
        if (!str) return null;
        // Handle Spring LocalDateTime strings like "2026-12-03T18:45:00.123456"
        const normalized = str.replace(/\.\d+$/, '');
        const parsed = new Date(normalized);
        return Number.isNaN(parsed.getTime()) ? null : parsed;
    }

    function formatDateTime(raw) {
        const dt = parseDateValue(raw);
        if (!dt) return raw ? String(raw) : 'Just now';
        return dt.toLocaleString('en-US', {
            month: 'short',
            day: '2-digit',
            hour: '2-digit',
            minute: '2-digit',
            second: '2-digit'
        });
    }

    function getDetailAuctionId() {
        const detailEl = document.querySelector('[data-auction-detail-id]');
        if (detailEl && detailEl.getAttribute('data-auction-detail-id')) {
            return detailEl.getAttribute('data-auction-detail-id').trim();
        }
        const form = document.getElementById('place-bid-form');
        if (form && form.getAttribute('data-auction-id')) {
            return form.getAttribute('data-auction-id').trim();
        }
        if (window.AUCTION_CONFIG && window.AUCTION_CONFIG.auctionId) {
            return String(window.AUCTION_CONFIG.auctionId);
        }
        const match = window.location.pathname.match(/\/auctions\/(\d+)/);
        return match ? match[1] : null;
    }

    function getCsrfHeaders() {
        const headers = {};
        const tokenMeta = document.querySelector('meta[name="_csrf"]');
        const headerMeta = document.querySelector('meta[name="_csrf_header"]');
        if (tokenMeta && headerMeta) {
            const token = tokenMeta.getAttribute('content');
            const headerName = headerMeta.getAttribute('content');
            if (token && headerName) {
                headers[headerName] = token;
            }
        }
        return headers;
    }

    function getJwtToken() {
        return (
            sessionStorage.getItem('ecommerce_jwt_token') ||
            sessionStorage.getItem('jwt_token') ||
            localStorage.getItem('ecommerce_jwt_token') ||
            localStorage.getItem('jwt_token') ||
            null
        );
    }

    /* ----------------------------------------------------------------------
       Toast Notifications
       ---------------------------------------------------------------------- */
    function showBidToast(title, message, variant) {
        const container = document.getElementById('bid-toast-container');
        if (!container) return;

        const colorClass =
            variant === 'danger'
                ? 'text-bg-danger'
                : variant === 'warning'
                ? 'text-bg-warning'
                : variant === 'secondary'
                ? 'text-bg-secondary'
                : 'text-bg-success';

        const toastEl = document.createElement('div');
        toastEl.className = `toast align-items-center ${colorClass} border-0 shadow mb-2 show`;
        toastEl.setAttribute('role', 'alert');
        toastEl.setAttribute('aria-live', 'assertive');
        toastEl.setAttribute('aria-atomic', 'true');

        toastEl.innerHTML = `
            <div class="d-flex">
                <div class="toast-body">
                    <strong class="d-block">${escapeHtml(title)}</strong>
                    <span>${escapeHtml(message)}</span>
                </div>
                <button type="button" class="btn-close btn-close-white me-2 m-auto" aria-label="Close"></button>
            </div>
        `;

        const closeBtn = toastEl.querySelector('.btn-close');
        const removeToast = () => {
            if (toastEl.parentNode) toastEl.parentNode.removeChild(toastEl);
        };
        if (closeBtn) {
            closeBtn.addEventListener('click', removeToast);
        }

        container.appendChild(toastEl);

        if (window.bootstrap && typeof window.bootstrap.Toast === 'function') {
            try {
                const bsToast = new window.bootstrap.Toast(toastEl, { delay: 5000 });
                bsToast.show();
                toastEl.addEventListener('hidden.bs.toast', removeToast);
                return;
            } catch (e) {
                // fallback timer below
            }
        }

        setTimeout(removeToast, 5000);
    }

    /* ----------------------------------------------------------------------
       Status Badge & Winner Banner Updates
       ---------------------------------------------------------------------- */
    function applyStatusBadge(el, status) {
        if (!el || !status) return;
        const upper = String(status).toUpperCase();
        const lower = upper.toLowerCase();
        el.textContent = upper;
        el.classList.remove(
            'bg-success',
            'bg-secondary',
            'bg-warning',
            'bg-danger',
            'bg-info',
            'bg-primary',
            'status-active',
            'status-scheduled',
            'status-ended',
            'status-cancelled'
        );
        el.classList.add('status-badge', `status-${lower}`);
    }

    function toggleBidFormDisabled(disabled, statusText) {
        const form = document.getElementById('place-bid-form');
        if (!form) return;
        const input = document.getElementById('bid-amount-input');
        const submitBtn = document.getElementById('place-bid-btn') || form.querySelector('[type="submit"]');
        if (input) input.disabled = disabled;
        if (submitBtn) {
            submitBtn.disabled = disabled;
            if (disabled && statusText) {
                submitBtn.textContent = statusText === 'CANCELLED' ? 'Auction Cancelled' : 'Auction Ended';
            }
        }
    }

    function updateWinnerBanner(event) {
        const banner = document.getElementById('winner-banner');
        if (!banner) return;

        const statusUpper = event.status ? String(event.status).toUpperCase() : '';
        const isClosed = statusUpper === 'ENDED' || statusUpper === 'CANCELLED' || event.eventType === 'AUCTION_ENDED';

        if (!event.winnerName && !isClosed) {
            return;
        }

        banner.classList.remove('d-none');
        const winnerNameEl = banner.querySelector('#winner-name, [data-field="winnerName"]');
        if (event.winnerName) {
            if (winnerNameEl) {
                winnerNameEl.textContent = event.winnerName;
                const priceEl = banner.querySelector('#winner-price, [data-field="winningAmount"]');
                if (priceEl && event.currentPrice !== undefined && event.currentPrice !== null) {
                    priceEl.textContent = formatCurrency(event.currentPrice);
                }
            } else {
                banner.innerHTML = `
                    <div class="d-flex align-items-center justify-content-between flex-wrap gap-2">
                        <div>
                            <strong class="d-block">Auction Closed — Winner Awarded!</strong>
                            <span>Winner: <strong>${escapeHtml(event.winnerName)}</strong> with a winning bid of <strong>${escapeHtml(formatCurrency(event.currentPrice))}</strong></span>
                        </div>
                    </div>
                `;
            }
        } else if (statusUpper === 'CANCELLED') {
            banner.classList.remove('winner-banner');
            banner.classList.add('alert', 'alert-danger', 'mb-3');
            banner.textContent = 'This auction has been cancelled.';
        } else if (statusUpper === 'ENDED') {
            banner.innerHTML = '<strong>Auction Ended</strong> — No qualifying winning bid met the requirements.';
        }
    }

    /* ----------------------------------------------------------------------
       Detail Page & List Card Event Handlers
       ---------------------------------------------------------------------- */
    function prependBidRow(event) {
        const tbody = document.getElementById('bid-history-tbody');
        if (!tbody || !event.bidderName) return;

        const priceKey =
            event.currentPrice !== undefined && event.currentPrice !== null
                ? Number(event.currentPrice).toFixed(2)
                : '';
        const eventKey = `${event.auctionId || ''}:${event.bidderName}:${priceKey}`;
        if (seenEvents.has(eventKey)) return;
        seenEvents.add(eventKey);

        const emptyRow = tbody.querySelector('#empty-bids-row, #no-bids-row, [data-empty-bids]');
        if (emptyRow) {
            emptyRow.remove();
        }

        const tr = document.createElement('tr');
        tr.className = 'bid-row-new';
        tr.innerHTML = `
            <td>
                <span class="fw-semibold">${escapeHtml(event.bidderName)}</span>
                <span class="badge bg-primary-subtle text-primary ms-1">New</span>
            </td>
            <td class="fw-bold text-success">${escapeHtml(formatCurrency(event.currentPrice))}</td>
            <td class="text-muted small">${escapeHtml(formatDateTime(event.bidTime))}</td>
        `;
        tbody.prepend(tr);
    }

    function handleDetailPageUpdate(event) {
        const detailAuctionId = getDetailAuctionId();
        if (!detailAuctionId || String(event.auctionId) !== String(detailAuctionId)) {
            return;
        }

        if (event.currentPrice !== undefined && event.currentPrice !== null) {
            const currentPriceEl = document.getElementById('current-price');
            if (currentPriceEl) {
                currentPriceEl.textContent = formatCurrency(event.currentPrice);
            }
        }

        if (event.nextMinBid !== undefined && event.nextMinBid !== null) {
            const nextMinEl = document.getElementById('next-min-bid');
            if (nextMinEl) {
                nextMinEl.textContent = formatCurrency(event.nextMinBid);
            }

            const bidInput = document.getElementById('bid-amount-input');
            if (bidInput) {
                const minVal = Number(event.nextMinBid).toFixed(2);
                bidInput.setAttribute('min', minVal);
                bidInput.setAttribute('placeholder', `Min ${formatCurrency(event.nextMinBid)}`);
                const currentInputNum = Number(bidInput.value);
                if (!bidInput.value || !Number.isFinite(currentInputNum) || currentInputNum < Number(event.nextMinBid)) {
                    bidInput.value = minVal;
                }
            }
        }

        if (event.totalBids !== undefined && event.totalBids !== null) {
            const totalBidsEl = document.getElementById('total-bids');
            if (totalBidsEl) {
                totalBidsEl.textContent = String(event.totalBids);
            }
        }

        if (event.status) {
            const statusBadge = document.getElementById('auction-status-badge');
            applyStatusBadge(statusBadge, event.status);

            document.querySelectorAll('[data-end-time]').forEach((el) => {
                el.setAttribute('data-status', String(event.status).toUpperCase());
            });
            refreshAllCountdowns();

            const upper = String(event.status).toUpperCase();
            if (upper === 'ENDED' || upper === 'CANCELLED') {
                toggleBidFormDisabled(true, upper);
            } else if (upper === 'ACTIVE') {
                toggleBidFormDisabled(false);
            }
        }

        const eventType = event.eventType ? String(event.eventType).toUpperCase() : '';
        if (eventType === 'BID_PLACED' || (event.bidderName && eventType !== 'AUCTION_ENDED' && eventType !== 'AUCTION_CLOSED')) {
            prependBidRow(event);
            showBidToast(
                'New Bid Placed!',
                `${event.bidderName} bid ${formatCurrency(event.currentPrice)}`,
                'success'
            );
        } else if (eventType === 'AUCTION_STARTED') {
            showBidToast('Auction Live!', 'Bidding is now open.', 'success');
        } else if (eventType === 'AUCTION_ENDED' || eventType === 'AUCTION_CLOSED' || event.status === 'ENDED') {
            updateWinnerBanner(event);
            const msg = event.winnerName
                ? `Won by ${event.winnerName} at ${formatCurrency(event.currentPrice)}`
                : 'This auction has ended.';
            showBidToast('Auction Ended', msg, 'warning');
        } else if (event.status === 'CANCELLED') {
            updateWinnerBanner(event);
            showBidToast('Auction Cancelled', 'This auction was cancelled.', 'danger');
        }

        if (event.winnerName) {
            updateWinnerBanner(event);
        }
    }

    function handleListPageUpdate(event) {
        if (!event || event.auctionId === undefined || event.auctionId === null) return;
        const cards = document.querySelectorAll(`[data-auction-card-id="${event.auctionId}"]`);
        if (!cards.length) return;

        cards.forEach((card) => {
            if (event.currentPrice !== undefined && event.currentPrice !== null) {
                const priceEl = card.querySelector('.auction-card-price, [data-field="currentPrice"]');
                if (priceEl) priceEl.textContent = formatCurrency(event.currentPrice);
            }

            if (event.nextMinBid !== undefined && event.nextMinBid !== null) {
                const nextEl = card.querySelector('.auction-card-next-bid, [data-field="nextMinBid"]');
                if (nextEl) nextEl.textContent = formatCurrency(event.nextMinBid);
            }

            if (event.totalBids !== undefined && event.totalBids !== null) {
                const bidsEl = card.querySelector('.auction-card-bids, [data-field="totalBids"]');
                if (bidsEl) bidsEl.textContent = String(event.totalBids);
            }

            if (event.status) {
                const statusEl = card.querySelector('.auction-card-status, [data-field="status"]');
                applyStatusBadge(statusEl, event.status);

                const countdownEl = card.querySelector('[data-end-time]');
                if (countdownEl) {
                    countdownEl.setAttribute('data-status', String(event.status).toUpperCase());
                }
            }

            if (event.winnerName) {
                const winnerEl = card.querySelector('.auction-card-winner, [data-field="winnerName"]');
                if (winnerEl) {
                    winnerEl.textContent = `Winner: ${event.winnerName}`;
                    winnerEl.classList.remove('d-none');
                }
            }

            card.classList.remove('auction-card-updated');
            void card.offsetWidth; // trigger reflow for flash animation
            card.classList.add('auction-card-updated');
        });

        refreshAllCountdowns();

        // Show toast on list page too if container exists and not already handled by detail handler
        const detailAuctionId = getDetailAuctionId();
        if (!detailAuctionId && event.eventType === 'BID_PLACED' && event.bidderName) {
            showBidToast(
                `Auction #${event.auctionId} Updated`,
                `${event.bidderName} bid ${formatCurrency(event.currentPrice)}`,
                'success'
            );
        }
    }

    function processBidUpdateEvent(rawBody) {
        let event;
        try {
            event = typeof rawBody === 'string' ? JSON.parse(rawBody) : rawBody;
        } catch (err) {
            console.warn('Invalid BidUpdateEvent payload:', err);
            return;
        }
        if (!event) return;
        handleDetailPageUpdate(event);
        handleListPageUpdate(event);
    }

    /* ----------------------------------------------------------------------
       WebSocket (SockJS + STOMP) Connection Manager
       ---------------------------------------------------------------------- */
    function updateWsStatusIndicator(connected) {
        stompConnected = connected;
        const indicator = document.getElementById('ws-connection-status');
        if (!indicator) return;
        indicator.textContent = connected ? 'Live Connected' : 'Reconnecting...';
        indicator.className = connected
            ? 'badge bg-success-subtle text-success'
            : 'badge bg-warning-subtle text-warning';
    }

    function subscribeTopics(client) {
        const detailAuctionId = getDetailAuctionId();
        const hasListCards = document.querySelectorAll('[data-auction-card-id], [data-auctions-list]').length > 0;

        if (detailAuctionId) {
            client.subscribe(`/topic/auctions/${detailAuctionId}`, (msg) => {
                processBidUpdateEvent(msg.body);
            });
        }
        if (hasListCards) {
            client.subscribe('/topic/auctions', (msg) => {
                processBidUpdateEvent(msg.body);
            });
        }
    }

    function initWebSocket() {
        const detailAuctionId = getDetailAuctionId();
        const hasListCards = document.querySelectorAll('[data-auction-card-id], [data-auctions-list]').length > 0;
        if (!detailAuctionId && !hasListCards) {
            return;
        }

        if (typeof window.SockJS === 'undefined') {
            console.warn('SockJS not loaded; live WebSocket updates disabled.');
            return;
        }

        // Support @stomp/stompjs (window.StompJs.Client)
        if (window.StompJs && typeof window.StompJs.Client === 'function') {
            const client = new window.StompJs.Client({
                webSocketFactory: () => new window.SockJS('/ws'),
                reconnectDelay: 5000,
                heartbeatIncoming: 10000,
                heartbeatOutgoing: 10000,
                debug: () => {}
            });

            client.onConnect = () => {
                updateWsStatusIndicator(true);
                subscribeTopics(client);
            };
            client.onWebSocketClose = () => {
                updateWsStatusIndicator(false);
            };
            client.onStompError = (frame) => {
                console.warn('STOMP error:', frame && frame.headers ? frame.headers.message : frame);
            };

            client.activate();
            return;
        }

        // Support classic stompjs (window.Stomp.over)
        if (window.Stomp && typeof window.Stomp.over === 'function') {
            const connectLegacy = () => {
                const socket = new window.SockJS('/ws');
                const client = window.Stomp.over(socket);
                client.debug = null;
                client.connect(
                    {},
                    () => {
                        updateWsStatusIndicator(true);
                        subscribeTopics(client);
                    },
                    () => {
                        updateWsStatusIndicator(false);
                        setTimeout(connectLegacy, 5000);
                    }
                );
            };
            connectLegacy();
        }
    }

    /* ----------------------------------------------------------------------
       Live Countdown Timers ([data-end-time])
       ---------------------------------------------------------------------- */
    function formatRemainingMs(ms) {
        if (ms <= 0) return '00s';
        const totalSeconds = Math.floor(ms / 1000);
        const days = Math.floor(totalSeconds / 86400);
        const hours = Math.floor((totalSeconds % 86400) / 3600);
        const minutes = Math.floor((totalSeconds % 3600) / 60);
        const seconds = totalSeconds % 60;

        const pad = (n) => String(n).padStart(2, '0');
        if (days > 0) {
            return `${days}d ${pad(hours)}h ${pad(minutes)}m ${pad(seconds)}s`;
        }
        return `${pad(hours)}:${pad(minutes)}:${pad(seconds)}`;
    }

    function updateCountdownElement(el) {
        const status = (el.getAttribute('data-status') || '').toUpperCase();
        if (status === 'ENDED') {
            el.textContent = 'Ended';
            el.classList.remove('countdown-urgent');
            return;
        }
        if (status === 'CANCELLED') {
            el.textContent = 'Cancelled';
            el.classList.remove('countdown-urgent');
            return;
        }

        const now = Date.now();
        const startRaw = el.getAttribute('data-start-time');
        const endRaw = el.getAttribute('data-end-time');
        const startDate = parseDateValue(startRaw);
        const endDate = parseDateValue(endRaw);

        if (status === 'SCHEDULED' && startDate && startDate.getTime() > now) {
            el.textContent = `Starts in ${formatRemainingMs(startDate.getTime() - now)}`;
            el.classList.remove('countdown-urgent');
            return;
        }

        if (!endDate) return;
        const diff = endDate.getTime() - now;
        if (diff <= 0) {
            el.textContent = 'Ended';
            el.classList.remove('countdown-urgent');
            return;
        }

        el.textContent = formatRemainingMs(diff);
        if (diff <= 5 * 60 * 1000) {
            el.classList.add('countdown-urgent');
        } else {
            el.classList.remove('countdown-urgent');
        }
    }

    function refreshAllCountdowns() {
        document.querySelectorAll('[data-end-time]').forEach(updateCountdownElement);
    }

    function initCountdowns() {
        const elements = document.querySelectorAll('[data-end-time]');
        if (!elements.length) return;
        refreshAllCountdowns();
        setInterval(refreshAllCountdowns, 1000);
    }

    /* ----------------------------------------------------------------------
       Async Bid Form Submission (#place-bid-form)
       ---------------------------------------------------------------------- */
    function getOrCreateFeedbackEl(form) {
        let feedback = document.getElementById('bid-feedback');
        if (!feedback) {
            feedback = document.createElement('div');
            feedback.id = 'bid-feedback';
            feedback.className = 'mt-2';
            form.appendChild(feedback);
        }
        return feedback;
    }

    function showBidFeedback(form, message, isError) {
        const feedback = getOrCreateFeedbackEl(form);
        const input = document.getElementById('bid-amount-input');
        if (isError) {
            feedback.className = 'alert alert-danger py-2 px-3 small mt-2 mb-0';
            feedback.textContent = message;
            if (input) input.classList.add('is-invalid');
        } else {
            feedback.className = 'alert alert-success py-2 px-3 small mt-2 mb-0';
            feedback.textContent = message;
            if (input) input.classList.remove('is-invalid');
        }
    }

    function initPlaceBidForm() {
        const form = document.getElementById('place-bid-form');
        if (!form) return;

        const input = document.getElementById('bid-amount-input');
        if (input) {
            input.addEventListener('input', () => {
                input.classList.remove('is-invalid');
            });
        }

        form.addEventListener('submit', async (e) => {
            e.preventDefault();

            const auctionId = getDetailAuctionId();
            const submitBtn = document.getElementById('place-bid-btn') || form.querySelector('[type="submit"]');
            const rawVal = input ? input.value.trim() : '';
            const amount = Number(rawVal);

            if (!rawVal || !Number.isFinite(amount) || amount <= 0) {
                showBidFeedback(form, 'Please enter a valid positive bid amount.', true);
                return;
            }

            const minAttr = input ? Number(input.getAttribute('min')) : 0;
            if (Number.isFinite(minAttr) && minAttr > 0 && amount < minAttr) {
                showBidFeedback(
                    form,
                    `Bid must be at least ${formatCurrency(minAttr)}.`,
                    true
                );
                return;
            }

            const apiUrl = form.getAttribute('data-api-url');
            const actionUrl = form.getAttribute('action') || (auctionId ? `/api/auctions/${auctionId}/bids` : '');
            const targetUrl = apiUrl || actionUrl;
            if (!targetUrl) {
                showBidFeedback(form, 'Bid endpoint URL is not configured.', true);
                return;
            }

            const useJsonMode =
                form.getAttribute('data-submit-mode') === 'json' ||
                Boolean(apiUrl) ||
                targetUrl.includes('/api/');

            const headers = {
                Accept: 'application/json, text/plain, */*',
                'X-Requested-With': 'XMLHttpRequest',
                ...getCsrfHeaders()
            };

            let body;
            if (useJsonMode) {
                headers['Content-Type'] = 'application/json';
                const jwt = getJwtToken();
                if (jwt) {
                    headers['Authorization'] = `Bearer ${jwt}`;
                }
                body = JSON.stringify({ amount: amount });
            } else {
                const formData = new FormData(form);
                formData.set('amount', String(amount));
                body = new URLSearchParams(formData);
                headers['Content-Type'] = 'application/x-www-form-urlencoded;charset=UTF-8';
            }

            const originalBtnHtml = submitBtn ? submitBtn.innerHTML : '';
            if (submitBtn) {
                submitBtn.disabled = true;
                submitBtn.innerHTML = '<span class="spinner-border spinner-border-sm me-1" role="status" aria-hidden="true"></span>Placing Bid...';
            }

            try {
                const response = await fetch(targetUrl, {
                    method: (form.getAttribute('method') || 'POST').toUpperCase(),
                    headers: headers,
                    credentials: 'same-origin',
                    body: body
                });

                if (response.redirected && response.url && response.url.includes('/login')) {
                    showBidFeedback(form, 'Please sign in to place a bid.', true);
                    return;
                }

                const contentType = (response.headers.get('content-type') || '').toLowerCase();
                let payload = null;
                let textBody = '';

                if (contentType.includes('application/json')) {
                    payload = await response.json();
                } else {
                    textBody = await response.text();
                }

                if (!response.ok) {
                    let errMsg = `Unable to place bid (HTTP ${response.status}).`;
                    if (response.status === 401 || response.status === 403) {
                        errMsg = 'You must be signed in as a customer to place a bid.';
                    } else if (payload) {
                        if (payload.errors && typeof payload.errors === 'object' && !Array.isArray(payload.errors)) {
                            const fieldMsgs = Object.values(payload.errors).filter(Boolean).join('; ');
                            errMsg = fieldMsgs || payload.message || errMsg;
                        } else if (payload.message) {
                            errMsg = payload.message;
                        } else if (payload.error) {
                            errMsg = payload.error;
                        } else if (Array.isArray(payload.errors) && payload.errors.length) {
                            errMsg = payload.errors[0];
                        }
                    }
                    showBidFeedback(form, errMsg, true);
                    return;
                }

                if (payload && payload.success === false) {
                    showBidFeedback(form, payload.message || 'Bid was rejected.', true);
                    return;
                }

                if (!contentType.includes('application/json') && textBody) {
                    // Check if MVC redirect returned HTML containing an error flash alert
                    const doc = new DOMParser().parseFromString(textBody, 'text/html');
                    const errorAlert = doc.querySelector('.alert-danger, [data-flash-error]');
                    if (errorAlert && errorAlert.textContent.trim()) {
                        showBidFeedback(form, errorAlert.textContent.trim(), true);
                        return;
                    }
                }

                showBidFeedback(form, `Bid of ${formatCurrency(amount)} placed successfully!`, false);

                // If REST returned event/bid data and STOMP hasn't updated yet, apply gracefully
                const data = payload && payload.data ? payload.data : payload;
                if (data && data.currentPrice !== undefined) {
                    processBidUpdateEvent({
                        auctionId: data.auctionId || auctionId,
                        eventType: 'BID_PLACED',
                        currentPrice: data.currentPrice,
                        nextMinBid: data.nextMinBid,
                        bidderName: data.bidderName,
                        bidTime: data.bidTime,
                        totalBids: data.totalBids,
                        status: data.status || 'ACTIVE',
                        winnerName: data.winnerName || null
                    });
                } else if (!stompConnected && data && data.amount !== undefined) {
                    processBidUpdateEvent({
                        auctionId: data.auctionId || auctionId,
                        eventType: 'BID_PLACED',
                        currentPrice: data.amount,
                        bidderName: data.bidderName || 'You',
                        bidTime: data.bidTime,
                        status: 'ACTIVE'
                    });
                } else if (!stompConnected && !contentType.includes('application/json')) {
                    setTimeout(() => window.location.reload(), 600);
                }
            } catch (err) {
                console.error('Place bid failed:', err);
                showBidFeedback(form, 'Network error while placing bid. Please try again.', true);
            } finally {
                if (submitBtn) {
                    const statusBadge = document.getElementById('auction-status-badge');
                    const currentStatus = statusBadge ? statusBadge.textContent.trim().toUpperCase() : '';
                    const closed = currentStatus === 'ENDED' || currentStatus === 'CANCELLED';
                    submitBtn.disabled = closed;
                    if (!closed) {
                        submitBtn.innerHTML = originalBtnHtml;
                    }
                }
            }
        });
    }

    /* ----------------------------------------------------------------------
       Bootstrap Initialization
       ---------------------------------------------------------------------- */
    document.addEventListener('DOMContentLoaded', () => {
        initCountdowns();
        initPlaceBidForm();
        initWebSocket();
    });

    // Expose safe helper for testing or template hooks
    window.AuctionRealtime = {
        processBidUpdateEvent,
        refreshAllCountdowns,
        formatCurrency
    };
})();
