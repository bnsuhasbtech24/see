/**
 * @file dashboard.module.js
 * @module DashboardModule
 * @description Enterprise dashboard analytics and activity monitoring controller.
 * Responsible for aggregating file statistics, favorite counts, and generating
 * real-time interactive feeds of recent user operations.
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * Maximum number of recent activity items to display in the overview widget.
     * @constant {number}
     */
    const MAX_RECENT_ITEMS = 5;

    /**
     * @namespace DashboardModule
     */
    const DashboardModule = {
        /**
         * Fetches and aggregates dashboard metrics (total files, favorites, recent activities)
         * from the REST API and renders them in the corresponding summary widgets.
         *
         * @async
         * @function loadStats
         * @returns {Promise<void>}
         * @throws {Error} Logs and catches errors silently without crashing the dashboard view.
         */
        loadStats: async function () {
            try {
                const [recentRes, myFilesRes, favoritesRes] = await Promise.all([
                    window.apiFetch('/files/recent'),
                    window.apiFetch('/files/my-files'),
                    window.apiFetch('/files/favorites')
                ]);

                const recent = (recentRes && recentRes.data) ? recentRes.data : [];
                const myFiles = (myFilesRes && myFilesRes.data) ? myFilesRes.data : [];
                const favorites = (favoritesRes && favoritesRes.data) ? favoritesRes.data : [];

                // Update numerical counter badges
                const totalFilesEl = document.getElementById('dashboard-total-files');
                if (totalFilesEl) {
                    totalFilesEl.textContent = myFiles.length;
                }

                const totalFavoritesEl = document.getElementById('dashboard-total-favorites');
                if (totalFavoritesEl) {
                    totalFavoritesEl.textContent = favorites.length;
                }

                // Render recent activity feed widget
                this.renderRecentActivity(recent);
            } catch (error) {
                console.error('[DashboardModule] Failed to load dashboard statistics:', error);
            }
        },

        /**
         * Generates and inserts DOM markup for the recent activity feed widget.
         *
         * @function renderRecentActivity
         * @param {Array<Object>} recentFiles - List of recently interacted or uploaded file objects.
         * @returns {void}
         */
        renderRecentActivity: function (recentFiles) {
            const container = document.getElementById('dashboard-recent-activity');
            if (!container) return;

            if (!Array.isArray(recentFiles) || recentFiles.length === 0) {
                container.innerHTML = '<p style="color: var(--text-muted); font-size: 0.9rem; text-align: center; margin-top: 20px;">No recent activity recorded.</p>';
                return;
            }

            container.innerHTML = recentFiles.slice(0, MAX_RECENT_ITEMS).map(file => {
                const fileName = file.originalName || file.name || 'Untitled File';
                const dateStr = file.createdAt ? new Date(file.createdAt).toLocaleDateString() : 'Just now';

                return `
                    <div style="background: rgba(255,255,255,0.05); padding: 12px 16px; border-radius: 8px; display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; border: 1px solid rgba(255,255,255,0.03); transition: var(--transition);">
                        <div style="display: flex; align-items: center; gap: 12px; overflow: hidden;">
                            <div style="color: var(--primary);">
                                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/></svg>
                            </div>
                            <span style="color: #fff; font-weight: 500; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 250px;" title="${fileName}">${fileName}</span>
                        </div>
                        <span style="color: var(--text-muted); font-size: 0.8rem; flex-shrink: 0;">${dateStr}</span>
                    </div>
                `;
            }).join('');
        }
    };

    // Expose module globally
    global.DashboardModule = DashboardModule;

})(window);
