/**
 * @file api.service.js
 * @module ApiService
 * @description Enterprise-grade centralized HTTP client service for the Secure File Storage application.
 * Manages JWT bearer token injection, automated silent token refresh upon expiration (HTTP 401),
 * request/response interception, error boundary logging, and global UI alert dispatching.
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * Base URI for the backend REST API endpoints.
     * @constant {string}
     */
    const BASE_URL = `http://${window.location.hostname}:8080/api/v1`;

    /**
     * @namespace ApiService
     */
    const ApiService = {
        /**
         * Executes an asynchronous HTTP fetch request against the backend API with automatic
         * JWT token authorization and silent refresh capabilities.
         *
         * @async
         * @function fetch
         * @param {string} endpoint - The API route endpoint (e.g., '/files/my-files' or '/auth/login').
         * @param {Object} [options={}] - Standard Fetch API options (method, headers, body, responseType, etc.).
         * @returns {Promise<Object|Blob|null>} The parsed JSON data object, raw Blob for file downloads, or null if unauthorized/redirected.
         * @throws {Error} Throws an error if the HTTP response status is not OK and cannot be recovered via token refresh.
         *
         * @example
         * // Fetch current user profile
         * const userProfile = await ApiService.fetch('/users/me', { method: 'GET' });
         */
        fetch: async function (endpoint, options = {}) {
            let token = localStorage.getItem('access_token');
            const headers = {
                'Content-Type': 'application/json',
                ...options.headers
            };

            if (token) {
                headers['Authorization'] = `Bearer ${token}`;
            }

            // Remove Content-Type header when transmitting FormData to allow browser to generate boundary
            if (options.body instanceof FormData) {
                delete headers['Content-Type'];
            }

            try {
                let response = await fetch(`${BASE_URL}${endpoint}`, {
                    ...options,
                    headers
                });

                // Handle JWT token expiration via silent refresh mechanism
                if (response.status === 401 && token) {
                    const refreshToken = localStorage.getItem('refresh_token');
                    if (refreshToken) {
                        const refreshRes = await fetch(`${BASE_URL}/auth/refresh`, {
                            method: 'POST',
                            headers: { 'Content-Type': 'application/json' },
                            body: JSON.stringify({ refreshToken })
                        });

                        if (refreshRes.ok) {
                            const data = await refreshRes.json();
                            localStorage.setItem('access_token', data.data.accessToken);
                            localStorage.setItem('refresh_token', data.data.refreshToken);

                            // Retry original request with newly issued access token
                            headers['Authorization'] = `Bearer ${data.data.accessToken}`;
                            response = await fetch(`${BASE_URL}${endpoint}`, {
                                ...options,
                                headers
                            });
                        } else {
                            // Token refresh failed; clear authentication credentials and redirect to login
                            localStorage.clear();
                            window.location.href = 'login.html';
                            return null;
                        }
                    } else {
                        localStorage.clear();
                        window.location.href = 'login.html';
                        return null;
                    }
                }

                // Return raw Blob for file download endpoints
                if (options.responseType === 'blob' && response.ok) {
                    return await response.blob();
                }

                const data = await response.json();

                if (!response.ok) {
                    throw new Error(data.message || data.detail || 'An unexpected server error occurred.');
                }

                return data;
            } catch (error) {
                console.error(`[ApiService] HTTP Request Failed for ${endpoint}:`, error);
                throw error;
            }
        },

        /**
         * Dispatches a temporary UI alert message to the user interface.
         *
         * @function showAlert
         * @param {string} message - The notification text to display to the user.
         * @param {string} [type='error'] - The alert severity level ('success', 'error', 'warning', 'info').
         * @param {string} [containerId='alert-container'] - The DOM element ID where the alert should be rendered.
         * @returns {void}
         */
        showAlert: function (message, type = 'error', containerId = 'alert-container') {
            const container = document.getElementById(containerId);
            if (!container) {
                console.warn(`[ApiService] Alert container '#${containerId}' not found in DOM.`);
                return;
            }

            container.innerHTML = `<div class="alert ${type}" style="padding: 12px 16px; border-radius: 8px; margin-bottom: 12px; font-weight: 500; animation: fadeIn 0.3s ease;">${message}</div>`;
            setTimeout(() => {
                if (container.innerHTML.includes(message)) {
                    container.innerHTML = '';
                }
            }, 5000);
        }
    };

    // Expose service globally and maintain backwards compatibility with existing standalone pages
    global.ApiService = ApiService;
    global.apiFetch = ApiService.fetch;
    global.showAlert = ApiService.showAlert;

})(window);
