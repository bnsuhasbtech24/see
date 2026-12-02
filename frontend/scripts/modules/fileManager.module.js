/**
 * @file fileManager.module.js
 * @module FileManagerModule
 * @description Enterprise file repository and view controller for the Secure File Storage application.
 * Manages the retrieval, filtering, search, and dynamic DOM rendering of files across
 * distinct view categories (My Files, Received Files, Trashed Files, Favorites, Recent Files).
 * Includes dual-layout rendering support (tabular rows vs. responsive grid cards).
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * @namespace FileManagerModule
     */
    const FileManagerModule = {
        /**
         * Initializes event listeners for search inputs across dashboard tabs.
         *
         * @function init
         * @returns {void}
         */
        init: function () {
            this.setupSearchListeners();
        },

        /**
         * Configures debounced input listeners for quick search and tab-specific search fields.
         *
         * @function setupSearchListeners
         * @returns {void}
         */
        setupSearchListeners: function () {
            // My Files Search
            const searchMyFilesInput = document.getElementById('search-my-files');
            if (searchMyFilesInput) {
                searchMyFilesInput.addEventListener('input', async (e) => {
                    const query = e.target.value.trim();
                    if (query.length === 0) {
                        this.loadMyFiles();
                        return;
                    }
                    if (query.length < 2) return;

                    try {
                        const res = await window.apiFetch(`/files/search?query=${encodeURIComponent(query)}`);
                        const tbody = document.getElementById('my-files-tbody');
                        const gridView = document.getElementById('my-files-grid-view');
                        const files = res.data || [];

                        if (files.length === 0) {
                            const emptyMsg = '<tr><td colspan="4" class="empty-state">No matching files found.</td></tr>';
                            if (tbody) tbody.innerHTML = emptyMsg;
                            if (gridView) gridView.innerHTML = '<div class="empty-state" style="grid-column: 1 / -1;">No matching files found.</div>';
                        } else {
                            if (tbody) tbody.innerHTML = files.map(file => this.createFileRow(file, 'myfiles')).join('');
                            if (gridView) gridView.innerHTML = files.map(file => this.createFileCard(file, 'myfiles')).join('');
                        }
                    } catch (error) {
                        console.error('[FileManagerModule] Error searching My Files:', error);
                    }
                });
            }

            // Dashboard Quick Search
            const dashboardSearch = document.getElementById('dashboard-quick-search');
            if (dashboardSearch) {
                dashboardSearch.addEventListener('keypress', (e) => {
                    if (e.key === 'Enter') {
                        const q = e.target.value.trim();
                        if (q) {
                            const myFilesTabBtn = document.querySelector('.nav-item[data-target="tab-my-files"]');
                            if (myFilesTabBtn) myFilesTabBtn.click();
                            if (searchMyFilesInput) {
                                searchMyFilesInput.value = q;
                                searchMyFilesInput.dispatchEvent(new Event('input'));
                            }
                        }
                    }
                });
            }

            // Received Files Search
            const searchReceivedInput = document.getElementById('search-received-files');
            if (searchReceivedInput) {
                searchReceivedInput.addEventListener('input', async (e) => {
                    const query = e.target.value.trim();
                    if (query.length === 0) {
                        this.loadReceivedFiles();
                        return;
                    }
                    if (query.length < 2) return;

                    try {
                        const res = await window.apiFetch(`/files/search-received?query=${encodeURIComponent(query)}`);
                        const tbody = document.getElementById('received-files-tbody');
                        const files = res.data || [];

                        if (files.length === 0) {
                            if (tbody) tbody.innerHTML = '<tr><td colspan="4" class="empty-state">No matching received files found.</td></tr>';
                        } else {
                            if (tbody) tbody.innerHTML = files.map(file => this.createFileRow(file, 'received')).join('');
                        }
                    } catch (error) {
                        console.error('[FileManagerModule] Error searching Received Files:', error);
                    }
                });
            }
        },

        /**
         * Fetches and renders the directory contents (subfolders and files) for the active folder path.
         *
         * @async
         * @function loadMyFiles
         * @returns {Promise<void>}
         */
        loadMyFiles: async function () {
            if (global.NavigationModule) {
                global.NavigationModule.renderBreadcrumbs();
            }

            const tbody = document.getElementById('my-files-tbody');
            const gridView = document.getElementById('my-files-grid-view');
            if (!tbody || !gridView) return;

            tbody.innerHTML = '<tr><td colspan="4" class="empty-state">Loading files and folders...</td></tr>';
            gridView.innerHTML = '<div class="empty-state" style="grid-column: 1 / -1;">Loading files and folders...</div>';

            try {
                const folderQuery = global.currentFolderId ? `?parentId=${global.currentFolderId}` : '';
                const fileQuery = global.currentFolderId ? `?folderId=${global.currentFolderId}` : '';

                const [folderRes, fileRes] = await Promise.all([
                    window.apiFetch(`/folders${folderQuery}`),
                    window.apiFetch(`/files/my-files${fileQuery}`)
                ]);

                const folders = Array.isArray(folderRes) ? folderRes : (folderRes && folderRes.data ? folderRes.data : []);
                const files = (fileRes && fileRes.data) ? fileRes.data : [];

                // Update root dashboard counter when in root directory
                const dashFilesStat = document.getElementById('dashboard-total-files');
                if (dashFilesStat && !global.currentFolderId) {
                    dashFilesStat.textContent = files.length;
                }

                if (folders.length === 0 && files.length === 0) {
                    const emptyHtml = `
                        <div style="text-align: center; padding: 48px 0;">
                            <img src="../assets/empty_state.png" alt="Empty Vault" style="width: 150px; opacity: 0.8; margin-bottom: 16px;">
                            <div style="color: var(--text-muted);">This directory is currently empty.</div>
                        </div>
                    `;
                    tbody.innerHTML = `<tr><td colspan="4" class="empty-state">${emptyHtml}</td></tr>`;
                    gridView.innerHTML = `<div class="empty-state" style="grid-column: 1 / -1;">${emptyHtml}</div>`;
                    return;
                }

                if (global.isGridView) {
                    let html = folders.map(f => `
                        <div class="file-card folder-card" onclick="window.openFolder('${f.id}', '${f.name}')">
                            <div class="file-card-icon">
                                <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="var(--primary)" stroke-width="1.5"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg>
                            </div>
                            <div class="file-card-name" title="${f.name}">${f.name}</div>
                            <div class="file-card-meta">Folder</div>
                            <div class="file-card-actions" onclick="event.stopPropagation()">
                                <button class="btn btn-ghost" style="padding:4px" onclick="window.openRenameModal('${f.id}', 'folder', '${f.name}')">Rename</button>
                                <button class="btn btn-ghost" style="padding:4px" onclick="window.openMoveModal('${f.id}', 'folder')">Move</button>
                                <button class="btn btn-ghost" style="padding:4px; color: var(--danger);" onclick="window.deleteFolder('${f.id}')">Trash</button>
                            </div>
                        </div>
                    `).join('');

                    html += files.map(file => this.createFileCard(file, 'myfiles')).join('');
                    gridView.innerHTML = html;
                } else {
                    let html = folders.map(f => `
                        <tr>
                            <td style="font-weight: 500; color: #fff; display: flex; align-items: center; gap: 8px; cursor: pointer;" onclick="window.openFolder('${f.id}', '${f.name}')">
                                <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="var(--primary)" stroke-width="2"><path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z"/></svg>
                                ${f.name}
                            </td>
                            <td>-</td>
                            <td>-</td>
                            <td style="text-align: right; vertical-align: middle; display: flex; justify-content: flex-end; align-items: center; gap: 4px;">
                                <button class="btn btn-ghost" style="padding: 4px 8px; font-size: 0.75rem;" onclick="window.openRenameModal('${f.id}', 'folder', '${f.name}')">Rename</button>
                                <button class="btn btn-ghost" style="padding: 4px 8px; font-size: 0.75rem;" onclick="window.openMoveModal('${f.id}', 'folder')">Move</button>
                                <button class="btn btn-ghost" style="padding: 4px 8px; font-size: 0.75rem; color: var(--danger);" onclick="window.deleteFolder('${f.id}')">Trash</button>
                            </td>
                        </tr>
                    `).join('');

                    html += files.map(file => this.createFileRow(file, 'myfiles')).join('');
                    tbody.innerHTML = html;
                }
            } catch (error) {
                console.error('[FileManagerModule] Failed to load My Files:', error);
                tbody.innerHTML = '<tr><td colspan="4" class="empty-state" style="color: var(--danger)">Failed to retrieve files from vault.</td></tr>';
                gridView.innerHTML = '<div class="empty-state" style="color: var(--danger); grid-column: 1 / -1;">Failed to retrieve files from vault.</div>';
            }
        },

        /**
         * Fetches and renders files that have been shared with the authenticated user by third parties.
         *
         * @async
         * @function loadReceivedFiles
         * @returns {Promise<void>}
         */
        loadReceivedFiles: async function () {
            const tbody = document.getElementById('received-files-tbody');
            if (!tbody) return;
            tbody.innerHTML = '<tr><td colspan="4" class="empty-state">Loading secure transmissions...</td></tr>';

            try {
                const res = await window.apiFetch('/files/received');
                const files = (res && res.data) ? res.data : [];

                const dashSharesStat = document.getElementById('dashboard-total-shares');
                if (dashSharesStat) dashSharesStat.textContent = files.length;

                if (files.length === 0) {
                    const emptyHtml = `
                        <div style="text-align: center; padding: 48px 0;">
                            <img src="../assets/empty_state.png" alt="No Transmissions" style="width: 150px; opacity: 0.8; margin-bottom: 16px;">
                            <div style="color: var(--text-muted);">No secure files have been transmitted to you yet.</div>
                        </div>
                    `;
                    tbody.innerHTML = `<tr><td colspan="4" class="empty-state">${emptyHtml}</td></tr>`;
                    return;
                }

                tbody.innerHTML = files.map(file => this.createFileRow(file, 'received')).join('');
            } catch (error) {
                console.error('[FileManagerModule] Failed to load Received Files:', error);
                tbody.innerHTML = '<tr><td colspan="4" class="empty-state" style="color: var(--danger)">Failed to load received transmissions.</td></tr>';
            }
        },

        /**
         * Fetches and displays soft-deleted files residing in the Trash bin.
         *
         * @async
         * @function loadTrashedFiles
         * @returns {Promise<void>}
         */
        loadTrashedFiles: async function () {
            const tbody = document.getElementById('trashed-files-tbody');
            if (!tbody) return;
            tbody.innerHTML = '<tr><td colspan="4" class="empty-state">Loading recycle bin...</td></tr>';

            try {
                const res = await window.apiFetch('/files/trash');
                const files = (res && res.data) ? res.data : [];

                if (files.length === 0) {
                    const emptyHtml = `
                        <div style="text-align: center; padding: 48px 0;">
                            <img src="../assets/empty_state.png" alt="Empty Trash" style="width: 150px; opacity: 0.8; margin-bottom: 16px;">
                            <div style="color: var(--text-muted);">Your recycle bin is clean.</div>
                        </div>
                    `;
                    tbody.innerHTML = `<tr><td colspan="4" class="empty-state">${emptyHtml}</td></tr>`;
                    return;
                }

                tbody.innerHTML = files.map(file => {
                    const { category, color } = window.UI.getFileCategory(file.mimeType, file.originalName);
                    return `
                        <tr>
                            <td style="font-weight: 500; color: #fff; vertical-align: middle;">${file.originalName}</td>
                            <td style="vertical-align: middle;"><span class="badge ${color}">${category}</span></td>
                            <td style="color: var(--text-muted); vertical-align: middle;">${window.UI.formatDate(file.createdAt)}</td>
                            <td style="text-align: right; vertical-align: middle;">
                                <button class="btn btn-primary" style="padding: 4px 8px; font-size: 0.75rem;" onclick="window.restoreFile('${file.id}')">Restore</button>
                                <button class="btn btn-secondary" style="color: var(--danger); border-color: var(--danger); padding: 4px 8px; font-size: 0.75rem; margin-left: 8px;" onclick="window.deletePermanently('${file.id}')">Delete Permanently</button>
                            </td>
                        </tr>
                    `;
                }).join('');
            } catch (error) {
                console.error('[FileManagerModule] Failed to load Trashed Files:', error);
                tbody.innerHTML = '<tr><td colspan="4" class="empty-state" style="color: var(--danger)">Failed to load recycle bin.</td></tr>';
            }
        },

        /**
         * Fetches and renders files that have been marked as favorites/starred by the user.
         *
         * @async
         * @function loadFavorites
         * @returns {Promise<void>}
         */
        loadFavorites: async function () {
            const tbody = document.getElementById('favorites-tbody');
            if (!tbody) return;
            tbody.innerHTML = '<tr><td colspan="4" class="empty-state">Loading starred files...</td></tr>';

            try {
                const res = await window.apiFetch('/files/favorites');
                const favFiles = (res && res.data) ? res.data : [];

                const dashFavStat = document.getElementById('dashboard-total-favorites');
                if (dashFavStat) dashFavStat.textContent = favFiles.length;

                if (favFiles.length === 0) {
                    const emptyHtml = `
                        <div style="text-align: center; padding: 48px 0;">
                            <img src="../assets/empty_state.png" alt="No Favorites" style="width: 150px; opacity: 0.8; margin-bottom: 16px;">
                            <div style="color: var(--text-muted);">You have no starred files in your vault.</div>
                        </div>
                    `;
                    tbody.innerHTML = `<tr><td colspan="4" class="empty-state">${emptyHtml}</td></tr>`;
                } else {
                    tbody.innerHTML = favFiles.map(file => this.createFileRow(file, 'myfiles')).join('');
                }
            } catch (error) {
                console.error('[FileManagerModule] Failed to load Favorites:', error);
                tbody.innerHTML = '<tr><td colspan="4" class="empty-state" style="color: var(--danger)">Failed to load starred files.</td></tr>';
            }
        },

        /**
         * Fetches and displays the most recently accessed or uploaded files.
         *
         * @async
         * @function loadRecentFiles
         * @returns {Promise<void>}
         */
        loadRecentFiles: async function () {
            const tbody = document.getElementById('recent-tbody');
            if (!tbody) return;
            tbody.innerHTML = '<tr><td colspan="4" class="empty-state">Loading recent activity...</td></tr>';

            try {
                const res = await window.apiFetch('/files/recent');
                const files = (res && res.data) ? res.data : [];

                if (files.length === 0) {
                    const emptyHtml = `
                        <div style="text-align: center; padding: 48px 0;">
                            <img src="../assets/empty_state.png" alt="No Recent Activity" style="width: 150px; opacity: 0.8; margin-bottom: 16px;">
                            <div style="color: var(--text-muted);">No recent file operations recorded.</div>
                        </div>
                    `;
                    tbody.innerHTML = `<tr><td colspan="4" class="empty-state">${emptyHtml}</td></tr>`;
                } else {
                    tbody.innerHTML = files.map(file => this.createFileRow(file, 'myfiles')).join('');
                }
            } catch (error) {
                console.error('[FileManagerModule] Failed to load Recent Files:', error);
                tbody.innerHTML = '<tr><td colspan="4" class="empty-state" style="color: var(--danger)">Failed to load recent activity.</td></tr>';
            }
        },

        /**
         * Constructs the HTML markup for a tabular file list row.
         *
         * @function createFileRow
         * @param {Object} file - The file metadata object returned from the API.
         * @param {string} type - The view context ('myfiles' or 'received').
         * @returns {string} HTML row string (`<tr>...</tr>`).
         */
        createFileRow: function (file, type) {
            const { category, color } = window.UI.getFileCategory(file.mimeType, file.originalName);
            const starColor = file.favorite ? '#fbbf24' : 'var(--text-muted)';
            const starFill = file.favorite ? '#fbbf24' : 'none';

            let actionHtml = '';
            if (type === 'myfiles') {
                actionHtml = `
                    <button class="btn btn-ghost" style="padding: 4px; font-size: 0.75rem;" onclick="window.toggleFavorite('${file.id}')" title="Favorite">
                        <svg width="18" height="18" viewBox="0 0 24 24" fill="${starFill}" stroke="${starColor}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>
                    </button>
                    <button class="btn btn-ghost" style="padding: 4px; font-size: 0.75rem;" onclick="window.previewFile('${file.id}', '${file.originalName}', '${file.mimeType}')" title="Preview">
                        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M2 12s3-7 10-7 10 7 10 7-3 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>
                    </button>
                    <button class="btn btn-accent" style="padding: 4px 8px; font-size: 0.75rem; margin-left: 4px;" onclick="window.downloadFile('${file.id}', '${file.originalName}')" title="Download">Download</button>
                    <button class="btn btn-ghost" style="padding: 4px 8px; font-size: 0.75rem; margin-left: 4px;" onclick="window.openRenameModal('${file.id}', 'file', '${file.originalName}')">Rename</button>
                    <button class="btn btn-ghost" style="padding: 4px 8px; font-size: 0.75rem; margin-left: 4px;" onclick="window.openMoveModal('${file.id}', 'file')">Move</button>
                    <button class="btn btn-primary" style="padding: 4px 8px; font-size: 0.75rem; margin-left: 4px;" onclick="window.uploadNewVersion('${file.id}')">Update</button>
                    <button class="btn btn-secondary" style="padding: 4px 8px; font-size: 0.75rem; margin-left: 4px;" onclick="window.viewHistory('${file.id}')">History</button>
                    <button class="btn btn-accent" style="padding: 4px 8px; font-size: 0.75rem; margin-left: 4px;" onclick="window.openShareModal('${file.id}')">Share</button>
                    <button class="btn btn-ghost" style="color: var(--danger); padding: 4px 8px; font-size: 0.75rem; margin-left: 4px;" onclick="window.trashFile('${file.id}', this)">Trash</button>
                `;
            } else {
                if (file.shareStatus === 'PENDING') {
                    if (file.burnAfterReading || file.expiresAt) {
                        actionHtml = `
                            <button class="btn btn-primary" style="padding: 6px 12px; font-size: 0.75rem; margin-left: 4px; background: var(--accent);" onclick="window.securePreviewShare('${file.shareId}', '${file.originalName}', '${file.mimeType}')">Secure Preview</button>
                            <button class="btn btn-secondary" style="padding: 6px 12px; font-size: 0.75rem; margin-left: 4px; color: var(--danger); border-color: var(--danger);" onclick="window.rejectShare('${file.shareId}')">Reject</button>
                        `;
                    } else {
                        actionHtml = `
                            <button class="btn btn-primary" style="padding: 6px 12px; font-size: 0.75rem; margin-left: 4px; background: var(--success);" onclick="window.saveShareToVault('${file.shareId}')">Save to Vault</button>
                            <button class="btn btn-secondary" style="padding: 6px 12px; font-size: 0.75rem; margin-left: 4px; color: var(--danger); border-color: var(--danger);" onclick="window.rejectShare('${file.shareId}')">Reject</button>
                        `;
                    }
                }
            }

            return `
                <tr>
                    <td style="font-weight: 500; color: #fff; vertical-align: middle;">
                        ${file.originalName}
                        <span class="badge badge-purple" style="margin-left: 8px;">v${file.version || 1}</span>
                    </td>
                    <td style="vertical-align: middle;"><span class="badge ${color}">${category}</span> <span style="font-family: monospace; color: var(--text-muted); margin-left: 8px;">${window.UI.formatBytes(file.totalSize)}</span></td>
                    <td style="color: var(--text-muted); vertical-align: middle;">${window.UI.formatDate(file.createdAt)}</td>
                    <td style="text-align: right; vertical-align: middle; display: flex; justify-content: flex-end; align-items: center; gap: 4px;">
                        ${actionHtml}
                    </td>
                </tr>
            `;
        },

        /**
         * Constructs the HTML markup for a grid view card representation of a file.
         *
         * @function createFileCard
         * @param {Object} file - The file metadata object returned from the API.
         * @param {string} [type='myfiles'] - The view context ('myfiles' or 'received').
         * @returns {string} HTML card container string (`<div class="file-card">...</div>`).
         */
        createFileCard: function (file, type = 'myfiles') {
            const { category, color } = window.UI.getFileCategory(file.mimeType, file.originalName);
            const starColor = file.favorite ? '#fbbf24' : 'var(--text-muted)';
            const starFill = file.favorite ? '#fbbf24' : 'none';

            let actionHtml = '';
            if (type === 'myfiles') {
                actionHtml = `
                    <button class="btn btn-ghost" style="padding: 4px; font-size: 0.75rem;" onclick="window.toggleFavorite('${file.id}')" title="Favorite">
                        <svg width="16" height="16" viewBox="0 0 24 24" fill="${starFill}" stroke="${starColor}" stroke-width="2"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>
                    </button>
                    <button class="btn btn-ghost" style="padding: 4px; font-size: 0.75rem;" onclick="window.previewFile('${file.id}', '${file.originalName}', '${file.mimeType}')">Preview</button>
                    <button class="btn btn-accent" style="padding: 4px 8px; font-size: 0.75rem;" onclick="window.downloadFile('${file.id}', '${file.originalName}')">Download</button>
                    <button class="btn btn-ghost" style="padding: 4px 8px; font-size: 0.75rem;" onclick="window.openShareModal('${file.id}')">Share</button>
                `;
            }

            return `
                <div class="file-card">
                    <div class="file-card-icon">
                        <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="var(--accent)" stroke-width="1.5"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/></svg>
                    </div>
                    <div class="file-card-name" title="${file.originalName}">${file.originalName}</div>
                    <div class="file-card-meta">
                        <span class="badge ${color}" style="font-size: 0.7rem;">${category}</span> • ${window.UI.formatBytes(file.totalSize)}
                    </div>
                    <div class="file-card-actions" onclick="event.stopPropagation()">
                        ${actionHtml}
                    </div>
                </div>
            `;
        }
    };

    // Expose module and key builder methods globally
    global.FileManagerModule = FileManagerModule;
    global.loadMyFiles = FileManagerModule.loadMyFiles.bind(FileManagerModule);
    global.loadReceivedFiles = FileManagerModule.loadReceivedFiles.bind(FileManagerModule);
    global.loadTrashedFiles = FileManagerModule.loadTrashedFiles.bind(FileManagerModule);
    global.loadFavorites = FileManagerModule.loadFavorites.bind(FileManagerModule);
    global.loadRecentFiles = FileManagerModule.loadRecentFiles.bind(FileManagerModule);

})(window);
