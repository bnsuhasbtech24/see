/**
 * @file storage.service.js
 * @module StorageService
 * @description Enterprise storage management service for the Secure File Storage application.
 * Handles retrieval of user storage quotas, byte unit conversions, and responsive
 * visual progress bar updates with color-coded severity thresholds.
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * Default storage quota allocation (5 GB in bytes) applied when server quota is undefined.
     * @constant {number}
     */
    const DEFAULT_QUOTA_BYTES = 5 * 1024 * 1024 * 1024;

    /**
     * Threshold percentages for storage visual alerts.
     * @constant {Object}
     */
    const THRESHOLDS = {
        WARNING: 70,
        DANGER: 90
    };

    /**
     * @namespace StorageService
     */
    const StorageService = {
        /**
         * Formats a raw byte count into a human-readable string representation (KB, MB, GB, TB).
         *
         * @function formatBytes
         * @param {number|string} bytes - The numerical size in bytes.
         * @param {number} [decimals=2] - The number of decimal places to include.
         * @returns {string} Formatted string (e.g., "1.25 MB").
         */
        formatBytes: function (bytes, decimals = 2) {
            if (!+bytes) return '0 Bytes';
            const k = 1024;
            const dm = decimals < 0 ? 0 : decimals;
            const sizes = ['Bytes', 'KB', 'MB', 'GB', 'TB'];
            const i = Math.floor(Math.log(bytes) / Math.log(k));
            return `${parseFloat((bytes / Math.pow(k, i)).toFixed(dm))} ${sizes[i]}`;
        },

        /**
         * Fetches current user storage statistics from the backend API and synchronizes the
         * UI storage indicator widget (progress bar and text label).
         *
         * @async
         * @function updateQuotaUI
         * @returns {Promise<Object|null>} The user profile object containing storage statistics, or null upon failure.
         * @throws {Error} Logs and rethrows errors encountered during quota retrieval.
         */
        updateQuotaUI: async function () {
            try {
                const res = await window.apiFetch('/users/me');
                if (!res || !res.data) {
                    return null;
                }

                const user = res.data;
                const usedBytes = user.usedStorage || 0;
                const quotaBytes = user.storageQuota || DEFAULT_QUOTA_BYTES;
                const percent = Math.min(100, (usedBytes / quotaBytes) * 100);

                // Update text display
                const storageText = document.getElementById('storage-text');
                if (storageText) {
                    storageText.textContent = `${this.formatBytes(usedBytes)} / ${this.formatBytes(quotaBytes)}`;
                }

                // Update progress bar width and severity coloring
                const progressBar = document.getElementById('storage-progress');
                if (progressBar) {
                    progressBar.style.width = `${percent}%`;
                    if (percent >= THRESHOLDS.DANGER) {
                        progressBar.style.background = 'var(--danger)';
                    } else if (percent >= THRESHOLDS.WARNING) {
                        progressBar.style.background = 'var(--warning)';
                    } else {
                        progressBar.style.background = 'var(--primary)';
                    }
                }

                return user;
            } catch (error) {
                console.error('[StorageService] Failed to update storage quota UI:', error);
                return null;
            }
        }
    };

    // Expose service globally and maintain backwards compatibility
    global.StorageService = StorageService;
    global.updateStorageUI = StorageService.updateQuotaUI.bind(StorageService);

})(window);
