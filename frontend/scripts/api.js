// api.js - Centralized API client

const BASE_URL = `http://${window.location.hostname}:8080/api/v1`;

async function apiFetch(endpoint, options = {}) {
    let token = localStorage.getItem('access_token');
    const headers = {
        'Content-Type': 'application/json',
        ...options.headers
    };

    if (token) {
        headers['Authorization'] = `Bearer ${token}`;
    }

    // Remove Content-Type if sending FormData
    if (options.body instanceof FormData) {
        delete headers['Content-Type'];
    }

    try {
        let response = await fetch(`${BASE_URL}${endpoint}`, {
            ...options,
            headers
        });

        // Handle token expiration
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
                    
                    // Retry original request
                    headers['Authorization'] = `Bearer ${data.data.accessToken}`;
                    response = await fetch(`${BASE_URL}${endpoint}`, {
                        ...options,
                        headers
                    });
                } else {
                    // Refresh failed, logout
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

        // Return blob for downloads
        if (options.responseType === 'blob' && response.ok) {
            return await response.blob();
        }

        const data = await response.json();
        
        if (!response.ok) {
            throw new Error(data.message || data.detail || 'An error occurred');
        }

        return data;
    } catch (error) {
        console.error('API Error:', error);
        throw error;
    }
}

function showAlert(message, type = 'error', containerId = 'alert-container') {
    const container = document.getElementById(containerId);
    if (!container) return;
    
    container.innerHTML = `<div class="alert ${type}">${message}</div>`;
    setTimeout(() => {
        container.innerHTML = '';
    }, 5000);
}

// Export functions for browser
window.apiFetch = apiFetch;
window.showAlert = showAlert;
