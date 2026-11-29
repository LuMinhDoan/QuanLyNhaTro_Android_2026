package com.nhatro.app.utils;

import android.content.Context;
import android.content.SharedPreferences;

public class SharedPrefsHelper {
    private static SharedPrefsHelper instance;
    private final SharedPreferences prefs;

    private SharedPrefsHelper(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(Constants.PREF_NAME, Context.MODE_PRIVATE);
        // Switch this v2 installation to the selected local backend once.
        // Cloud JWTs cannot authenticate against the local backend's signing key.
        if (!prefs.getBoolean("local_backend_v2_configured", false)) {
            prefs.edit()
                    .putString(Constants.KEY_SERVER_URL, Constants.DEFAULT_BASE_URL)
                    .remove(Constants.KEY_TOKEN)
                    .remove(Constants.KEY_USER_EMAIL)
                    .remove(Constants.KEY_USER_NAME)
                    .remove(Constants.KEY_USER_ROLE)
                    .putBoolean("local_backend_v2_configured", true)
                    .apply();
        }
    }

    public static synchronized SharedPrefsHelper getInstance(Context context) {
        if (instance == null) {
            instance = new SharedPrefsHelper(context);
        }
        return instance;
    }

    public void saveAuth(String token, String email, String name, String role) {
        prefs.edit()
                .putString(Constants.KEY_TOKEN, token)
                .putString(Constants.KEY_USER_EMAIL, email)
                .putString(Constants.KEY_USER_NAME, name)
                .putString(Constants.KEY_USER_ROLE, "OWNER")
                .apply();
    }

    public String getToken() {
        return prefs.getString(Constants.KEY_TOKEN, "");
    }

    public boolean isLoggedIn() {
        return !getToken().isEmpty();
    }

    public String getUserName() {
        String name = prefs.getString(Constants.KEY_USER_NAME, "Chủ trọ");
        return name != null ? name : "Chủ trọ";
    }

    public String getUserRole() {
        return "OWNER";
    }

    public void saveServerUrl(String url) {
        if (!url.endsWith("/")) {
            url += "/";
        }
        prefs.edit().putString(Constants.KEY_SERVER_URL, url).apply();
    }

    public String getServerUrl() {
        String url = prefs.getString(Constants.KEY_SERVER_URL, Constants.DEFAULT_BASE_URL);
        return url != null && !url.trim().isEmpty() ? url : Constants.DEFAULT_BASE_URL;
    }

    public void saveBankInfo(String bankName, String bankAccount, String bankOwner) {
        prefs.edit()
                .putString(Constants.KEY_BANK_NAME, bankName)
                .putString(Constants.KEY_BANK_ACCOUNT, bankAccount)
                .putString(Constants.KEY_BANK_OWNER, bankOwner)
                .apply();
    }

    public String getBankName() {
        return prefs.getString(Constants.KEY_BANK_NAME, "");
    }

    public String getBankAccount() {
        return prefs.getString(Constants.KEY_BANK_ACCOUNT, "");
    }

    public String getBankOwner() {
        String owner = prefs.getString(Constants.KEY_BANK_OWNER, "");
        if (owner.isEmpty()) {
            return getUserName();
        }
        return owner;
    }

    public void clear() {
        String savedServer = getServerUrl();
        prefs.edit().clear().apply();
        saveServerUrl(savedServer); // Keep server url
    }
}
