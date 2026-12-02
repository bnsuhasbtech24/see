/**
 * @file app.js
 * @module ApplicationCoordinator
 * @description Enterprise Main Coordinator for the Secure File Storage Web Application.
 * Bootstraps the frontend subsystem upon DOM content loading, validates session authentication,
 * enforces strict security lifecycle policies (BFCache prevention, session purge on exit),
 * initializes feature modules, and coordinates initial data rendering.
 *
 * @author SecureStorage Engineering
 * @version 2.0.0 (Enterprise Refactor)
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * @namespace ApplicationCoordinator
     */
    const ApplicationCoordinator = {
        /**
         * Bootstraps the application coordinator upon DOM readiness.
         *
         * @async
         * @function init
         * @returns {Promise<void>}
         */
        init: async function () {
            this.enforceSecurityPolicies();
            if (!this.verifyAuthentication()) return;

            this.setupUserInterface();
            this.initializeModules();
            await this.loadInitialDashboardState();
        },

        /**
         * Enforces strict session security policies, including clearing storage on tab close
         * and reloading page on back/forward cache navigation.
         *
         * @function enforceSecurityPolicies
         * @returns {void}
         */
        enforceSecurityPolicies: function () {
            // Strict session management: clear session tokens when browser tab is refreshed or closed
            global.addEventListener('beforeunload', () => {
                localStorage.clear();
            });

            // Handle Back/Forward Cache (BFCache) to prevent accessing authenticated pages via browser history
            global.addEventListener('pageshow', (event) => {
                if (event.persisted) {
                    global.location.reload();
                }
            });
        },

        /**
         * Validates the presence of an active authentication token.
         * Redirects unauthenticated users to the login screen.
         *
         * @function verifyAuthentication
         * @returns {boolean} True if authenticated, false if redirected.
         */
        verifyAuthentication: function () {
            const token = localStorage.getItem('access_token');
            if (!token) {
                global.location.replace('login.html');
                return false;
            }
            return true;
        },

        /**
         * Sets up common user interface elements such as header greetings and logout action.
         *
         * @function setupUserInterface
         * @returns {void}
         */
        setupUserInterface: function () {
            const username = localStorage.getItem('username') || 'Authenticated User';
            const greetingEl = document.getElementById('user-greeting');
            if (greetingEl) {
                greetingEl.textContent = username;
            }

            // Bridge legacy updateStorageUI call to enterprise StorageService
            global.updateStorageUI = () => {
                if (global.StorageService) {
                    global.StorageService.updateQuotaUI();
                }
            };

            const logoutBtn = document.getElementById('logout-btn');
            if (logoutBtn) {
                logoutBtn.addEventListener('click', () => {
                    if (global.ApiService) {
                        global.ApiService.clearAuth();
                    } else {
                        localStorage.clear();
                    }
                    global.location.replace('login.html');
                });
            }
        },

        /**
         * Initializes all loaded frontend feature modules.
         *
         * @function initializeModules
         * @returns {void}
         */
        initializeModules: function () {
            console.info('[ApplicationCoordinator] Initializing enterprise feature modules...');

            if (global.NavigationModule && typeof global.NavigationModule.init === 'function') {
                global.NavigationModule.init();
            }
            if (global.FileManagerModule && typeof global.FileManagerModule.init === 'function') {
                global.FileManagerModule.init();
            }
            if (global.FileActionsModule && typeof global.FileActionsModule.init === 'function') {
                global.FileActionsModule.init();
            }
            if (global.SharingModule && typeof global.SharingModule.init === 'function') {
                global.SharingModule.init();
            }
            if (global.UploadModule && typeof global.UploadModule.init === 'function') {
                global.UploadModule.init();
            }
            if (global.SecurityModule && typeof global.SecurityModule.init === 'function') {
                global.SecurityModule.init();
            }

            console.info('[ApplicationCoordinator] Module initialization complete.');
        },

        /**
         * Fetches and renders initial dashboard metrics and quota telemetry.
         *
         * @async
         * @function loadInitialDashboardState
         * @returns {Promise<void>}
         */
        loadInitialDashboardState: async function () {
            // Update storage quota gauge
            if (global.StorageService) {
                await global.StorageService.updateQuotaUI();
            }

            // Load primary dashboard statistics
            if (global.DashboardModule && typeof global.DashboardModule.loadStats === 'function') {
                await global.DashboardModule.loadStats();
            }
        }
    };

    // Expose coordinator globally and attach DOM load trigger
    global.ApplicationCoordinator = ApplicationCoordinator;

    document.addEventListener('DOMContentLoaded', () => {
        ApplicationCoordinator.init();
    });

})(window);
