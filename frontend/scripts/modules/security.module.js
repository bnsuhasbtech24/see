/**
 * @file security.module.js
 * @module SecurityModule
 * @description Enterprise security and account identity management controller.
 * Manages user profile retrieval, storage quota telemetry monitoring, and TOTP
 * Two-Factor Authentication (2FA) QR code enrollment and verification workflows.
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * @namespace SecurityModule
     */
    const SecurityModule = {
        /**
         * Initializes 2FA enrollment and verification event listeners and loads user profile quota.
         *
         * @function init
         * @returns {void}
         */
        init: function () {
            this.setup2faEnrollment();
            this.setup2faVerification();
            this.loadUserProfile();
        },

        /**
         * Configures the click listener for initiating TOTP 2FA setup (generating QR code and secret).
         *
         * @function setup2faEnrollment
         * @returns {void}
         */
        setup2faEnrollment: function () {
            const setup2faBtn = document.getElementById('setup-2fa-btn');
            if (!setup2faBtn) return;

            setup2faBtn.addEventListener('click', async () => {
                setup2faBtn.disabled = true;
                setup2faBtn.innerHTML = 'Generating...';

                try {
                    const res = await window.apiFetch('/auth/2fa/setup', { method: 'POST' });
                    if (res && res.data) {
                        const qrCodeImg = document.getElementById('qr-code-img');
                        const secretKeyEl = document.getElementById('secret-key-display');
                        const setupArea = document.getElementById('2fa-setup-area');

                        if (qrCodeImg) qrCodeImg.src = res.data.qrCode;
                        if (secretKeyEl) secretKeyEl.textContent = res.data.secret;
                        if (setupArea) setupArea.style.display = 'block';
                        setup2faBtn.style.display = 'none';
                    }
                } catch (error) {
                    window.showAlert(error.message || 'Failed to initialize 2FA enrollment.', 'error');
                    setup2faBtn.disabled = false;
                    setup2faBtn.innerHTML = 'Setup 2FA';
                }
            });
        },

        /**
         * Configures the click listener for verifying and enabling TOTP 2FA with a 6-digit code.
         *
         * @function setup2faVerification
         * @returns {void}
         */
        setup2faVerification: function () {
            const enable2faBtn = document.getElementById('enable-2fa-btn');
            if (!enable2faBtn) return;

            enable2faBtn.addEventListener('click', async () => {
                const codeInput = document.getElementById('verify-2fa-code');
                const code = codeInput ? codeInput.value.trim() : '';

                if (!code || code.length !== 6) {
                    window.showAlert('Please enter a valid 6-digit verification code.', 'error');
                    return;
                }

                enable2faBtn.disabled = true;
                enable2faBtn.innerHTML = 'Verifying...';

                try {
                    await window.apiFetch('/auth/2fa/enable', {
                        method: 'POST',
                        body: JSON.stringify({ code })
                    });
                    window.showAlert('Two-Factor Authentication successfully enabled!', 'success');

                    const setupArea = document.getElementById('2fa-setup-area');
                    if (setupArea) {
                        setupArea.innerHTML = `
                            <div style="color: var(--success); font-size: 1.1rem; text-align: center; padding: 32px 0;">
                                <svg xmlns="http://www.w3.org/2000/svg" width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" style="margin-bottom: 16px;"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/></svg>
                                <br>Two-Factor Authentication is currently ENABLED.
                            </div>
                        `;
                    }
                } catch (error) {
                    window.showAlert(error.message || 'Failed to verify TOTP code.', 'error');
                    enable2faBtn.disabled = false;
                    enable2faBtn.innerHTML = 'Verify & Enable';
                }
            });
        },

        /**
         * Retrieves the authenticated user's profile and updates storage quota meters.
         *
         * @async
         * @function loadUserProfile
         * @returns {Promise<void>}
         */
        loadUserProfile: async function () {
            try {
                const res = await window.apiFetch('/users/me');
                const user = (res && res.data) ? res.data : null;

                if (user) {
                    if (global.StorageService) {
                        global.StorageService.updateQuotaUI(user.usedStorage, user.storageQuota);
                    } else {
                        const used = user.usedStorage || 0;
                        const quota = user.storageQuota || (5 * 1024 * 1024 * 1024);
                        const percent = Math.min(100, (used / quota) * 100);

                        const storageText = document.getElementById('storage-text');
                        if (storageText) storageText.textContent = `${window.UI.formatBytes(used)} / ${window.UI.formatBytes(quota)}`;

                        const bar = document.getElementById('storage-progress');
                        if (bar) {
                            bar.style.width = `${percent}%`;
                            if (percent > 90) bar.style.background = 'var(--danger)';
                            else if (percent > 70) bar.style.background = 'var(--warning)';
                            else bar.style.background = 'var(--primary)';
                        }
                    }
                }
            } catch (error) {
                console.error('[SecurityModule] Failed to retrieve user profile:', error);
            }
        }
    };

    // Expose module globally
    global.SecurityModule = SecurityModule;
    global.loadUserProfile = SecurityModule.loadUserProfile.bind(SecurityModule);

})(window);
