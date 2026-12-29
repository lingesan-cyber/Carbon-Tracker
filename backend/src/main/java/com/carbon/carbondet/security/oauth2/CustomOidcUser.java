package com.carbon.carbondet.security.oauth2;

import com.carbon.carbondet.entity.User;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.Map;

/**
 * Custom OIDC user implementation wrapping the Carbon Tracker User entity
 * alongside OpenID Connect ID token and user info claims.
 */
public class CustomOidcUser extends CustomOAuth2User implements OidcUser {

    private final OidcIdToken idToken;
    private final OidcUserInfo userInfo;
    private final Map<String, Object> claims;

    public CustomOidcUser(User user, OidcUser oidcUser) {
        super(user, oidcUser.getAttributes(), "sub");
        this.idToken = oidcUser.getIdToken();
        this.userInfo = oidcUser.getUserInfo();
        this.claims = oidcUser.getClaims();
    }

    public CustomOidcUser(User user, Map<String, Object> attributes, OidcIdToken idToken, OidcUserInfo userInfo) {
        super(user, attributes, "sub");
        this.idToken = idToken;
        this.userInfo = userInfo;
        this.claims = idToken != null ? idToken.getClaims() : attributes;
    }

    @Override
    public Map<String, Object> getClaims() {
        return claims != null ? claims : getAttributes();
    }

    @Override
    public OidcUserInfo getUserInfo() {
        return userInfo;
    }

    @Override
    public OidcIdToken getIdToken() {
        return idToken;
    }
}
