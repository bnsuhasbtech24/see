/**
 * @file navigation.module.js
 * @module NavigationModule
 * @description Enterprise navigation and view state controller for the Secure File Storage dashboard.
 * Manages tab switching between domain views (Dashboard, My Files, Received, Audit, etc.),
 * toggles between Grid and List display modes, and maintains hierarchical folder breadcrumb state.
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * Global folder navigation state.
     * @type {string|null}
     */
    global.currentFolderId = null;

    /**
     * Breadcrumb history stack representing the current directory traversal path.
     * @type {Array<{id: string|null, name: string}>}
     */
    global.folderBreadcrumbs = [{ id: null, name: 'Home' }];

    /**
     * User preference for file display layout (true for Grid, false for List).
     * @type {boolean}
     */
    global.isGridView = localStorage.getItem('isGridView') === 'true';

    /**
     * @namespace NavigationModule
     */
    const NavigationModule = {
        /**
         * Initializes event listeners for tab navigation, view layout toggling, and folder creation.
         *
         * @function init
         * @returns {void}
         */
        init: function () {
            this.setupTabNavigation();
            this.setupViewToggle();
            this.setupFolderCreation();
            this.renderBreadcrumbs();
        },

        /**
         * Configures sidebar navigation item click listeners and triggers appropriate tab data loaders.
         *
         * @function setupTabNavigation
         * @returns {void}
         */
        setupTabNavigation: function () {
            const navItems = document.querySelectorAll('.nav-item');
            const tabPanes = document.querySelectorAll('.tab-pane');

            navItems.forEach(item => {
                item.addEventListener('click', () => {
                    const targetId = item.getAttribute('data-target');

                    navItems.forEach(nav => nav.classList.remove('active'));
                    item.classList.add('active');

                    tabPanes.forEach(pane => {
                        pane.classList.remove('active');
                        if (pane.id === targetId) {
                            pane.classList.add('active');
                            this.loadTabData(targetId);
                        }
                    });
                });
            });
        },

        /**
         * Dispatches data loading requests based on the activated tab identifier.
         *
         * @async
         * @function loadTabData
         * @param {string} tabId - The DOM ID of the target tab pane (e.g., 'tab-my-files').
         * @returns {Promise<void>}
         */
        loadTabData: async function (tabId) {
            try {
                if (tabId === 'tab-dashboard' && global.DashboardModule) {
                    await global.DashboardModule.loadStats();
                } else if (tabId === 'tab-my-files' && global.FileManagerModule) {
                    await global.FileManagerModule.loadMyFiles();
                } else if (tabId === 'tab-received' && global.FileManagerModule) {
                    await global.FileManagerModule.loadReceivedFiles();
                } else if (tabId === 'tab-upload' && global.UploadModule) {
                    await global.UploadModule.loadUsers();
                } else if (tabId === 'tab-audit' && global.AuditModule) {
                    await global.AuditModule.loadAuditProof();
                } else if (tabId === 'tab-trash' && global.FileManagerModule) {
                    await global.FileManagerModule.loadTrashedFiles();
                } else if (tabId === 'tab-favorites' && global.FileManagerModule) {
                    await global.FileManagerModule.loadFavorites();
                } else if (tabId === 'tab-recent' && global.FileManagerModule) {
                    await global.FileManagerModule.loadRecentFiles();
                }
            } catch (error) {
                console.error(`[NavigationModule] Error loading data for tab '${tabId}':`, error);
            }
        },

        /**
         * Sets up the Grid vs. List view layout toggle button and synchronizes UI icon visibility.
         *
         * @function setupViewToggle
         * @returns {void}
         */
        setupViewToggle: function () {
            const viewToggleBtn = document.getElementById('view-toggle-btn');
            if (!viewToggleBtn) return;

            const updateUI = () => {
                const viewIconGrid = document.getElementById('view-icon-grid');
                const viewIconList = document.getElementById('view-icon-list');
                const listView = document.getElementById('my-files-list-view');
                const gridView = document.getElementById('my-files-grid-view');

                if (global.isGridView) {
                    if (viewIconGrid) viewIconGrid.style.display = 'none';
                    if (viewIconList) viewIconList.style.display = 'block';
                    if (listView) listView.style.display = 'none';
                    if (gridView) gridView.style.display = 'grid';
                } else {
                    if (viewIconGrid) viewIconGrid.style.display = 'block';
                    if (viewIconList) viewIconList.style.display = 'none';
                    if (listView) listView.style.display = 'block';
                    if (gridView) gridView.style.display = 'none';
                }
            };

            viewToggleBtn.addEventListener('click', () => {
                global.isGridView = !global.isGridView;
                localStorage.setItem('isGridView', global.isGridView);
                updateUI();
                if (global.FileManagerModule) {
                    global.FileManagerModule.loadMyFiles();
                }
            });

            updateUI();
        },

        /**
         * Attaches event handlers for creating new subfolders within the active directory hierarchy.
         *
         * @function setupFolderCreation
         * @returns {void}
         */
        setupFolderCreation: function () {
            const createFolderBtn = document.getElementById('create-folder-btn');
            if (!createFolderBtn) return;

            createFolderBtn.addEventListener('click', async () => {
                const name = prompt('Enter new folder name:');
                if (!name || !name.trim()) return;

                try {
                    await window.apiFetch('/folders', {
                        method: 'POST',
                        body: JSON.stringify({
                            name: name.trim(),
                            parentId: global.currentFolderId
                        })
                    });
                    window.showAlert('Folder created successfully.', 'success');
                    if (global.FileManagerModule) {
                        global.FileManagerModule.loadMyFiles();
                    }
                } catch (error) {
                    window.showAlert(error.message || 'Failed to create folder.', 'error');
                }
            });
        },

        /**
         * Renders the interactive directory path breadcrumbs in the UI header.
         *
         * @function renderBreadcrumbs
         * @returns {void}
         */
        renderBreadcrumbs: function () {
            const bcContainer = document.getElementById('breadcrumbs');
            if (!bcContainer) return;

            bcContainer.innerHTML = global.folderBreadcrumbs.map((b, index) => {
                if (index === global.folderBreadcrumbs.length - 1) {
                    return `<span style="color: #fff; font-weight: 500;">${b.name}</span>`;
                }
                return `<a href="#" class="breadcrumb-link" style="color: var(--primary); text-decoration: none;" onclick="window.goBackToFolder('${b.id || ''}', ${index}); return false;">${b.name}</a><span style="color: var(--text-muted); margin: 0 4px;">/</span>`;
            }).join('');
        },

        /**
         * Navigates backwards to an ancestor directory in the breadcrumb stack.
         *
         * @function goBackToFolder
         * @param {string} id - The target folder ID or empty string for root Home.
         * @param {number} index - The stack index to slice the breadcrumb trail.
         * @returns {void}
         */
        goBackToFolder: function (id, index) {
            global.currentFolderId = id === '' ? null : id;
            global.folderBreadcrumbs = global.folderBreadcrumbs.slice(0, index + 1);
            this.renderBreadcrumbs();
            if (global.FileManagerModule) {
                global.FileManagerModule.loadMyFiles();
            }
        },

        /**
         * Navigates into a child subdirectory and updates the breadcrumb history stack.
         *
         * @function openFolder
         * @param {string} id - The UUID of the directory being opened.
         * @param {string} name - The display name of the directory.
         * @returns {void}
         */
        openFolder: function (id, name) {
            global.currentFolderId = id;
            global.folderBreadcrumbs.push({ id, name });
            this.renderBreadcrumbs();
            if (global.FileManagerModule) {
                global.FileManagerModule.loadMyFiles();
            }
        }
    };

    // Expose functions globally for inline HTML click handlers and cross-module access
    global.NavigationModule = NavigationModule;
    global.goBackToFolder = NavigationModule.goBackToFolder.bind(NavigationModule);
    global.openFolder = NavigationModule.openFolder.bind(NavigationModule);
    global.renderBreadcrumbs = NavigationModule.renderBreadcrumbs.bind(NavigationModule);

})(window);
