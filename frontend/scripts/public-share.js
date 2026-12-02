// public-share.js

document.addEventListener('DOMContentLoaded', () => {
    const urlParams = new URLSearchParams(window.location.search);
    const linkId = urlParams.get('linkId');

    if (!linkId) {
        document.querySelector('.container').innerHTML = `
            <h2 style="color: var(--danger); margin-bottom: 16px;">Invalid Link</h2>
            <p style="color: var(--text-muted);">The link you followed is invalid or missing the required identifier.</p>
        `;
        return;
    }

    const form = document.getElementById('download-form');
    
    form.addEventListener('submit', async (e) => {
        e.preventDefault();
        
        const password = document.getElementById('password').value;
        if (!password) return;
        
        const btn = document.getElementById('download-btn');
        btn.disabled = true;
        btn.innerHTML = 'Decrypting...';
        
        try {
            // Using direct fetch instead of apiFetch since we don't have/need auth token
            const formData = new FormData();
            formData.append('password', password);
            
            const API_BASE_URL = window.API_BASE_URL || `http://${window.location.hostname}:8080/api/v1`;
            
            const response = await fetch(`${API_BASE_URL}/files/public/${linkId}/download`, {
                method: 'POST',
                body: formData // sending as form-data
            });
            
            if (!response.ok) {
                let errorMsg = 'Failed to download file';
                try {
                    const errorData = await response.json();
                    errorMsg = errorData.message || errorData.error || errorMsg;
                } catch(e) {
                    if(response.status === 401 || response.status === 403) {
                        errorMsg = 'Incorrect password or link expired.';
                    }
                }
                throw new Error(errorMsg);
            }
            
            // It's a successful blob response
            const blob = await response.blob();
            
            // Get filename from Content-Disposition header
            let fileName = 'downloaded_file';
            const contentDisposition = response.headers.get('Content-Disposition');
            if (contentDisposition && contentDisposition.indexOf('attachment') !== -1) {
                const filenameRegex = /filename[^;=\n]*=((['"]).*?\2|[^;\n]*)/;
                const matches = filenameRegex.exec(contentDisposition);
                if (matches != null && matches[1]) {
                    fileName = matches[1].replace(/['"]/g, '');
                }
            }
            // Determine mimeType
            const mimeType = response.headers.get('Content-Type') || 'application/octet-stream';
            
            // Get URL
            const url = window.URL.createObjectURL(blob);
            
            // Show preview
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
                container.innerHTML = `
                    <div style="text-align: center;">
                        <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" style="margin-bottom: 16px; color: var(--text-muted);"><path d="M14.5 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7.5L14.5 2z"/><polyline points="14 2 14 8 20 8"/></svg>
                        <p style="color: var(--text-muted);">Preview not available for this file type (${mimeType})</p>
                        <p style="color: var(--danger); margin-top: 8px;">Downloads are disabled for public links.</p>
                    </div>
                `;
            }
            
            document.getElementById('preview-modal').style.display = 'flex';
            window.UI.showAlert('File decrypted successfully.', 'success');
            
            
        } catch (err) {
            window.UI.showAlert(err.message, 'error');
        } finally {
            btn.disabled = false;
            btn.innerHTML = `
                <svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" style="margin-right: 8px;"><path d="M2 12s3-7 10-7 10 7 10 7-3 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/></svg>
                Decrypt & View
            `;
            document.getElementById('password').value = '';
        }
    });

    const closeBtn = document.getElementById('close-preview-btn');
    if (closeBtn) {
        closeBtn.addEventListener('click', () => {
            document.getElementById('preview-modal').style.display = 'none';
            document.getElementById('preview-content').innerHTML = '';
        });
    }
});
