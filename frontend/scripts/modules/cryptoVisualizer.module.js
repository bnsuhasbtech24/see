/**
 * @file cryptoVisualizer.module.js
 * @module CryptoVisualizerModule
 * @description Enterprise zero-knowledge cryptographic simulation and animation controller.
 * Orchestrates step-by-step UI visualizer transitions for client-side AES-256-GCM encryption,
 * chunking, RSA key wrapping, and decryption workflows during file ingestion and retrieval.
 * Provides real-time progress bar synchronization and visual feedback.
 *
 * @author SecureStorage Engineering
 * @version 1.0.0
 * @copyright 2026 SecureStorage Inc. All rights reserved.
 */

(function (global) {
    'use strict';

    /**
     * @namespace CryptoVisualizerModule
     */
    const CryptoVisualizerModule = {
        /**
         * Executes a single cryptographic simulation step with automated delay and progress bar animation.
         *
         * @async
         * @function runStep
         * @param {number} index - Zero-indexed step number in the DOM step sequence.
         * @param {number} duration - Delay in milliseconds to simulate cryptographic computation.
         * @param {number} progress - Progress percentage (0 to 100) to set on the progress bar.
         * @param {NodeList|Array<HTMLElement>} steps - Collection of DOM elements representing workflow steps.
         * @param {HTMLElement|null} [progressBar=null] - The progress bar DOM element to animate.
         * @returns {Promise<void>} Resolves when the simulation step duration expires.
         */
        runStep: function (index, duration, progress, steps, progressBar) {
            return new Promise(resolve => {
                if (index > 0 && steps && steps[index - 1]) {
                    steps[index - 1].classList.remove('active');
                    steps[index - 1].classList.add('completed');
                }
                if (steps && steps[index]) {
                    steps[index].classList.add('active');
                }

                if (progressBar) {
                    progressBar.style.width = `${progress}%`;
                }
                setTimeout(resolve, duration);
            });
        },

        /**
         * Resets the visualizer modal to its initial unactivated state.
         *
         * @function resetVisualizer
         * @param {string} visualizerId - DOM ID of the visualizer container (e.g., 'encrypt-visualizer').
         * @param {string} progressId - DOM ID of the progress bar element.
         * @param {string} stepsSelector - CSS selector for the step items.
         * @returns {void}
         */
        resetVisualizer: function (visualizerId, progressId, stepsSelector) {
            const visualizer = document.getElementById(visualizerId);
            const progressBar = document.getElementById(progressId);
            const steps = document.querySelectorAll(stepsSelector);

            if (visualizer) visualizer.classList.remove('active');
            if (progressBar) {
                progressBar.style.width = '0%';
                progressBar.className = 'progress-bar';
            }
            if (steps) {
                steps.forEach(s => {
                    s.classList.remove('active', 'completed');
                });
            }
        }
    };

    // Expose module globally and bridge with window.UI for seamless compatibility
    global.CryptoVisualizerModule = CryptoVisualizerModule;

    if (global.UI) {
        global.UI.runVisualizerStep = CryptoVisualizerModule.runStep.bind(CryptoVisualizerModule);
    } else {
        global.UI = {
            runVisualizerStep: CryptoVisualizerModule.runStep.bind(CryptoVisualizerModule)
        };
    }

})(window);
