/**
 * @file audit.module.js
 * @module AuditModule
 * @description Enterprise cryptographic audit and compliance proof verification controller.
 * Retrieves and formats verifiable cryptographic proofs (raw physical ciphertext snippets,
 * RSA-wrapped AES encryption keys, and recipient public keys) to demonstrate zero-knowledge
 * storage security compliance to internal auditors and external verification tools.
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * @namespace AuditModule
     */
    const AuditModule = {
        /**
         * Fetches cryptographic encryption evidence from the backend audit verification endpoint
         * and renders structured proof cards for each stored artifact.
         *
         * @async
         * @function loadAuditProof
         * @returns {Promise<void>}
         */
        loadAuditProof: async function () {
            const container = document.getElementById('audit-container');
            if (!container) return;

            container.innerHTML = '<div class="empty-state">Retrieving cryptographic evidence from vault storage...</div>';

            try {
                const res = await window.apiFetch('/audit/prove-encryption');
                const proofs = (res && res.data) ? res.data : [];

                if (!Array.isArray(proofs) || proofs.length === 0) {
                    container.innerHTML = '<div class="empty-state">No encrypted files currently exist in the system to audit.</div>';
                    return;
                }

                container.innerHTML = proofs.map(proof => `
                    <div class="glass-panel" style="padding: 24px; border: 1px solid var(--border-color); margin-bottom: 24px; border-radius: 8px;">
                        <h3 class="font-mono" style="color: var(--text-main); margin-bottom: 16px; border-bottom: 1px solid var(--border-color); padding-bottom: 8px; display: flex; align-items: center; gap: 8px;">
                            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="var(--primary)" stroke-width="2"><path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/></svg>
                            File: ${proof.originalName || 'Unnamed Artifact'}
                        </h3>

                        <div style="margin-bottom: 24px;">
                            <h4 style="color: var(--primary); font-size: 0.875rem; margin-bottom: 8px; text-transform: uppercase; letter-spacing: 1px;">1. Raw Physical Storage (Ciphertext Snippet)</h4>
                            <p style="color: var(--text-muted); font-size: 0.875rem; margin-bottom: 8px;">This is the actual binary data chunk stored on disk. It is encrypted with AES-256-GCM and appears as high-entropy random ciphertext.</p>
                            <pre style="background: #000000; padding: 16px; border-radius: 4px; color: var(--primary); font-family: var(--font-mono); white-space: pre-wrap; word-break: break-all; font-size: 0.8rem; border: 1px solid var(--border-color);">${proof.physicalCiphertextSnippetBase64 || 'Physical ciphertext chunk unavailable on disk'}</pre>
                        </div>

                        <div style="margin-bottom: 24px;">
                            <h4 style="color: var(--accent); font-size: 0.875rem; margin-bottom: 8px; text-transform: uppercase; letter-spacing: 1px;">2. RSA Wrapped AES Key</h4>
                            <p style="color: var(--text-muted); font-size: 0.875rem; margin-bottom: 8px;">This is the symmetric AES-256 session key used to encrypt the payload above, wrapped (encrypted) using the recipient's RSA-2048 Public Key.</p>
                            <pre style="background: #000000; padding: 16px; border-radius: 4px; color: var(--primary); font-family: var(--font-mono); white-space: pre-wrap; word-break: break-all; font-size: 0.8rem; border: 1px solid var(--border-color);">${proof.rsaWrappedAesKey || 'Encrypted session key not found'}</pre>
                        </div>

                        <div>
                            <h4 style="color: var(--success); font-size: 0.875rem; margin-bottom: 8px; text-transform: uppercase; letter-spacing: 1px;">3. Recipient's Public Key</h4>
                            <p style="color: var(--text-muted); font-size: 0.875rem; margin-bottom: 8px;">This asymmetric public key wrapped the session key. Only the recipient possessing the corresponding RSA Private Key can unwrap and decrypt the file.</p>
                            <pre style="background: #000000; padding: 16px; border-radius: 4px; color: var(--primary); font-family: var(--font-mono); white-space: pre-wrap; word-break: break-all; font-size: 0.8rem; border: 1px solid var(--border-color); max-height: 150px; overflow-y: auto;">${proof.receiverPublicKey || 'Recipient public key not found'}</pre>
                        </div>
                    </div>
                `).join('');
            } catch (error) {
                console.error('[AuditModule] Error loading cryptographic proof:', error);
                container.innerHTML = '<div class="empty-state" style="color: var(--danger)">Failed to retrieve cryptographic evidence from audit subsystem. Ensure you are authenticated.</div>';
            }
        }
    };

    // Expose module globally
    global.AuditModule = AuditModule;
    global.loadAuditProof = AuditModule.loadAuditProof.bind(AuditModule);

})(window);
