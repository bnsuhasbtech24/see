/**
 * @file sharing.module.js
 * @module SharingModule
 * @description Enterprise cryptographic file sharing and distribution controller.
 * Manages both Internal (peer-to-peer within the enterprise vault) and External (public links with expiration,
 * password protection, and automated email delivery) sharing workflows.
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * @namespace SharingModule
     */
    const SharingModule = {
        /**
         * Initializes share modal event listeners and form submit handlers.
         *
         * @function init
         * @returns {void}
         */
        init: function () {
            this.setupTabSwitching();
            this.setupInternalShareForm();
            this.setupPublicLinkForm();
        },

        /**
         * Configures UI tab switching between Internal Share and Public Link generation modes.
         *
         * @function setupTabSwitching
         * @returns {void}
         */
        setupTabSwitching: function () {
            const tabBtnInternal = document.getElementById('tab-btn-internal');
            const tabBtnPublic = document.getElementById('tab-btn-public');
            const formInternal = document.getElementById('internal-share-form');
            const formPublic = document.getElementById('public-link-form');
            const publicLinkResult = document.getElementById('public-link-result');

            if (!tabBtnInternal || !tabBtnPublic) return;

            tabBtnInternal.addEventListener('click', (e) => {
                e.preventDefault();
                tabBtnInternal.style.borderBottom = '2px solid var(--primary)';
                tabBtnInternal.style.color = 'var(--primary)';
                tabBtnPublic.style.borderBottom = 'none';
                tabBtnPublic.style.color = 'var(--text-main)';
                if (formInternal) formInternal.style.display = 'block';
                if (formPublic) formPublic.style.display = 'none';
                if (publicLinkResult) publicLinkResult.style.display = 'none';
            });

            tabBtnPublic.addEventListener('click', (e) => {
                e.preventDefault();
                tabBtnPublic.style.borderBottom = '2px solid var(--primary)';
                tabBtnPublic.style.color = 'var(--primary)';
                tabBtnInternal.style.borderBottom = 'none';
                tabBtnInternal.style.color = 'var(--text-main)';
                if (formPublic) formPublic.style.display = 'block';
                if (formInternal) formInternal.style.display = 'none';
            });
        },

        /**
         * Attaches submit listener for sharing files internally with other registered vault users.
         *
         * @function setupInternalShareForm
         * @returns {void}
         */
        setupInternalShareForm: function () {
            const formInternal = document.getElementById('internal-share-form');
            if (!formInternal) return;

            formInternal.addEventListener('submit', async (e) => {
                e.preventDefault();
                const fileIdEl = document.getElementById('share-file-id');
                const recipientEl = document.getElementById('share-recipient-select');
                const shareModeEl = document.querySelector('input[name="share-mode"]:checked');

                if (!fileIdEl || !recipientEl || !shareModeEl) return;

                const fileId = fileIdEl.value;
                const receiverUsername = recipientEl.value;
                const burnAfterReading = (shareModeEl.value === 'onetime');

                if (!receiverUsername) return;

                const btn = e.target.querySelector('button[type="submit"]');
                if (btn) {
                    btn.disabled = true;
                    btn.textContent = 'Sharing...';
                }

                try {
                    const url = `/files/${fileId}/share?receiverUsername=${encodeURIComponent(receiverUsername)}&burnAfterReading=${burnAfterReading}`;
                    const res = await window.apiFetch(url, { method: 'POST' });
                    const pwd = res.data;

                    window.showAlert('File shared securely! Password: ' + pwd, 'success');
                    alert(`File shared successfully!\n\nIMPORTANT: The recipient needs this password to access the file:\n${pwd}`);
                    window.UI.hideModal('share-modal');
                } catch (error) {
                    window.showAlert(error.message || 'Share transmission failed.', 'error');
                } finally {
                    if (btn) {
                        btn.disabled = false;
                        btn.textContent = 'Secure Share';
                    }
                }
            });
        },

        /**
         * Attaches submit listener for generating password-protected public share links.
         *
         * @function setupPublicLinkForm
         * @returns {void}
         */
        setupPublicLinkForm: function () {
            const formPublic = document.getElementById('public-link-form');
            if (!formPublic) return;

            formPublic.addEventListener('submit', async (e) => {
                e.preventDefault();
                const fileIdEl = document.getElementById('share-file-id');
                const passwordEl = document.getElementById('public-link-password');
                const emailEl = document.getElementById('public-link-email');
                const publicLinkResult = document.getElementById('public-link-result');
                const generatedLinkUrlEl = document.getElementById('generated-link-url');

                if (!fileIdEl || !passwordEl) return;

                const fileId = fileIdEl.value;
                const password = passwordEl.value;
                const email = emailEl ? emailEl.value.trim() : '';

                if (!password) return;

                const btn = e.target.querySelector('button[type="submit"]');
                if (btn) {
                    btn.disabled = true;
                    btn.textContent = 'Generating...';
                }

                try {
                    const formData = new FormData();
                    formData.append('password', password);

                    let url = `/files/${fileId}/public-link`;
                    if (email) {
                        formData.append('recipientEmail', email);
                        url = `/files/${fileId}/public-link/email`;
                    }

                    const res = await window.apiFetch(url, {
                        method: 'POST',
                        body: formData
                    });

                    const linkId = res.data;
                    const linkUrl = `${window.location.origin}/pages/public-share.html?linkId=${linkId}`;

                    if (generatedLinkUrlEl) generatedLinkUrlEl.value = linkUrl;
                    if (publicLinkResult) publicLinkResult.style.display = 'block';

                    if (email) {
                        window.showAlert('Public link generated and emailed successfully!', 'success');
                    } else {
                        window.showAlert('Public link generated successfully.', 'success');
                    }
                } catch (error) {
                    window.showAlert(error.message || 'Failed to generate public link.', 'error');
                } finally {
                    if (btn) {
                        btn.disabled = false;
                        btn.textContent = 'Generate Public Link';
                    }
                }
            });
        },

        /**
         * Opens the secure share modal and populates available recipient users from the enterprise directory.
         *
         * @async
         * @function openShareModal
         * @param {string} fileId - UUID of the file being shared.
         * @returns {Promise<void>}
         */
        openShareModal: async function (fileId) {
            const fileIdEl = document.getElementById('share-file-id');
            if (fileIdEl) fileIdEl.value = fileId;

            const formInternal = document.getElementById('internal-share-form');
            const formPublic = document.getElementById('public-link-form');
            const publicLinkResult = document.getElementById('public-link-result');

            if (formInternal) formInternal.reset();
            if (formPublic) formPublic.reset();
            if (publicLinkResult) publicLinkResult.style.display = 'none';

            try {
                const res = await window.apiFetch('/users');
                const users = (res && res.data) ? res.data : [];
                const select = document.getElementById('share-recipient-select');

                if (select) {
                    select.innerHTML = '<option value="" disabled selected>Select a secure contact...</option>';
                    const currentUsername = localStorage.getItem('username');

                    users.forEach(u => {
                        if (u.username !== currentUsername) {
                            const opt = document.createElement('option');
                            opt.value = u.username;
                            opt.textContent = `${u.username} (${u.email})`;
                            select.appendChild(opt);
                        }
                    });
                }
            } catch (error) {
                console.error('[SharingModule] Error loading users:', error);
            }

            window.UI.showModal('share-modal');
        }
    };

    // Expose module and openShareModal globally
    global.SharingModule = SharingModule;
    global.openShareModal = SharingModule.openShareModal.bind(SharingModule);

})(window);
