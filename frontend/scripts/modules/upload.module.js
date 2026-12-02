/**
 * @file upload.module.js
 * @module UploadModule
 * @description Enterprise cryptographic file upload and ingestion controller.
 * Manages drag-and-drop file staging, recipient contact loading, zero-knowledge encryption simulation
 * via interactive visualizers, and multipart form submission to the vault repository.
 * Supports both new file uploads and version-controlled file updates.
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * Currently staged File object awaiting cryptographic upload.
     * @type {File|null}
     */
    let selectedFile = null;

    /**
     * @namespace UploadModule
     */
    const UploadModule = {
        /**
         * Initializes drag-and-drop zone listeners, file selection input, and form submission handlers.
         *
         * @function init
         * @returns {void}
         */
        init: function () {
            this.setupFileSelection();
            this.setupUploadForm();
        },

        /**
         * Configures file input change event and drag-and-drop visual indicators on the staging drop zone.
         *
         * @function setupFileSelection
         * @returns {void}
         */
        setupFileSelection: function () {
            const fileInput = document.getElementById('file-input');
            const dropZone = document.getElementById('drop-zone');

            if (!fileInput || !dropZone) return;

            fileInput.addEventListener('change', (e) => {
                if (e.target.files && e.target.files.length > 0) {
                    this.handleFileSelection(e.target.files[0]);
                }
            });

            dropZone.addEventListener('dragover', (e) => {
                e.preventDefault();
                dropZone.classList.add('dragover');
            });

            dropZone.addEventListener('dragleave', (e) => {
                e.preventDefault();
                dropZone.classList.remove('dragover');
            });

            dropZone.addEventListener('drop', (e) => {
                e.preventDefault();
                dropZone.classList.remove('dragover');
                if (e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files.length > 0) {
                    this.handleFileSelection(e.dataTransfer.files[0]);
                    fileInput.files = e.dataTransfer.files; // Synchronize DOM input
                }
            });
        },

        /**
         * Updates DOM staging indicators to reflect the currently selected file.
         *
         * @function handleFileSelection
         * @param {File} file - The browser File object selected by the user.
         * @returns {void}
         */
        handleFileSelection: function (file) {
            selectedFile = file;
            const fileNameDisplay = document.getElementById('file-name-display');
            const filePrompt = document.getElementById('file-prompt');

            if (fileNameDisplay) {
                fileNameDisplay.textContent = `${selectedFile.name} (${window.UI.formatBytes(selectedFile.size)})`;
                fileNameDisplay.style.display = 'block';
            }
            if (filePrompt) {
                filePrompt.style.display = 'none';
            }
        },

        /**
         * Fetches registered enterprise users to populate optional direct share recipient selector during upload.
         *
         * @async
         * @function loadUsers
         * @returns {Promise<void>}
         */
        loadUsers: async function () {
            try {
                const res = await window.apiFetch('/users');
                const users = (res && res.data) ? res.data : [];
                const select = document.getElementById('recipient-select');

                if (!select) return;

                select.innerHTML = '<option value="" disabled selected>Select a secure contact...</option>';
                const currentUsername = localStorage.getItem('username');

                users.forEach(u => {
                    if (u.username !== currentUsername) {
                        const opt = document.createElement('option');
                        opt.value = u.id;
                        opt.textContent = `${u.username} (${u.email})`;
                        select.appendChild(opt);
                    }
                });
            } catch (error) {
                console.error('[UploadModule] Failed to load users for recipient selection:', error);
            }
        },

        /**
         * Attaches submit listener to the upload form, orchestrating encryption simulation and multipart API ingestion.
         *
         * @function setupUploadForm
         * @returns {void}
         */
        setupUploadForm: function () {
            const uploadForm = document.getElementById('upload-form');
            if (!uploadForm) return;

            uploadForm.addEventListener('submit', async (e) => {
                e.preventDefault();

                if (!selectedFile) {
                    window.showAlert('Please select a file to upload.', 'warning');
                    return;
                }

                const uploadBtn = document.getElementById('upload-btn');
                const visualizer = document.getElementById('encrypt-visualizer');
                const progressBar = document.getElementById('encrypt-progress');
                const steps = document.querySelectorAll('#encrypt-steps .step-item');
                const fileNameDisplay = document.getElementById('file-name-display');
                const filePrompt = document.getElementById('file-prompt');

                if (uploadBtn) uploadBtn.disabled = true;
                if (visualizer) visualizer.classList.add('active');

                steps.forEach(s => s.classList.remove('active', 'completed'));
                if (progressBar) {
                    progressBar.style.width = '0%';
                    progressBar.className = 'progress-bar';
                }

                try {
                    // Simulate cryptographic wrapping steps in UI
                    if (window.UI && window.UI.runVisualizerStep) {
                        await window.UI.runVisualizerStep(0, 600, 10, steps, progressBar);
                        await window.UI.runVisualizerStep(1, 1000, 25, steps, progressBar);
                        await window.UI.runVisualizerStep(2, 1200, 45, steps, progressBar);
                        await window.UI.runVisualizerStep(3, 800, 60, steps, progressBar);
                        await window.UI.runVisualizerStep(4, 1200, 80, steps, progressBar);
                        await window.UI.runVisualizerStep(5, 500, 90, steps, progressBar);
                    }

                    const formData = new FormData();
                    formData.append('file', selectedFile);
                    if (global.currentParentFileId) {
                        formData.append('parentFileId', global.currentParentFileId);
                    }
                    if (global.currentFolderId) {
                        formData.append('folderId', global.currentFolderId);
                    }

                    await window.apiFetch('/files/upload', {
                        method: 'POST',
                        body: formData
                    });

                    if (progressBar) {
                        progressBar.style.width = '100%';
                        progressBar.classList.add('success');
                    }
                    if (steps[5]) steps[5].classList.add('completed');

                    window.showAlert('File encrypted and uploaded securely!', 'success');

                    // Reset form and staging state
                    uploadForm.reset();
                    selectedFile = null;
                    if (fileNameDisplay) fileNameDisplay.style.display = 'none';
                    if (filePrompt) filePrompt.style.display = 'block';
                    global.currentParentFileId = null;

                    if (global.StorageService) global.StorageService.updateQuotaUI();

                    setTimeout(() => {
                        if (visualizer) visualizer.classList.remove('active');
                        if (uploadBtn) uploadBtn.disabled = false;
                        if (global.StorageService) global.StorageService.updateQuotaUI();

                        const myFilesTabBtn = document.querySelector('[data-target="tab-my-files"]');
                        if (myFilesTabBtn) myFilesTabBtn.click();
                    }, 2000);
                } catch (error) {
                    if (visualizer) visualizer.classList.remove('active');
                    if (uploadBtn) uploadBtn.disabled = false;
                    window.showAlert(error.message || 'File upload failed.', 'error');
                }
            });
        }
    };

    // Expose module globally
    global.UploadModule = UploadModule;
    global.loadUsers = UploadModule.loadUsers.bind(UploadModule);

})(window);
