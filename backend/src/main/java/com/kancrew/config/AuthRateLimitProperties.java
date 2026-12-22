package com.kancrew.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "kancrew.security.rate-limit")
public class AuthRateLimitProperties {

    private boolean enabled = true;
    private int loginMaxPerMinute = 10;
    private int registerMaxPerMinute = 5;
    private int forgotPasswordMaxPerMinute = 5;
    private int defaultAuthMaxPerMinute = 30;
    private int maxFailedLoginsBeforeLock = 5;
    private int lockoutMinutes = 15;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getLoginMaxPerMinute() {
        return loginMaxPerMinute;
    }

    public void setLoginMaxPerMinute(int loginMaxPerMinute) {
        this.loginMaxPerMinute = loginMaxPerMinute;
    }

    public int getRegisterMaxPerMinute() {
        return registerMaxPerMinute;
    }

    public void setRegisterMaxPerMinute(int registerMaxPerMinute) {
        this.registerMaxPerMinute = registerMaxPerMinute;
    }

    public int getForgotPasswordMaxPerMinute() {
        return forgotPasswordMaxPerMinute;
    }

    public void setForgotPasswordMaxPerMinute(int forgotPasswordMaxPerMinute) {
        this.forgotPasswordMaxPerMinute = forgotPasswordMaxPerMinute;
    }

    public int getDefaultAuthMaxPerMinute() {
        return defaultAuthMaxPerMinute;
    }

    public void setDefaultAuthMaxPerMinute(int defaultAuthMaxPerMinute) {
        this.defaultAuthMaxPerMinute = defaultAuthMaxPerMinute;
    }

    public int getMaxFailedLoginsBeforeLock() {
        return maxFailedLoginsBeforeLock;
    }

    public void setMaxFailedLoginsBeforeLock(int maxFailedLoginsBeforeLock) {
        this.maxFailedLoginsBeforeLock = maxFailedLoginsBeforeLock;
    }

    public int getLockoutMinutes() {
        return lockoutMinutes;
    }

    public void setLockoutMinutes(int lockoutMinutes) {
        this.lockoutMinutes = lockoutMinutes;
    }

    public int effectiveMaxFailedLogins() {
        return maxFailedLoginsBeforeLock > 0 ? maxFailedLoginsBeforeLock : 5;
    }

    public int effectiveLockoutMinutes() {
        return lockoutMinutes > 0 ? lockoutMinutes : 15;
    }
}
