/**
 * @file fileActions.module.js
 * @module FileActionsModule
 * @description Enterprise interactive file and folder operations controller.
 * Manages modal dialogs, lifecycle state transitions (rename, move, soft-delete, restore, permanent deletion),
 * cryptographic version history auditing, raw file retrieval, and secure in-app previews.
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * Flag to prevent concurrent execution of destructive folder deletions.
     * @type {boolean}
     */
    let isDeletingFolder = false;

    /**
     * @namespace FileActionsModule
     */
    const FileActionsModule = {
        /**
         * Initializes DOM event listeners for rename, move, and preview modal forms.
         *
         * @function init
         * @returns {void}
         */
        init: function () {
            this.setupRenameModal();
            this.setupMoveModal();
            this.setupPreviewModal();
        },

        /**
         * Attaches submit listener for renaming files and folders.
         *
         * @function setupRenameModal
         * @returns {void}
         */
        setupRenameModal: function () {
            const renameForm = document.getElementById('rename-form');
            if (!renameForm) return;

            renameForm.addEventListener('submit', async (e) => {
                e.preventDefault();
                const id = document.getElementById('rename-item-id').value;
                const type = document.getElementById('rename-item-type').value;
                const newName = document.getElementById('rename-input').value;

                try {
                    if (type === 'file') {
                        await window.apiFetch(`/files/${id}/rename?newName=${encodeURIComponent(newName)}`, { method: 'PUT' });
                    } else {
                        await window.apiFetch(`/folders/${id}/rename?newName=${encodeURIComponent(newName)}`, { method: 'PUT' });
                    }
                    window.showAlert('Renamed successfully.', 'success');
                    window.UI.hideModal('rename-modal');
                    if (global.FileManagerModule) global.FileManagerModule.loadMyFiles();
                } catch (error) {
                    window.showAlert(error.message || 'Failed to rename item.', 'error');
                }
            });
        },

        /**
         * Attaches submit listener for moving files and folders across directories.
         *
         * @function setupMoveModal
         * @returns {void}
         */
        setupMoveModal: function () {
            const moveForm = document.getElementById('move-form');
            if (!moveForm) return;

            moveForm.addEventListener('submit', async (e) => {
                e.preventDefault();
                const id = document.getElementById('move-item-id').value;
                const type = document.getElementById('move-item-type').value;
                const destId = document.getElementById('move-destination-select').value;

                try {
                    if (type === 'file') {
                        await window.apiFetch(`/files/${id}/move${destId ? '?folderId=' + destId : ''}`, { method: 'PUT' });
                    } else {
                        await window.apiFetch(`/folders/${id}/move${destId ? '?parentId=' + destId : ''}`, { method: 'PUT' });
                    }
                    window.showAlert('Moved successfully.', 'success');
                    window.UI.hideModal('move-modal');
                    if (global.FileManagerModule) global.FileManagerModule.loadMyFiles();
                } catch (error) {
                    window.showAlert(error.message || 'Failed to move item.', 'error');
                }
            });
        },

        /**
         * Sets up preview modal close button listener.
         *
         * @function setupPreviewModal
         * @returns {void}
         */
        setupPreviewModal: function () {
            const closeBtn = document.getElementById('close-preview-btn');
            if (closeBtn) {
                closeBtn.addEventListener('click', () => {
                    document.getElementById('preview-modal').style.display = 'none';
                    document.getElementById('preview-content').innerHTML = ''; // Free memory
                });
            }
        },

        /**
         * Opens the rename modal and pre-populates item metadata.
         *
         * @function openRenameModal
         * @param {string} id - UUID of the item.
         * @param {string} type - Item type ('file' or 'folder').
         * @param {string} currentName - Current display name.
         * @returns {void}
         */
        openRenameModal: function (id, type, currentName) {
            document.getElementById('rename-item-id').value = id;
            document.getElementById('rename-item-type').value = type;
            document.getElementById('rename-input').value = currentName;
            window.UI.showModal('rename-modal');
        },

        /**
         * Opens the move modal and populates directory selection options.
         *
         * @async
         * @function openMoveModal
         * @param {string} id - UUID of the item.
         * @param {string} type - Item type ('file' or 'folder').
         * @returns {Promise<void>}
         */
        openMoveModal: async function (id, type) {
            document.getElementById('move-item-id').value = id;
            document.getElementById('move-item-type').value = type;

            try {
                const folders = await window.apiFetch('/folders/all');
                const select = document.getElementById('move-destination-select');
                select.innerHTML = '<option value="">(Root Directory)</option>';

                if (Array.isArray(folders)) {
                    folders.forEach(f => {
                        if (f.id !== id) {
                            select.innerHTML += `<option value="${f.id}">${f.name}</option>`;
                        }
                    });
                }
                window.UI.showModal('move-modal');
            } catch (error) {
                window.showAlert('Failed to retrieve folder directory.', 'error');
            }
        },

        /**
         * Toggles the starred/favorite status of a file.
         *
         * @async
         * @function toggleFavorite
         * @param {string} fileId - UUID of the file.
         * @returns {Promise<void>}
         */
        toggleFavorite: async function (fileId) {
            try {
                await window.apiFetch(`/files/${fileId}/favorite`, { method: 'POST' });
                const activeTabEl = document.querySelector('.nav-item.active');
                if (activeTabEl && global.NavigationModule) {
                    const activeTab = activeTabEl.getAttribute('data-target');
                    global.NavigationModule.loadTabData(activeTab);
                }
            } catch (error) {
                console.error('[FileActionsModule] Error toggling favorite status:', error);
            }
        },

        /**
         * Executes an interactive file download with step-by-step cryptographic visualizer feedback.
         *
         * @async
         * @function downloadFile
         * @param {string} id - UUID of the file.
         * @param {string} fileName - Original file name for browser download trigger.
         * @returns {Promise<void>}
         */
        downloadFile: async function (id, fileName) {
            const visualizer = document.getElementById('decrypt-visualizer');
            const progressBar = document.getElementById('decrypt-progress');
            const steps = document.querySelectorAll('#decrypt-steps .step-item');

            document.getElementById('decrypt-filename').textContent = fileName;
            if (visualizer) visualizer.classList.add('active');

            steps.forEach(s => s.classList.remove('active', 'completed'));
            if (progressBar) {
                progressBar.style.width = '0%';
                progressBar.className = 'progress-bar';
            }

            try {
                if (window.UI && window.UI.runVisualizerStep) {
                    await window.UI.runVisualizerStep(0, 600, 25, steps, null);
                    await window.UI.runVisualizerStep(1, 1000, 50, steps, null);
                    await window.UI.runVisualizerStep(2, 800, 75, steps, null);
                    await window.UI.runVisualizerStep(3, 500, 100, steps, null);
                }

                const blob = await window.apiFetch(`/files/${id}/download`, { responseType: 'blob' });

                if (progressBar) {
                    progressBar.style.width = '100%';
                    progressBar.classList.add('success');
                }
                if (steps[4]) steps[4].classList.add('completed');

                const url = window.URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = fileName;
                document.body.appendChild(a);
                a.click();
                document.body.removeChild(a);
                window.URL.revokeObjectURL(url);

                setTimeout(() => {
                    if (visualizer) visualizer.classList.remove('active');
                }, 2000);
            } catch (error) {
                if (visualizer) visualizer.classList.remove('active');
                window.showAlert('Decryption failed. Ensure you possess the valid private key.', 'error');
            }
        },

        /**
         * Renders an in-app preview of decrypted file content inside a modal.
         *
         * @async
         * @function previewFile
         * @param {string|null} id - UUID of the file.
         * @param {string} fileName - Name of the file.
         * @param {string} mimeType - MIME classification.
         * @param {string|null} [customFetchUrl=null] - Custom endpoint URL for restricted/shared previews.
         * @param {boolean} [isRestricted=false] - Whether download actions should be restricted.
         * @returns {Promise<void>}
         */
        previewFile: async function (id, fileName, mimeType, customFetchUrl = null, isRestricted = false) {
            document.getElementById('preview-filename').textContent = `Decrypting: ${fileName}`;
            document.getElementById('preview-content').innerHTML = '<div class="loader"></div>';
            document.getElementById('preview-modal').style.display = 'flex';

            try {
                const urlToFetch = customFetchUrl || `/files/${id}/download`;
                const blob = await window.apiFetch(urlToFetch, {
                    responseType: 'blob',
                    method: customFetchUrl ? 'POST' : 'GET'
                });
                const url = window.URL.createObjectURL(blob);

                document.getElementById('preview-filename').textContent = fileName;
                const container = document.getElementById('preview-content');

                if (mimeType.startsWith('image/')) {
                    container.innerHTML = `<img src="${url}" style="max-width: 100%; max-height: 100%; object-fit: contain; border-radius: 4px;">`;
                } else if (mimeType === 'application/pdf') {
                    container.innerHTML = `<iframe src="${url}" style="width: 100%; height: 100%; border: none; background: #fff; border-radius: 4px;"></iframe>`;
                } else if (mimeType.startsWith('text/') || mimeType === 'application/json') {
                    const text = await blob.text();
                    container.innerHTML = `<pre style="width: 100%; height: 100%; text-align: left; background: #111; color: #fff; padding: 16px; overflow: auto; border-radius: 4px; font-family: monospace;">${text}</pre>`;
                } else if (mimeType.startsWith('video/')) {
                    container.innerHTML = `<video controls autoplay style="max-width: 100%; max-height: 100%; border-radius: 4px;"><source src="${url}" type="${mimeType}"></video>`;
                } else {
                    let downloadBtnHtml = !isRestricted
                        ? `<button class="btn btn-accent" style="margin-top: 16px;" onclick="window.downloadFile('${id}', '${fileName}')">Download Instead</button>`
                        : `<p style="color: var(--danger); margin-top: 16px;">Downloads are disabled for restricted files.</p>`;

                    container.innerHTML = `
                        <div style="text-align: center;">
                            <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="margin-bottom: 16px; color: var(--text-muted);"><path d="M14.5 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7.5L14.5 2z"/><polyline points="14 2 14 8 20 8"/></svg>
                            <p style="color: var(--text-muted);">Preview not available for this file type (${mimeType})</p>
                            ${downloadBtnHtml}
                        </div>
                    `;
                }
            } catch (error) {
                document.getElementById('preview-content').innerHTML = `
                    <div style="color: var(--danger); text-align: center;">
                        <p>Decryption failed or file is corrupted.</p>
                    </div>
                `;
            }
        },

        /**
         * Prompts for access password and previews a restricted shared file.
         *
         * @async
         * @function securePreviewShare
         * @param {string} shareId - Share UUID.
         * @param {string} fileName - Name of the file.
         * @param {string} mimeType - MIME classification.
         * @returns {Promise<void>}
         */
        securePreviewShare: async function (shareId, fileName, mimeType) {
            const pwd = prompt('Enter the access password provided by the sender to preview this file:');
            if (!pwd) return;

            const fetchUrl = `/files/shares/${shareId}/preview?password=${encodeURIComponent(pwd)}`;
            await this.previewFile(null, fileName, mimeType, fetchUrl, true);

            const activeTabEl = document.querySelector('.nav-item.active');
            if (activeTabEl && activeTabEl.getAttribute('data-target') === 'tab-received' && global.FileManagerModule) {
                global.FileManagerModule.loadReceivedFiles();
            }
        },

        /**
         * Soft-deletes a file by sending it to the Recycle Bin.
         *
         * @async
         * @function trashFile
         * @param {string} id - File UUID.
         * @returns {Promise<void>}
         */
        trashFile: async function (id) {
            if (!confirm('Move file to Recycle Bin?')) return;
            try {
                await window.apiFetch(`/files/${id}/trash`, { method: 'POST' });
                window.showAlert('File moved to trash.', 'success');
                if (global.FileManagerModule) global.FileManagerModule.loadMyFiles();
                if (global.StorageService) global.StorageService.updateQuotaUI();
            } catch (error) {
                window.showAlert(error.message || 'Failed to move file to trash.', 'error');
            }
        },

        /**
         * Restores a soft-deleted file from the Recycle Bin back to the active vault.
         *
         * @async
         * @function restoreFile
         * @param {string} id - File UUID.
         * @returns {Promise<void>}
         */
        restoreFile: async function (id) {
            try {
                await window.apiFetch(`/files/${id}/restore`, { method: 'POST' });
                window.showAlert('File restored to active vault.', 'success');
                if (global.FileManagerModule) global.FileManagerModule.loadTrashedFiles();
                if (global.StorageService) global.StorageService.updateQuotaUI();
            } catch (error) {
                window.showAlert(error.message || 'Failed to restore file.', 'error');
            }
        },

        /**
         * Permanently purges a file from disk and database. This operation is irreversible.
         *
         * @async
         * @function permanentlyDeleteFile
         * @param {string} id - File UUID.
         * @returns {Promise<void>}
         */
        permanentlyDeleteFile: async function (id) {
            if (!confirm('Are you sure you want to permanently delete this file? This action cannot be undone.')) return;
            try {
                await window.apiFetch(`/files/${id}`, { method: 'DELETE' });
                window.showAlert('File permanently deleted.', 'success');
                if (global.FileManagerModule) global.FileManagerModule.loadTrashedFiles();
                if (global.StorageService) global.StorageService.updateQuotaUI();
            } catch (error) {
                window.showAlert(error.message || 'Failed to permanently delete file.', 'error');
            }
        },

        /**
         * Deletes a folder and all contained subfolders and files.
         *
         * @async
         * @function deleteFolder
         * @param {string} id - Folder UUID.
         * @returns {Promise<void>}
         */
        deleteFolder: async function (id) {
            if (isDeletingFolder) return;
            if (!confirm('Are you sure you want to delete this folder and all its contents?')) return;
            isDeletingFolder = true;
            try {
                await window.apiFetch(`/folders/${id}`, { method: 'DELETE' });
                window.showAlert('Folder deleted successfully.', 'success');
                if (global.FileManagerModule) global.FileManagerModule.loadMyFiles();
                if (global.StorageService) global.StorageService.updateQuotaUI();
            } catch (error) {
                window.showAlert(error.message || 'Failed to delete folder.', 'error');
            } finally {
                isDeletingFolder = false;
            }
        },

        /**
         * Initiates the workflow to upload a new cryptographic version of an existing file.
         *
         * @function uploadNewVersion
         * @param {string} parentFileId - Parent file UUID.
         * @returns {void}
         */
        uploadNewVersion: function (parentFileId) {
            const uploadTabBtn = document.querySelector('[data-target="tab-upload"]');
            if (uploadTabBtn) uploadTabBtn.click();
            global.currentParentFileId = parentFileId;
            window.showAlert('Select a file to upload as the new version.', 'info');
        },

        /**
         * Displays a modal listing all immutable version audits of a file.
         *
         * @async
         * @function viewHistory
         * @param {string} fileId - UUID of the file.
         * @returns {Promise<void>}
         */
        viewHistory: async function (fileId) {
            try {
                const res = await window.apiFetch(`/files/${fileId}/history`);
                const history = (res && res.data) ? res.data : [];

                let html = `
                    <div style="background: rgba(0,0,0,0.9); position: fixed; inset: 0; z-index: 1000; display: flex; align-items: center; justify-content: center; backdrop-filter: blur(5px);">
                        <div class="glass-panel" style="padding: 32px; width: 100%; max-width: 600px; max-height: 80vh; overflow-y: auto;">
                            <h3 style="margin-bottom: 24px; color: var(--primary);">Cryptographic Version History</h3>
                            <div style="display: flex; flex-direction: column; gap: 16px;">
                `;

                history.forEach(v => {
                    html += `
                        <div style="padding: 16px; border: 1px solid var(--border-color); border-radius: 4px; background: var(--bg-color);">
                            <div style="display: flex; justify-content: space-between; margin-bottom: 8px;">
                                <strong>Version ${v.version}</strong>
                                <span style="color: var(--text-muted); font-size: 0.875rem;">${window.UI.formatDate(v.createdAt)}</span>
                            </div>
                            <div style="font-family: monospace; color: var(--success); font-size: 0.875rem; word-break: break-all;">
                                SHA-256: ${v.sha256Hash}
                            </div>
                            <div style="margin-top: 12px; text-align: right;">
                                <button class="btn btn-accent" style="padding: 4px 12px; font-size: 0.875rem;" onclick="window.downloadRaw('${v.id}')">
                                    Download v${v.version}
                                </button>
                            </div>
                        </div>
                    `;
                });

                html += `
                            </div>
                            <button class="btn btn-secondary" style="width: 100%; margin-top: 24px;" onclick="this.closest('div[style*=\\'position: fixed\\']').remove()">Close</button>
                        </div>
                    </div>
                `;

                document.body.insertAdjacentHTML('beforeend', html);
            } catch (error) {
                window.showAlert('Failed to retrieve version history.', 'error');
            }
        },

        /**
         * Downloads the raw encrypted parts archive (ZIP) for forensic auditing or manual decryption.
         *
         * @function downloadRaw
         * @param {string} fileId - File UUID.
         * @returns {void}
         */
        downloadRaw: function (fileId) {
            window.apiFetch(`/files/${fileId}/download-raw`, { responseType: 'blob' })
                .then(blob => {
                    if (!blob) throw new Error('No data payload received.');
                    const url = window.URL.createObjectURL(blob);
                    const a = document.createElement('a');
                    a.style.display = 'none';
                    a.href = url;
                    a.download = `raw_parts_${fileId}.zip`;
                    document.body.appendChild(a);
                    a.click();
                    window.URL.revokeObjectURL(url);
                    a.remove();
                })
                .catch(error => {
                    window.showAlert('Failed to download raw cryptographic parts.', 'error');
                    console.error('[FileActionsModule] Raw download error:', error);
                });
        },

        /**
         * Saves a pending shared file to the user's permanent vault storage.
         *
         * @async
         * @function saveShareToVault
         * @param {string} shareId - Share UUID.
         * @returns {Promise<void>}
         */
        saveShareToVault: async function (shareId) {
            const pwd = prompt('Enter the access password provided by the sender:');
            if (!pwd) return;
            try {
                await window.apiFetch(`/files/shares/${shareId}/save?password=${encodeURIComponent(pwd)}`, { method: 'POST' });
                window.showAlert('File saved to your vault successfully.', 'success');
                if (global.FileManagerModule) global.FileManagerModule.loadReceivedFiles();
            } catch (error) {
                window.showAlert(error.message || 'Failed to save file to vault.', 'error');
            }
        },

        /**
         * Rejects an incoming file share transmission.
         *
         * @async
         * @function rejectShare
         * @param {string} shareId - Share UUID.
         * @returns {Promise<void>}
         */
        rejectShare: async function (shareId) {
            if (!confirm('Are you sure you want to reject this shared file?')) return;
            try {
                await window.apiFetch(`/files/shares/${shareId}/reject`, { method: 'POST' });
                window.showAlert('Share rejected.', 'success');
                if (global.FileManagerModule) global.FileManagerModule.loadReceivedFiles();
            } catch (error) {
                window.showAlert(error.message || 'Failed to reject share.', 'error');
            }
        }
    };

    // Expose module and methods globally
    global.FileActionsModule = FileActionsModule;
    global.openRenameModal = FileActionsModule.openRenameModal.bind(FileActionsModule);
    global.openMoveModal = FileActionsModule.openMoveModal.bind(FileActionsModule);
    global.toggleFavorite = FileActionsModule.toggleFavorite.bind(FileActionsModule);
    global.downloadFile = FileActionsModule.downloadFile.bind(FileActionsModule);
    global.previewFile = FileActionsModule.previewFile.bind(FileActionsModule);
    global.securePreviewShare = FileActionsModule.securePreviewShare.bind(FileActionsModule);
    global.trashFile = FileActionsModule.trashFile.bind(FileActionsModule);
    global.restoreFile = FileActionsModule.restoreFile.bind(FileActionsModule);
    global.permanentlyDeleteFile = FileActionsModule.permanentlyDeleteFile.bind(FileActionsModule);
    global.deletePermanently = FileActionsModule.permanentlyDeleteFile.bind(FileActionsModule);
    global.deleteFolder = FileActionsModule.deleteFolder.bind(FileActionsModule);
    global.uploadNewVersion = FileActionsModule.uploadNewVersion.bind(FileActionsModule);
    global.viewHistory = FileActionsModule.viewHistory.bind(FileActionsModule);
    global.downloadRaw = FileActionsModule.downloadRaw.bind(FileActionsModule);
    global.saveShareToVault = FileActionsModule.saveShareToVault.bind(FileActionsModule);
    global.rejectShare = FileActionsModule.rejectShare.bind(FileActionsModule);

})(window);
