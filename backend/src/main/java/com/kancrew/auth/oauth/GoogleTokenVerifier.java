package com.kancrew.auth.oauth;

public interface GoogleTokenVerifier {

    GoogleUserInfo verifyIdToken(String idToken);

    GoogleUserInfo exchangeCodeAndVerify(String code, String redirectUri);
}
