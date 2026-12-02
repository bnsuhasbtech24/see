// auth.js - Authentication logic

document.addEventListener('DOMContentLoaded', () => {
    const loginForm = document.getElementById('login-form');
    const registerForm = document.getElementById('register-form');

    // Password visibility toggle
    document.querySelectorAll('.password-toggle').forEach(toggle => {
        toggle.addEventListener('click', function() {
            const targetId = this.getAttribute('data-target');
            const input = document.getElementById(targetId);
            const icon = this.querySelector('svg');
            
            if (input.type === 'password') {
                input.type = 'text';
                // Switch to eye-off icon
                icon.innerHTML = '<path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24"></path><line x1="1" y1="1" x2="23" y2="23"></line>';
            } else {
                input.type = 'password';
                // Switch to eye icon
                icon.innerHTML = '<path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"></path><circle cx="12" cy="12" r="3"></circle>';
            }
        });
    });

    let isMfaStep = false;
    let tempUsername = '';

    if (loginForm) {
        loginForm.addEventListener('submit', async (e) => {
            e.preventDefault();
            
            const usernameInput = document.getElementById('username').value;
            const passwordInput = document.getElementById('password').value;
            const mfaCodeInput = document.getElementById('mfa-code').value;
            const submitBtn = loginForm.querySelector('button[type="submit"]');
            
            submitBtn.disabled = true;
            submitBtn.innerHTML = isMfaStep ? 'Verifying...' : 'Signing In...';
            
            try {
                if (!isMfaStep) {
                    const response = await window.apiFetch('/auth/login', {
                        method: 'POST',
                        body: JSON.stringify({
                            username: usernameInput,
                            password: passwordInput
                        })
                    });
                    
                    if (response && response.data) {
                        if (response.data.mfaRequired) {
                            // MFA Required, save pre-auth token and show MFA form
                            localStorage.setItem('access_token', response.data.accessToken);
                            tempUsername = response.data.username;
                            isMfaStep = true;
                            
                            document.getElementById('login-title').textContent = 'Two-Factor Auth';
                            document.getElementById('username').parentElement.style.display = 'none';
                            document.getElementById('password').parentElement.parentElement.style.display = 'none';
                            document.getElementById('login-actions').style.display = 'none';
                            document.getElementById('mfa-section').style.display = 'block';
                            
                            submitBtn.disabled = false;
                            submitBtn.innerHTML = 'Verify Code';
                        } else {
                            localStorage.setItem('access_token', response.data.accessToken);
                            localStorage.setItem('refresh_token', response.data.refreshToken);
                            localStorage.setItem('username', response.data.username);
                            window.location.replace('dashboard.html');
                        }
                    }
                } else {
                    const response = await window.apiFetch('/auth/login/verify-mfa', {
                        method: 'POST',
                        body: JSON.stringify({
                            username: tempUsername,
                            code: mfaCodeInput
                        })
                    });
                    
                    if (response && response.data) {
                        localStorage.setItem('access_token', response.data.accessToken);
                        localStorage.setItem('refresh_token', response.data.refreshToken);
                        localStorage.setItem('username', response.data.username);
                        window.location.replace('dashboard.html');
                    }
                }
            } catch (error) {
                window.showAlert(error.message || 'Authentication failed', 'error');
                submitBtn.disabled = false;
                submitBtn.innerHTML = isMfaStep ? 'Verify Code' : 'Sign In';
            }
        });
    }

    if (registerForm) {
        const sendOtpBtn = document.getElementById('send-otp-btn');
        if (sendOtpBtn) {
            sendOtpBtn.addEventListener('click', async () => {
                const emailInput = document.getElementById('email').value;
                if (!emailInput) {
                    window.showAlert('Please enter an email address first', 'error');
                    return;
                }
                
                sendOtpBtn.disabled = true;
                sendOtpBtn.innerHTML = 'Sending...';
                
                try {
                    await window.apiFetch('/auth/send-otp', {
                        method: 'POST',
                        body: JSON.stringify({ email: emailInput })
                    });
                    window.showAlert('OTP sent to your email!', 'success');
                    sendOtpBtn.innerHTML = 'Sent';
                } catch (error) {
                    window.showAlert(error.message || 'Failed to send OTP', 'error');
                    sendOtpBtn.disabled = false;
                    sendOtpBtn.innerHTML = 'Send OTP';
                }
            });
        }

        registerForm.addEventListener('submit', async (e) => {
            e.preventDefault();
            
            const emailInput = document.getElementById('email').value;
            const otpInput = document.getElementById('otpCode').value;
            const usernameInput = document.getElementById('username').value;
            const passwordInput = document.getElementById('password').value;
            const confirmPasswordInput = document.getElementById('confirmPassword').value;
            
            if (passwordInput !== confirmPasswordInput) {
                window.showAlert('Passwords do not match', 'error');
                return;
            }
            
            const submitBtn = registerForm.querySelector('button[type="submit"]');
            
            submitBtn.disabled = true;
            submitBtn.innerHTML = 'Creating Account...';
            
            try {
                const response = await window.apiFetch('/auth/register', {
                    method: 'POST',
                    body: JSON.stringify({
                        email: emailInput,
                        otpCode: otpInput,
                        username: usernameInput,
                        password: passwordInput
                    })
                });
                
                window.showAlert('Registration successful! Redirecting...', 'success');
                setTimeout(() => {
                    window.location.href = 'login.html';
                }, 2000);
            } catch (error) {
                window.showAlert(error.message || 'Registration failed', 'error');
                submitBtn.disabled = false;
                submitBtn.innerHTML = 'Sign Up';
            }
        });
    }

    const forgotPasswordForm = document.getElementById('forgot-password-form');
    if (forgotPasswordForm) {
        const sendResetOtpBtn = document.getElementById('send-reset-otp-btn');
        if (sendResetOtpBtn) {
            sendResetOtpBtn.addEventListener('click', async () => {
                const emailInput = document.getElementById('resetEmail').value;
                if (!emailInput) {
                    window.showAlert('Please enter an email address first', 'error');
                    return;
                }
                
                sendResetOtpBtn.disabled = true;
                sendResetOtpBtn.innerHTML = 'Sending...';
                
                try {
                    await window.apiFetch('/auth/forgot-password/send-otp', {
                        method: 'POST',
                        body: JSON.stringify({ email: emailInput })
                    });
                    window.showAlert('Password reset OTP sent to your email!', 'success');
                    sendResetOtpBtn.innerHTML = 'Sent';
                } catch (error) {
                    window.showAlert(error.message || 'Failed to send reset OTP', 'error');
                    sendResetOtpBtn.disabled = false;
                    sendResetOtpBtn.innerHTML = 'Send OTP';
                }
            });
        }

        forgotPasswordForm.addEventListener('submit', async (e) => {
            e.preventDefault();
            
            const emailInput = document.getElementById('resetEmail').value;
            const otpInput = document.getElementById('resetOtpCode').value;
            const newPasswordInput = document.getElementById('resetPassword').value;
            const confirmNewPasswordInput = document.getElementById('confirmResetPassword').value;
            
            if (newPasswordInput !== confirmNewPasswordInput) {
                window.showAlert('Passwords do not match', 'error');
                return;
            }
            
            const submitBtn = forgotPasswordForm.querySelector('button[type="submit"]');
            submitBtn.disabled = true;
            submitBtn.innerHTML = 'Resetting...';
            
            try {
                await window.apiFetch('/auth/forgot-password/reset', {
                    method: 'POST',
                    body: JSON.stringify({
                        email: emailInput,
                        otpCode: otpInput,
                        newPassword: newPasswordInput
                    })
                });
                
                window.showAlert('Password reset successful! Redirecting to login...', 'success');
                setTimeout(() => {
                    window.location.replace('login.html');
                }, 2000);
            } catch (error) {
                window.showAlert(error.message || 'Password reset failed', 'error');
                submitBtn.disabled = false;
                submitBtn.innerHTML = 'Reset Password';
            }
        });
    }
});
